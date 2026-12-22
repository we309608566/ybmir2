import 'dart:async';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../app/client_bootstrap_config.dart';
import '../app/client_flow_coordinator.dart';
import '../app/delphi_pre_game_flow_controller.dart';
import '../core/network/delphi_login_responses.dart';
import '../common/game_const.dart';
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
  ];

  final _account = TextEditingController();
  final _password = TextEditingController();
  final _accountFocus = FocusNode();
  final _passwordFocus = FocusNode();
  late final ClientFlowCoordinator _flowCoordinator;
  late final DelphiPreGameFlowController _flowController;
  final List<DelphiServerListEntry> _serverEntries = [];
  final List<DelphiCharacterSlot> _characterSlots = [];
  Timer? _doorTimer;
  int _doorFrameIndex = -1;
  bool _doorFinished = false;
  bool _serverDialogOpen = false;
  bool _characterDialogOpen = false;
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
      onServerList: _showServerSelection,
      onCharacterList: _showCharacterSelection,
      onCharacterGatewayReady: _playDoorAnimation,
      onGameEntered: (_) {
        if (mounted) {
          setState(() {
            _sending = false;
            _status = 'RunGate 已确认登录；游戏场景渲染接入仍待完成';
          });
        }
      },
      onError: _setFlowError,
      onStatus: _setFlowStatus,
      onAnnouncement: (_) => _setFlowStatus('收到服务器公告数据'),
      onAccountUpdateRequired: (_) => _setFlowStatus('服务器要求补全账号资料'),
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
        setState(() => _status = '原版新建账号窗口尚未移植，未伪造操作');
        _log('ORIGINAL_LOGIN_ACTION_UNAVAILABLE action=new-account');
        break;
      case 'login-change-password':
        setState(() => _status = '原版修改密码窗口尚未移植，未伪造操作');
        _log('ORIGINAL_LOGIN_ACTION_UNAVAILABLE action=change-password');
        break;
    }
  }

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
      _flowController.login(account, password);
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
                      ),
                    ),
                  ),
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
                  for (final spec in OriginalLoginLayout.loginButtons)
                    _buildButtonHitTarget(spec),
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
  const _OriginalLoginPainter({required this.frames, required this.images});

  final Map<String, AnniversaryWilFrame> frames;
  final Map<String, ui.Image> images;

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

  @override
  bool shouldRepaint(covariant _OriginalLoginPainter oldDelegate) =>
      !identical(oldDelegate.images, images) ||
      !identical(oldDelegate.frames, frames);
}

/// Keeps native diagnostic logging behind a tiny adapter so the login page
/// does not expose platform bridge details to its layout/painter.
class NativeBridgeLog {
  static Future<void> write(String line) async {
    // NativeBridge.writeLog is imported lazily through the platform adapter.
    await NativeBridge.writeLog(line);
  }
}
