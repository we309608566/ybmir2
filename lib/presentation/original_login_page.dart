import 'dart:async';
import 'dart:math';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app/client_bootstrap_config.dart';
import '../app/client_flow_coordinator.dart';
import '../app/delphi_pre_game_flow_controller.dart';
import '../core/network/delphi_account_record.dart';
import '../core/network/delphi_legacy_protocol.dart' show DecodedDelphiPacket;
import '../core/network/delphi_login_responses.dart';
import '../core/resource/anniversary_wil_library.dart';
import '../core/resource/resource_manager.dart';
import '../platform/native_bridge.dart';
import 'original_login_layout.dart';

/// Original Delphi login scene. All images are decoded before the first paint;
/// paint() only draws already-decoded ui.Image instances and performs no I/O.
class OriginalLoginPage extends StatefulWidget {
  const OriginalLoginPage({
    super.key,
    required this.resourceManager,
    required this.bootstrapConfig,
  });

  final ResourceManager resourceManager;
  final ClientBootstrapConfig bootstrapConfig;

  @override
  State<OriginalLoginPage> createState() => _OriginalLoginPageState();
}

class _OriginalLoginPageState extends State<OriginalLoginPage> {
  static const _frameSpecs = <OriginalSpriteSpec>[
    OriginalLoginLayout.loginBackground,
    OriginalLoginLayout.loginDialog,
    ...OriginalLoginLayout.loginButtons,
    OriginalLoginLayout.characterSelectBackground,
    ...OriginalLoginLayout.characterSelectButtons,
  ];

  final _account = TextEditingController();
  final _password = TextEditingController();
  final _accountFocus = FocusNode();
  final _passwordFocus = FocusNode();
  late final ClientFlowCoordinator _flowCoordinator;
  late final DelphiPreGameFlowController _flowController;
  final List<DelphiServerListEntry> _serverEntries = [];
  final Map<int, String> _decodedCharacterNames = {};
  final List<DelphiCharacterSlot> _characterSlots = [];
  Timer? _doorTimer;
  int _doorFrameIndex = -1;
  bool _doorFinished = false;
  bool _serverDialogOpen = false;
  int? _selectedCharacterIndex;
  final Map<String, AnniversaryWilFrame> _frames = {};
  final Map<String, ui.Image> _images = {};
  String? _error;
  String _status = '正在预加载原版登录素材…';
  bool _loading = true;
  bool _sending = false;

  @override
  void initState() {
    super.initState();
    _flowCoordinator = ClientFlowCoordinator();
    _flowController = DelphiPreGameFlowController(
      coordinator: _flowCoordinator,
      clientVersion: widget.bootstrapConfig.app.clientVersionNumber,
      runLoginCode: widget.bootstrapConfig.app.runLoginCode,
      onServerList: (servers) => unawaited(_showServerSelection(servers)),
      onCharacterList: _showCharacterSelection,
      onCharacterGatewayReady: _playDoorAnimation,
      onGameEntered: (_) {
        if (mounted) {
          setState(() {
            _sending = false;
            _status = '已收到原版 SM_LOGON 自身角色消息；地图场景渲染仍待接入';
          });
        }
      },
      onError: _setFlowError,
      onStatus: _setFlowStatus,
      onAnnouncement: _showAnnouncement,
      onAccountUpdateRequired: (packet) => unawaited(_showAccountUpdateDialog(packet)),
    );
    unawaited(_precacheAssets());
  }

  void _log(String line) {
    unawaited(NativeBridgeLog.write(line));
  }

  Future<void> _precacheAssets() async {
    try {
      for (final spec in _frameSpecs) {
        final library = switch (spec.library) {
          OriginalImageLibrary.mainImages => 'WMainImages',
          OriginalImageLibrary.characterSelectionImages => 'WChrSelImages',
        };
        final frame = await widget.resourceManager.getFrame(library, spec.frameIndex);
        if (frame == null) {
          throw StateError('原版登录素材缺失：$library[${spec.frameIndex}]');
        }
        _frames[spec.id] = frame;
        final buffer = await ui.ImmutableBuffer.fromUint8List(frame.rgba);
        final descriptor = ui.ImageDescriptor.raw(
          buffer,
          width: frame.width,
          height: frame.height,
          rowBytes: frame.width * 4,
          pixelFormat: ui.PixelFormat.rgba8888,
        );
        try {
          final codec = await descriptor.instantiateCodec();
          try {
            final imageFrame = await codec.getNextFrame();
            _images[spec.id] = imageFrame.image;
          } finally {
            codec.dispose();
          }
        } finally {
          descriptor.dispose();
          buffer.dispose();
        }
      }
      for (var index = 0; index < 10; index++) {
        final id = 'door-$index';
        final frame = await widget.resourceManager.getFrame(
          'WChrSelImages',
          23 + index,
        );
        if (frame == null) {
          throw StateError('原版石门动画帧缺失：WChrSelImages[${23 + index}]');
        }
        _frames[id] = frame;
        final buffer = await ui.ImmutableBuffer.fromUint8List(frame.rgba);
        final descriptor = ui.ImageDescriptor.raw(
          buffer,
          width: frame.width,
          height: frame.height,
          rowBytes: frame.width * 4,
          pixelFormat: ui.PixelFormat.rgba8888,
        );
        try {
          final codec = await descriptor.instantiateCodec();
          try {
            _images[id] = (await codec.getNextFrame()).image;
          } finally {
            codec.dispose();
          }
        } finally {
          descriptor.dispose();
          buffer.dispose();
        }
      }
      if (!mounted) return;
      setState(() {
        _loading = false;
        _status = '原版登录素材已就绪';
      });
      _log('ORIGINAL_LOGIN_ASSETS_READY count=${_images.length}');
      unawaited(_connectLoginGateway());
    } on Object catch (error) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = error.toString();
        _status = '原版登录素材加载失败';
      });
      _log('ORIGINAL_LOGIN_ASSETS_FAILED error=$error');
    }
  }

  Future<Uint8List> _encodeAnsi(String value) =>
      NativeBridge.encodeWindowsAnsi(
        value,
        codePage: widget.bootstrapConfig.app.windowsAnsiCodePage,
      );

  Future<String> _decodeAnsi(Uint8List bytes) =>
      NativeBridge.decodeWindowsAnsi(
        bytes,
        codePage: widget.bootstrapConfig.app.windowsAnsiCodePage,
      );

  Future<Map<String, Uint8List>> _encodeAccountFields(
    DelphiUserEntryData data,
  ) async {
    final values = <String, String>{
      'account': data.account.trim().toLowerCase(),
      'password': data.password,
      'userName': data.userName.trim(),
      'socialSecurityNumber': data.socialSecurityNumber,
      'phone': data.phone,
      'quiz1': data.quiz1.trim(),
      'answer1': data.answer1.trim(),
      'email': data.email.trim(),
      'quiz2': data.quiz2,
      'answer2': data.answer2.trim(),
      'birthday': data.birthday,
      'mobilePhone': data.mobilePhone,
      'memo': data.memo,
      'memo2': data.memo2,
    };
    final encoded = <String, Uint8List>{};
    for (final entry in values.entries) {
      encoded[entry.key] = await _encodeAnsi(entry.value);
    }
    return encoded;
  }

  Future<void> _connectLoginGateway() async {
    final app = widget.bootstrapConfig.app;
    if (app.loginServerAddress.isEmpty ||
        app.loginServerPort < 1 ||
        app.loginServerPort > 65535) {
      if (mounted) {
        setState(() => _status =
            '未配置登录网关：请在 mir2.ini 的 [Setup] 设置 ServerAddr 和 ServerPort');
      }
      return;
    }
    try {
      await _flowController.connectLoginGateway(
        app.loginServerAddress,
        app.loginServerPort,
      );
      if (mounted) {
        setState(() => _status =
            '已连接登录网关：${app.loginServerAddress}:${app.loginServerPort}');
      }
    } on Object catch (error) {
      _setFlowError('登录网关连接失败：$error');
    }
  }

  void _setFlowError(String message) {
    if (!mounted) return;
    setState(() {
      _sending = false;
      _status = message;
    });
    _log('DELPHI_FLOW_ERROR $message');
  }

  void _setFlowStatus(String message) {
    if (!mounted) return;
    setState(() {
      _sending = false;
      _status = message;
    });
  }

  Future<void> _showServerSelection(List<DelphiServerListEntry> servers) async {
    final decodedNames = <String>[];
    for (final entry in servers) {
      try {
        decodedNames.add(await _decodeAnsi(entry.nameBytes));
      } on Object catch (error) {
        _log('SERVER_NAME_DECODE_FAILED error=$error');
        decodedNames.add('');
      }
    }
    _serverEntries
      ..clear()
      ..addAll(servers);
    if (!mounted) return;
    setState(() {
      _sending = false;
      _status = '登录通过，收到 ${servers.length} 个区服入口';
    });
    if (_serverDialogOpen) return;
    _serverDialogOpen = true;
    unawaited(showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => AlertDialog(
        title: const Text('选择服务器'),
        content: SizedBox(
          width: 360,
          child: ListView.builder(
            shrinkWrap: true,
            itemCount: servers.length,
            itemBuilder: (context, index) {
              final name = decodedNames[index].isEmpty
                  ? '区服 ${index + 1}'
                  : decodedNames[index];
              final entry = servers[index];
              return ListTile(
                title: Text(name),
                subtitle: Text('服务器状态码：${entry.status}'),
                onTap: () {
                        Navigator.of(dialogContext).pop();
                        try {
                          _flowController.selectServerBytes(
                            displayName: name,
                            serverNameBytes: entry.nameBytes,
                          );
                          if (mounted) {
                            setState(() => _status = '正在连接 $name 的角色网关…');
                          }
                        } on Object catch (error) {
                          _setFlowError('选择区服失败：$error');
                        }
                      },
              );
            },
          ),
        ),
      ),
    ).whenComplete(() => _serverDialogOpen = false));
  }

  void _showCharacterSelection(List<DelphiCharacterSlot> characters) {
    _characterSlots
      ..clear()
      ..addAll(characters);
    if (!mounted) return;
    final available = characters
        .asMap()
        .entries
        .where((entry) => entry.value.nameBytes.isNotEmpty)
        .toList(growable: false);
    final marked = available.where((entry) => entry.value.selected);
    final initial = marked.isNotEmpty
        ? marked.first
        : (available.isNotEmpty ? available.first : null);
    _selectedCharacterIndex = initial?.key;
    if (initial != null) {
      _flowController.selectCharacterBytes(
        slotIndex: initial.key,
        nameBytes: initial.value.nameBytes,
      );
    }
    setState(() {
      _status = available.isEmpty
          ? '角色列表已收到：当前账号没有角色，可以创建新角色'
          : '角色列表已收到：选择角色后点击开始游戏';
      _sending = false;
    });
    unawaited(_loadCharacterSprites());
  }

  Future<void> _loadCharacterSprites() async {
    _decodedCharacterNames.clear();
    for (var index = 0; index < _characterSlots.length; index++) {
      final slot = _characterSlots[index];
      if (slot.nameBytes.isEmpty) continue;
      try {
        _decodedCharacterNames[index] = await _decodeAnsi(slot.nameBytes);
      } on Object catch (error) {
        _log('CHARACTER_NAME_DECODE_FAILED slot=$index error=$error');
      }
      if (slot.job < 0 || slot.job > 2 || slot.sex < 0 || slot.sex > 1) {
        _log('CHARACTER_SPRITE_SKIPPED slot=$index job=${slot.job} sex=${slot.sex} reason=OUT_OF_SOURCE_RANGE');
        continue;
      }
      for (final selected in [false, true]) {
        final frameIndex = (selected ? 40 : 60) + slot.job * 40 + slot.sex * 120;
        final id = 'character-$index-${selected ? 'selected' : 'frozen'}';
        try {
          final frame = await widget.resourceManager.getFrame(
            'WChrSelImages',
            frameIndex,
          );
          if (frame == null) {
            _log('CHARACTER_SPRITE_MISSING slot=$index frame=$frameIndex');
            continue;
          }
          _frames[id] = frame;
          final buffer = await ui.ImmutableBuffer.fromUint8List(frame.rgba);
          final descriptor = ui.ImageDescriptor.raw(
            buffer,
            width: frame.width,
            height: frame.height,
            rowBytes: frame.width * 4,
            pixelFormat: ui.PixelFormat.rgba8888,
          );
          try {
            final codec = await descriptor.instantiateCodec();
            try {
              _images[id] = (await codec.getNextFrame()).image;
            } finally {
              codec.dispose();
            }
          } finally {
            descriptor.dispose();
            buffer.dispose();
          }
        } on Object catch (error) {
          _log('CHARACTER_SPRITE_DECODE_FAILED slot=$index frame=$frameIndex error=$error');
        }
      }
    }
    if (mounted) setState(() {});
  }

  Future<void> _showCreateCharacterDialog() async {
    final name = TextEditingController();
    var job = 0;
    var sex = 0;
    try {
      await showDialog<void>(
        context: context,
        barrierDismissible: false,
        builder: (dialogContext) => StatefulBuilder(
          builder: (context, setDialogState) => AlertDialog(
            title: const Text('创建角色'),
            content: SizedBox(
              width: 360,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  _accountField(name, '角色名称'),
                  const SizedBox(height: 8),
                  DropdownButtonFormField<int>(
                    value: job,
                    decoration: const InputDecoration(
                      labelText: '职业',
                      isDense: true,
                      border: OutlineInputBorder(),
                    ),
                    items: const [
                      DropdownMenuItem(value: 0, child: Text('战士')),
                      DropdownMenuItem(value: 1, child: Text('法师')),
                      DropdownMenuItem(value: 2, child: Text('道士')),
                    ],
                    onChanged: (value) {
                      if (value != null) setDialogState(() => job = value);
                    },
                  ),
                  const SizedBox(height: 8),
                  DropdownButtonFormField<int>(
                    value: sex,
                    decoration: const InputDecoration(
                      labelText: '性别',
                      isDense: true,
                      border: OutlineInputBorder(),
                    ),
                    items: const [
                      DropdownMenuItem(value: 0, child: Text('男')),
                      DropdownMenuItem(value: 1, child: Text('女')),
                    ],
                    onChanged: (value) {
                      if (value != null) setDialogState(() => sex = value);
                    },
                  ),
                  const Padding(
                    padding: EdgeInsets.only(top: 8),
                    child: Text(
                      '发型按原版逻辑从 1–5 随机选择；角色名暂限 ASCII，等待 Windows ANSI 编码适配。',
                      style: TextStyle(fontSize: 11, color: Colors.orangeAccent),
                    ),
                  ),
                ],
              ),
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.of(dialogContext).pop(),
                child: const Text('取消'),
              ),
              FilledButton(
                onPressed: () async {
                  if (name.text.trim().isEmpty) {
                    _setFlowError('请输入角色名称。');
                    return;
                  }
                  try {
                    final nameBytes = await _encodeAnsi(name.text.trim());
                    _flowController.createCharacterBytes(
                      nameBytes: nameBytes,
                      hair: Random().nextInt(5) + 1,
                      job: job,
                      sex: sex,
                    );
                    Navigator.of(dialogContext).pop();
                    _setFlowStatus('创建角色请求已发送，等待服务器确认…');
                  } on Object catch (error) {
                    _setFlowError('创建角色请求失败：$error');
                  }
                },
                child: const Text('创建'),
              ),
            ],
          ),
        ),
      );
    } finally {
      name.dispose();
    }
  }

  Future<void> _showAccountUpdateDialog(DecodedDelphiPacket packet) async {
    late final DelphiExistingUserEntry existing;
    try {
      existing = DelphiAccountRecordParser.parseUserEntry(packet.body);
    } on Object catch (error) {
      _setFlowError('账号资料更新报文无法解析：$error');
      return;
    }

    final account = TextEditingController(
      text: await _decodeAnsi(existing.accountBytes),
    );
    final password = TextEditingController(
      text: await _decodeAnsi(existing.passwordBytes),
    );
    final userName = TextEditingController(
      text: await _decodeAnsi(existing.userNameBytes),
    );
    final socialSecurityNumber = TextEditingController(
      text: existing.asciiOrEmpty(existing.socialSecurityNumberBytes),
    );
    final quiz1 = TextEditingController(
      text: await _decodeAnsi(existing.quiz1Bytes),
    );
    final answer1 = TextEditingController(
      text: await _decodeAnsi(existing.answer1Bytes),
    );
    final quiz2 = TextEditingController();
    final answer2 = TextEditingController();
    final birthday = TextEditingController(text: '1990/01/01');
    final phone = TextEditingController(
      text: await _decodeAnsi(existing.phoneBytes),
    );
    final email = TextEditingController(
      text: await _decodeAnsi(existing.emailBytes),
    );
    final mobilePhone = TextEditingController();

    unawaited(showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => AlertDialog(
        title: const Text('补全账号资料'),
        content: SizedBox(
          width: 420,
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                _accountField(account, '账号'),
                _accountField(password, '密码', obscure: true),
                _accountField(userName, '姓名'),
                _accountField(socialSecurityNumber, '身份证号码（6位-7位）'),
                _accountField(quiz1, '密保问题一'),
                _accountField(answer1, '密保答案一'),
                _accountField(quiz2, '密保问题二'),
                _accountField(answer2, '密保答案二'),
                _accountField(birthday, '生日（年/月/日）'),
                _accountField(phone, '电话（可选）'),
                _accountField(mobilePhone, '手机（可选）'),
                _accountField(email, '邮箱（可选）'),
                const Text(
                  '非 ASCII 原始字段无法自动预填，请按原账号资料补全；提交仍按 Delphi 固定记录格式编码。',
                  style: TextStyle(fontSize: 11, color: Colors.orangeAccent),
                ),
              ],
            ),
          ),
        ),
        actions: [
          FilledButton(
            onPressed: () async {
              try {
                final data = DelphiUserEntryData(
                  account: account.text,
                  password: password.text,
                  userName: userName.text,
                  socialSecurityNumber: socialSecurityNumber.text,
                  quiz1: quiz1.text,
                  answer1: answer1.text,
                  quiz2: quiz2.text,
                  answer2: answer2.text,
                  birthday: birthday.text,
                  phone: phone.text,
                  email: email.text,
                  mobilePhone: mobilePhone.text,
                );
                final ansiFields = await _encodeAccountFields(data);
                final record = DelphiAccountRecordBuilder.build(
                  data,
                  ansiFields: ansiFields,
                );
                _flowController.updateAccountRecord(record);
                Navigator.of(dialogContext).pop();
                _setFlowStatus('账号资料更新请求已发送，等待服务器确认…');
              } on Object catch (error) {
                _setFlowError('账号资料更新失败：$error');
              }
            },
            child: const Text('提交资料'),
          ),
        ],
      ),
    ).whenComplete(() {
      for (final controller in [
        account, password, userName, socialSecurityNumber, quiz1, answer1, quiz2, answer2,
        birthday, phone, email, mobilePhone,
      ]) {
        controller.dispose();
      }
    }));
  }

  void _showAnnouncement(DecodedDelphiPacket packet) {
    if (!mounted) return;
    final isAscii = packet.body.every((byte) => byte <= 0x7f);
    final message = isAscii
        ? String.fromCharCodes(packet.body).trim()
        : '收到服务器公告。正文使用 Windows ANSI 编码，当前保留原始字节，尚未进行有损转换。';
    unawaited(showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) => AlertDialog(
        title: const Text('服务器公告'),
        content: Text(message.isEmpty ? '服务器发送了空公告。' : message),
        actions: [
          FilledButton(
            onPressed: () {
              Navigator.of(dialogContext).pop();
              try {
                _flowController.acknowledgeLoginNotice();
                _setFlowStatus('已确认服务器公告');
              } on Object catch (error) {
                _setFlowError('公告确认请求失败：$error');
              }
            },
            child: const Text('确定'),
          ),
        ],
      ),
    ));
  }

  void _playDoorAnimation() {
    if (!mounted) return;
    _doorTimer?.cancel();
    setState(() {
      _doorFrameIndex = 0;
      _doorFinished = false;
      _status = '角色网关已连接，正在播放原版石门动画…';
    });
    _doorTimer = Timer.periodic(const Duration(milliseconds: 300), (timer) {
      if (!mounted) {
        timer.cancel();
        return;
      }
      if (_doorFrameIndex < 9) {
        setState(() => _doorFrameIndex++);
        return;
      }
      timer.cancel();
      _doorTimer = null;
      setState(() {
        _doorFrameIndex = -1;
        _doorFinished = true;
        _status = '石门动画完成，正在查询角色列表…';
      });
      try {
        _flowController.requestCharacters();
      } on Object catch (error) {
        _setFlowError('请求角色列表失败：$error');
      }
    });
  }

  Rect _dialogRect() {
    final frame = _frames['login-dialog']!;
    return Rect.fromLTWH(
      (OriginalLoginLayout.logicalWidth - frame.width) / 2,
      (OriginalLoginLayout.logicalHeight - frame.height) / 2,
      frame.width.toDouble(),
      frame.height.toDouble(),
    );
  }

  Rect _buttonHitRect(OriginalSpriteSpec spec) {
    final frame = _frames[spec.id]!;
    final dialog = _dialogRect();
    return spec.hitRectFor(
      Size(frame.width.toDouble(), frame.height.toDouble()),
      loginDialogOrigin: dialog.topLeft,
    );
  }

  Future<void> _activateButton(String id) async {
    switch (id) {
      case 'login-ok':
        await _submitLogin();
        break;
      case 'login-close':
        _log('ORIGINAL_LOGIN_CANCEL');
        await SystemNavigator.pop();
        break;
      case 'login-new-account':
        await _showRegistrationDialog();
        break;
      case 'login-change-password':
        await _showPasswordChangeDialog();
        break;
    }
  }

  Future<void> _showRegistrationDialog() async {
    final account = TextEditingController();
    final password = TextEditingController();
    final confirm = TextEditingController();
    final userName = TextEditingController();
    final socialSecurityNumber = TextEditingController();
    final quiz1 = TextEditingController();
    final answer1 = TextEditingController();
    final quiz2 = TextEditingController();
    final answer2 = TextEditingController();
    final birthday = TextEditingController(text: '1990/01/01');
    final phone = TextEditingController();
    final email = TextEditingController();
    final mobilePhone = TextEditingController();

    try {
      await showDialog<void>(
        context: context,
        barrierDismissible: false,
        builder: (dialogContext) => AlertDialog(
          title: const Text('新建账号'),
          content: SizedBox(
            width: 420,
            child: SingleChildScrollView(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  _accountField(account, '账号（至少3位，最多10字节）'),
                  _accountField(password, '密码（至少3位，最多10字节）', obscure: true),
                  _accountField(confirm, '确认密码', obscure: true),
                  _accountField(userName, '姓名（必填）'),
                  _accountField(socialSecurityNumber, '身份证号码（6位-7位）'),
                  _accountField(quiz1, '密保问题一（必填）'),
                  _accountField(answer1, '密保答案一（必填）'),
                  _accountField(quiz2, '密保问题二（必填）'),
                  _accountField(answer2, '密保答案二（必填）'),
                  _accountField(birthday, '生日（年/月/日）'),
                  _accountField(phone, '电话（可选）'),
                  _accountField(mobilePhone, '手机（可选）'),
                  _accountField(email, '邮箱（可选）'),
                  const Padding(
                    padding: EdgeInsets.only(top: 8),
                    child: Text(
                      '当前按 Delphi 英文版账号记录规则写入；文本暂限 ASCII，非 ASCII 字符编码待 Windows ANSI 适配。',
                      style: TextStyle(fontSize: 11, color: Colors.orangeAccent),
                    ),
                  ),
                ],
              ),
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop(),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: () async {
                if (password.text != confirm.text) {
                  _setFlowError('两次输入的密码不一致。');
                  return;
                }
                try {
                  final data = DelphiUserEntryData(
                    account: account.text,
                    password: password.text,
                    userName: userName.text,
                    socialSecurityNumber: socialSecurityNumber.text,
                    quiz1: quiz1.text,
                    answer1: answer1.text,
                    quiz2: quiz2.text,
                    answer2: answer2.text,
                    birthday: birthday.text,
                    phone: phone.text,
                    email: email.text,
                    mobilePhone: mobilePhone.text,
                  );
                  final ansiFields = await _encodeAccountFields(data);
                  final record = DelphiAccountRecordBuilder.build(
                    data,
                    ansiFields: ansiFields,
                  );
                  _flowController.registerAccountRecord(record);
                  Navigator.of(dialogContext).pop();
                  _setFlowStatus('注册请求已发送，等待服务器确认…');
                } on Object catch (error) {
                  _setFlowError('注册请求未发送：$error');
                }
              },
              child: const Text('提交注册'),
            ),
          ],
        ),
      );
    } finally {
      for (final controller in [
        account, password, confirm, userName, socialSecurityNumber, quiz1, answer1, quiz2,
        answer2, birthday, phone, email, mobilePhone,
      ]) {
        controller.dispose();
      }
    }
  }

  Future<void> _showPasswordChangeDialog() async {
    final account = TextEditingController(text: _account.text.trim());
    final oldPassword = TextEditingController();
    final newPassword = TextEditingController();
    final confirm = TextEditingController();
    try {
      await showDialog<void>(
        context: context,
        barrierDismissible: false,
        builder: (dialogContext) => AlertDialog(
          title: const Text('修改密码'),
          content: SizedBox(
            width: 360,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                _accountField(account, '账号'),
                _accountField(oldPassword, '当前密码', obscure: true),
                _accountField(newPassword, '新密码', obscure: true),
                _accountField(confirm, '确认新密码', obscure: true),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(dialogContext).pop(),
              child: const Text('取消'),
            ),
            FilledButton(
              onPressed: () async {
                if (newPassword.text != confirm.text) {
                  _setFlowError('新密码确认不一致。');
                  return;
                }
                try {
                  final accountBytes = await _encodeAnsi(account.text.trim());
                  final oldBytes = await _encodeAnsi(oldPassword.text);
                  final newBytes = await _encodeAnsi(newPassword.text);
                  _flowController.changePasswordBytes(
                    accountBytes: accountBytes,
                    oldPasswordBytes: oldBytes,
                    newPasswordBytes: newBytes,
                  );
                  Navigator.of(dialogContext).pop();
                  _setFlowStatus('修改密码请求已发送，等待服务器确认…');
                } on Object catch (error) {
                  _setFlowError('修改密码请求未发送：$error');
                }
              },
              child: const Text('提交修改'),
            ),
          ],
        ),
      );
    } finally {
      account.dispose();
      oldPassword.dispose();
      newPassword.dispose();
      confirm.dispose();
    }
  }

  Widget _accountField(
    TextEditingController controller,
    String label, {
    bool obscure = false,
  }) =>
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: TextField(
          controller: controller,
          obscureText: obscure,
          decoration: InputDecoration(
            labelText: label,
            isDense: true,
            border: const OutlineInputBorder(),
          ),
        ),
      );

  Future<void> _submitLogin() async {
    if (_sending) return;
    final account = _account.text.trim();
    final password = _password.text;
    if (account.isEmpty || password.isEmpty) {
      setState(() => _status = '请输入账号和密码');
      if (account.isEmpty) {
        _accountFocus.requestFocus();
      } else {
        _passwordFocus.requestFocus();
      }
      return;
    }
    setState(() {
      _sending = true;
      _status = '正在提交登录请求…';
    });
    try {
      final accountBytes = await _encodeAnsi(account);
      final passwordBytes = await _encodeAnsi(password);
      _flowController.loginBytes(
        account: account,
        accountBytes: accountBytes,
        passwordBytes: passwordBytes,
      );
      _log('DELPHI_LOGIN_REQUEST_SENT accountLength=${account.length}');
    } on Object catch (error) {
      if (mounted) {
        setState(() {
          _sending = false;
          _status = '登录请求发送失败：$error';
        });
      }
    }
  }

  @override
  void dispose() {
    for (final image in _images.values) {
      image.dispose();
    }
    _doorTimer?.cancel();
    unawaited(_flowController.close());
    _account.dispose();
    _password.dispose();
    _accountFocus.dispose();
    _passwordFocus.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return Scaffold(
        body: Center(child: Text(_status)),
      );
    }
    if (_error != null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Text('原版登录界面初始化失败：\n$_error', textAlign: TextAlign.center),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: Colors.black,
      body: LayoutBuilder(
        builder: (context, constraints) => Center(
          child: FittedBox(
            fit: BoxFit.contain,
            child: SizedBox(
              width: OriginalLoginLayout.logicalWidth,
              height: OriginalLoginLayout.logicalHeight,
              child: Stack(
                children: [
                  Positioned.fill(
                    child: CustomPaint(
                      painter: _OriginalLoginPainter(
                        frames: _frames,
                        images: _images,
                        doorFrameIndex: _doorFrameIndex,
                        doorFinished: _doorFinished,
                        characterSlots: List<DelphiCharacterSlot>.of(_characterSlots),
                        selectedCharacterIndex: _selectedCharacterIndex,
                      ),
                    ),
                  ),
                  if (!_doorFinished && _doorFrameIndex < 0)
                    for (final field in OriginalLoginLayout.loginFields)
                      Positioned(
                      left: field.left,
                      top: field.top,
                      width: field.width,
                      height: field.height,
                      child: TextField(
                        controller: field.password ? _password : _account,
                        focusNode: field.password ? _passwordFocus : _accountFocus,
                        obscureText: field.password,
                        maxLength: field.maxLength,
                        onSubmitted: field.password ? (_) => _submitLogin() : (_) => _passwordFocus.requestFocus(),
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 12,
                          height: 1,
                        ),
                        cursorColor: Colors.white,
                        decoration: const InputDecoration(
                          counterText: '',
                          isDense: true,
                          filled: true,
                          fillColor: Colors.transparent,
                          border: InputBorder.none,
                          enabledBorder: InputBorder.none,
                          focusedBorder: InputBorder.none,
                          contentPadding: EdgeInsets.zero,
                        ),
                      ),
                    ),
                  if (!_doorFinished && _doorFrameIndex < 0)
                    for (final spec in OriginalLoginLayout.loginButtons)
                      _buildButtonHitTarget(spec),
                  if (_doorFinished)
                    for (final spec in OriginalLoginLayout.characterSelectButtons)
                      _buildCharacterButtonHitTarget(spec),
                  if (_doorFinished)
                    for (var index = 0;
                        index < _characterSlots.length && index < 2;
                        index++)
                      if (_characterSlots[index].nameBytes.isNotEmpty)
                        Positioned(
                          left: index == 0 ? 117 : 671,
                          top: index == 0 ? 493 : 495,
                          child: IgnorePointer(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  _characterNameLabel(index),
                                  style: const TextStyle(
                                    color: Colors.white,
                                    fontSize: 12,
                                    shadows: [Shadow(blurRadius: 2, color: Colors.black)],
                                  ),
                                ),
                                const SizedBox(height: 5),
                                Text(
                                  '等级：${_characterSlots[index].level}',
                                  style: const TextStyle(color: Colors.white, fontSize: 11),
                                ),
                                const SizedBox(height: 5),
                                Text(
                                  '职业：${_characterJobLabel(_characterSlots[index].job)}',
                                  style: const TextStyle(color: Colors.white, fontSize: 11),
                                ),
                              ],
                            ),
                          ),
                        ),
                  Positioned(
                    left: 8,
                    bottom: 4,
                    child: IgnorePointer(
                      child: Text(
                        _status,
                        style: const TextStyle(color: Colors.white70, fontSize: 10),
                      ),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  String _characterNameLabel(int index) =>
      _decodedCharacterNames[index]?.isNotEmpty == true
          ? _decodedCharacterNames[index]!
          : '角色 ${index + 1}';

  String _characterJobLabel(int job) => switch (job) {
        0 => '战士',
        1 => '法师',
        2 => '道士',
        _ => '未知',
      };

  Widget _buildCharacterButtonHitTarget(OriginalSpriteSpec spec) {
    final frame = _frames[spec.id];
    if (frame == null) return const SizedBox.shrink();
    final rect = spec.hitRectFor(
      Size(frame.width.toDouble(), frame.height.toDouble()),
    );
    return Positioned.fromRect(
      rect: rect,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTap: () => _activateCharacterButton(spec.id),
        child: const SizedBox.expand(),
      ),
    );
  }

  void _activateCharacterButton(String id) {
    switch (id) {
      case 'character-slot-1':
      case 'character-slot-2':
        final index = id == 'character-slot-1' ? 0 : 1;
        if (index >= _characterSlots.length ||
            _characterSlots[index].nameBytes.isEmpty) {
          _setFlowStatus('该角色槽位为空');
          return;
        }
        setState(() => _selectedCharacterIndex = index);
        _flowController.selectCharacterBytes(
          slotIndex: index,
          nameBytes: _characterSlots[index].nameBytes,
        );
        break;
      case 'character-start':
        if (_selectedCharacterIndex == null) {
          _setFlowStatus('请先选择一个角色');
          return;
        }
        try {
          _flowController.startSelectedCharacter();
          _setFlowStatus('已发送进入角色请求，等待角色网关响应…');
        } on Object catch (error) {
          _setFlowError('进入游戏请求失败：$error');
        }
        break;
      case 'character-create':
        if (_characterSlots.where((slot) => slot.nameBytes.isNotEmpty).length >= 2) {
          _setFlowStatus('每个账号最多创建两个角色');
          return;
        }
        unawaited(_showCreateCharacterDialog());
        break;
      case 'character-delete':
        _deleteSelectedCharacter();
        break;
      case 'character-exit':
        unawaited(SystemNavigator.pop());
        break;
    }
  }

  Future<void> _deleteSelectedCharacter() async {
    final index = _selectedCharacterIndex;
    if (index == null ||
        index >= _characterSlots.length ||
        _characterSlots[index].nameBytes.isEmpty) {
      _setFlowStatus('请先选择要删除的角色');
      return;
    }
    final confirmed = await showDialog<bool>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: const Text('删除角色'),
        content: Text('确认删除角色槽位 ${index + 1}？此操作不可恢复。'),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(false),
            child: const Text('取消'),
          ),
          FilledButton(
            onPressed: () => Navigator.of(dialogContext).pop(true),
            child: const Text('确认删除'),
          ),
        ],
      ),
    );
    if (confirmed != true) return;
    try {
      _flowController.deleteCharacterBytes(_characterSlots[index].nameBytes);
      _setFlowStatus('删除角色请求已发送，等待服务器确认…');
    } on Object catch (error) {
      _setFlowError('删除角色请求失败：$error');
    }
  }

  Widget _buildButtonHitTarget(OriginalSpriteSpec spec) {
    final rect = _buttonHitRect(spec);
    return Positioned.fromRect(
      rect: rect,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapUp: _sending
            ? null
            : (details) {
                // TDControl hit testing is rectangular. The WIL origin and
                // pixel alpha are rendering metadata, not hot-area geometry.
                if (Rect.fromLTWH(
                  0,
                  0,
                  rect.width,
                  rect.height,
                ).contains(details.localPosition)) {
                  unawaited(_activateButton(spec.id));
                }
              },
        child: const SizedBox.expand(),
      ),
    );
  }
}

class _OriginalLoginPainter extends CustomPainter {
  const _OriginalLoginPainter({
    required this.frames,
    required this.images,
    required this.doorFrameIndex,
    required this.doorFinished,
    required this.characterSlots,
    required this.selectedCharacterIndex,
  });

  final Map<String, AnniversaryWilFrame> frames;
  final Map<String, ui.Image> images;
  final int doorFrameIndex;
  final bool doorFinished;
  final List<DelphiCharacterSlot> characterSlots;
  final int? selectedCharacterIndex;

  void _draw(
    Canvas canvas,
    String id,
    Offset controlPosition, {
    bool useOrigin = true,
  }) {
    final image = images[id];
    final frame = frames[id];
    if (image == null || frame == null) return;
    final origin = useOrigin ? frame.origin : Offset.zero;
    canvas.drawImage(
      image,
      controlPosition - origin,
      Paint()..filterQuality = FilterQuality.none,
    );
  }

  @override
  void paint(Canvas canvas, Size size) {
    final background = frames['login-background'];
    if (background != null) {
      final rect = OriginalLoginLayout.centeredBackgroundRect(
        size,
        Size(background.width.toDouble(), background.height.toDouble()),
      );
      _draw(canvas, 'login-background', rect.topLeft, useOrigin: false);
    }

    if (doorFrameIndex >= 0) {
      final id = 'door-$doorFrameIndex';
      final door = frames[id];
      if (door != null) {
        final position = Offset(
          (size.width - door.width) / 2 + 1,
          (size.height - door.height) / 2 - 23,
        );
        _draw(canvas, id, position, useOrigin: false);
      }
      return;
    }
    if (doorFinished) {
      final selectionBackground = frames['character-select-background'];
      if (selectionBackground != null) {
        final rect = OriginalLoginLayout.centeredBackgroundRect(
          size,
          Size(
            selectionBackground.width.toDouble(),
            selectionBackground.height.toDouble(),
          ),
        );
        _draw(
          canvas,
          'character-select-background',
          rect.topLeft,
          useOrigin: false,
        );
      }

      for (var index = 0; index < characterSlots.length && index < 2; index++) {
        final slot = characterSlots[index];
        if (slot.nameBytes.isEmpty ||
            slot.job < 0 ||
            slot.job > 2 ||
            slot.sex < 0 ||
            slot.sex > 1) {
          continue;
        }
        final selected = selectedCharacterIndex == index;
        final id = 'character-$index-${selected ? 'selected' : 'frozen'}';
        final position = _characterPosition(index, slot, selected);
        _draw(canvas, id, position, useOrigin: false);
      }

      for (final spec in OriginalLoginLayout.characterSelectButtons) {
        final frame = frames[spec.id];
        if (frame == null) continue;
        final rect = spec.rectFor(
          Size(frame.width.toDouble(), frame.height.toDouble()),
          spriteOrigin: frame.origin,
        );
        _draw(canvas, spec.id, rect.topLeft, useOrigin: false);
      }
      return;
    }

    final dialog = frames['login-dialog'];
    if (dialog == null) return;
    final dialogOrigin = Offset(
      (size.width - dialog.width) / 2,
      (size.height - dialog.height) / 2,
    );
    _draw(canvas, 'login-dialog', dialogOrigin);

    for (final spec in OriginalLoginLayout.loginButtons) {
      final frame = frames[spec.id];
      if (frame == null) continue;
      final visualRect = spec.rectFor(
        Size(frame.width.toDouble(), frame.height.toDouble()),
        loginDialogOrigin: dialogOrigin,
        spriteOrigin: frame.origin,
      );
      _draw(canvas, spec.id, visualRect.topLeft, useOrigin: false);
    }
  }

  Offset _characterPosition(
    int index,
    DelphiCharacterSlot slot,
    bool selected,
  ) {
    late double baseX;
    late double baseY;
    late double selectedX;
    late double selectedY;
    switch (slot.job) {
      case 0:
        baseX = slot.sex == 0 ? 71 : 65;
        baseY = slot.sex == 0 ? 52 : 55;
        selectedX = baseX;
        selectedY = baseY;
        break;
      case 1:
        baseX = slot.sex == 0 ? 77 : 171;
        baseY = slot.sex == 0 ? 46 : 97;
        selectedX = slot.sex == 0 ? 77 : 141;
        selectedY = slot.sex == 0 ? 46 : 83;
        break;
      case 2:
        baseX = slot.sex == 0 ? 85 : 164;
        baseY = slot.sex == 0 ? 63 : 103;
        selectedX = slot.sex == 0 ? 85 : 141;
        selectedY = slot.sex == 0 ? 63 : 83;
        break;
    }
    final x = selected ? selectedX : baseX;
    final y = selected ? selectedY : baseY;
    return Offset(x + (index == 1 ? 340 : 0), y + (index == 1 ? 2 : 0));
  }

  @override
  bool shouldRepaint(covariant _OriginalLoginPainter oldDelegate) =>
      !identical(oldDelegate.images, images) ||
      !identical(oldDelegate.frames, frames) ||
      oldDelegate.doorFrameIndex != doorFrameIndex ||
      oldDelegate.doorFinished != doorFinished ||
      oldDelegate.selectedCharacterIndex != selectedCharacterIndex ||
      !identical(oldDelegate.characterSlots, characterSlots);
}

/// Keeps native diagnostic logging behind a tiny adapter so the login page
/// does not expose platform bridge details to its layout/painter.
class NativeBridgeLog {
  static Future<void> write(String line) async {
    // NativeBridge.writeLog is imported lazily through the platform adapter.
    await NativeBridge.writeLog(line);
  }
}
