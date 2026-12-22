import 'dart:async';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../core/bus/game_message.dart';
import '../core/bus/message_bus.dart';
import '../common/game_const.dart';
import '../core/resource/anniversary_wil_library.dart';
import '../core/resource/resource_manager.dart';
import '../platform/native_bridge.dart';
import 'original_login_layout.dart';
import 'viewport_transform.dart';

/// Original Delphi login scene. Every drawable and interactive element shares
/// one base-canvas transform, including the safe-area origin.
class OriginalLoginPage extends StatefulWidget {
  const OriginalLoginPage({super.key, required this.resourceManager});

  final ResourceManager resourceManager;

  @override
  State<OriginalLoginPage> createState() => _OriginalLoginPageState();
}

class _OriginalLoginPageState extends State<OriginalLoginPage> {
  static final List<OriginalSpriteSpec> _frameSpecs = <OriginalSpriteSpec>[
    OriginalLoginLayout.loginBackground,
    OriginalLoginLayout.loginDialog,
    ...OriginalLoginLayout.loginButtons.map(
      (button) => OriginalSpriteSpec(
        id: button.id,
        frameRef: button.frameRef,
        controlBaseAnchor: button.dialogOffset,
      ),
    ),
  ];

  final GlobalKey _sceneKey = GlobalKey();
  final _account = TextEditingController();
  final _password = TextEditingController();
  final _accountFocus = FocusNode();
  final _passwordFocus = FocusNode();
  late final MessageBus _messageBus;
  final Map<String, AnniversaryWilFrame> _frames = {};
  final Map<String, ui.Image> _images = {};
  String? _error;
  String _status = '正在预加载原版登录素材…';
  String? _lastCoordinateDiagnostic;
  bool _loading = true;
  bool _sending = false;

  @override
  void initState() {
    super.initState();
    _messageBus = MessageBus(onLog: _log);
    _messageBus.subscribe(MsgId.reqLogin, (message) {
      _log('ORIGINAL_LOGIN_MESSAGE_DISPATCH accountLength=${(message.payload['account'] as String? ?? '').length}');
    });
    unawaited(_precacheAssets());
  }

  void _log(String line) {
    unawaited(NativeBridge.writeLog(line));
  }

  void _logCoordinateDebug({
    required ViewportTransform transform,
    required EdgeInsets safeAreaPadding,
    required double statusBarHeight,
    required Rect dialogRect,
    required List<LoginControlRef> controls,
  }) {
    final backgroundDrawPos = transform.baseToRender(Offset.zero);
    final dialogFrame = _frames['login-dialog']!;
    final stoneBasePos = OriginalLoginLayout.spriteTopLeft(
      dialogRect.topLeft,
      dialogFrame.origin,
    );
    final stoneDrawPos = transform.baseToRender(stoneBasePos);
    final firstInputRect = transform.hotToRenderRect(
      OriginalLoginLayout.loginFields.first.rect,
    );
    final firstControl = controls.first;
    final firstButtonFrame = _frames[firstControl.id]!;
    final buttonDrawPos = transform.baseToRender(
      OriginalLoginLayout.spriteTopLeft(
        firstControl.controlBaseAnchor,
        firstButtonFrame.origin,
      ),
    );
    final diagnostic = <String>[
      '=== Login Coordinate Debug ===',
      'baseCanvas: ${transform.baseSize}',
      'viewportSize: ${transform.viewportSize}',
      'scale: ${transform.scale}',
      'viewOffset: ${transform.viewOffset}',
      'safeAreaPadding: $safeAreaPadding',
      'safeAreaPaddingTop: ${safeAreaPadding.top}',
      'statusBarHeight: $statusBarHeight',
      'backgroundDrawPos: $backgroundDrawPos',
      'stoneDrawPos: $stoneDrawPos',
      'inputRectRender: $firstInputRect',
      'buttonHotRectBase: ${firstControl.hotRect}',
      'buttonDrawPos: $buttonDrawPos',
      'coordinatePolicy: one transform; no manual/top/status offsets',
    ].join('\n');
    if (_lastCoordinateDiagnostic != diagnostic) {
      _lastCoordinateDiagnostic = diagnostic;
      _log(diagnostic);
    }
  }

  Future<void> _precacheAssets() async {
    try {
      for (final spec in _frameSpecs) {
        final library = switch (spec.frameRef.library) {
          OriginalImageLibrary.mainImages => 'WMainImages',
          OriginalImageLibrary.characterSelectionImages => 'WChrSelImages',
        };
        final frame = await widget.resourceManager.getFrame(
          library,
          spec.frameRef.frameIndex,
        );
        if (frame == null) {
          throw StateError(
            '原版登录素材缺失：$library[${spec.frameRef.frameIndex}]',
          );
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
      if (!mounted) return;
      setState(() {
        _loading = false;
        _status = '原版登录素材已就绪';
      });
      _log('ORIGINAL_LOGIN_ASSETS_READY count=${_images.length}');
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
    return OriginalLoginLayout.centeredDialogRect(
      Size(frame.width.toDouble(), frame.height.toDouble()),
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
    final message = GameMessage(
      id: MsgId.reqLogin,
      payload: <String, Object?>{
        'account': account,
        'password': password,
      },
    );
    _messageBus.enqueue(message);
    _messageBus.flush();
    if (mounted) {
      setState(() {
        _sending = false;
        _status = '登录请求已交给本地 MessageBus；服务器传输尚未接入';
      });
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

  Widget _buildInputField(
    OriginalInputFieldSpec field,
    ViewportTransform transform,
  ) {
    final rect = transform.hotToRenderRect(field.rect);
    return Positioned.fromRect(
      rect: rect,
      child: FittedBox(
        fit: BoxFit.fill,
        alignment: Alignment.topLeft,
        child: SizedBox(
          width: field.width,
          height: field.height,
          child: TextField(
            controller: field.password ? _password : _account,
            focusNode: field.password ? _passwordFocus : _accountFocus,
            obscureText: field.password,
            maxLength: field.maxLength,
            onSubmitted: field.password
                ? (_) => _submitLogin()
                : (_) => _passwordFocus.requestFocus(),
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
      ),
    );
  }

  Widget _buildButtonHitTarget(
    LoginControlRef control,
    ViewportTransform transform,
  ) {
    final renderRect = transform.hotToRenderRect(control.hotRect);
    return Positioned.fromRect(
      rect: renderRect,
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapUp: _sending
            ? null
            : (details) {
                final renderObject =
                    _sceneKey.currentContext?.findRenderObject();
                if (renderObject is! RenderBox) return;
                final renderPoint =
                    renderObject.globalToLocal(details.globalPosition);
                final basePoint = transform.renderToBase(renderPoint);
                if (control.hotRect.contains(basePoint)) {
                  unawaited(_activateButton(control.id));
                }
              },
        child: const SizedBox.expand(),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    if (_loading) {
      return Scaffold(body: Center(child: Text(_status)));
    }
    if (_error != null) {
      return Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Text(
              '原版登录界面初始化失败：\n$_error',
              textAlign: TextAlign.center,
            ),
          ),
        ),
      );
    }

    return Scaffold(
      backgroundColor: Colors.black,
      resizeToAvoidBottomInset: false,
      body: LayoutBuilder(
        builder: (context, constraints) {
          final media = MediaQuery.of(context);
          final safeAreaPadding = media.padding;
          final transform = ViewportTransform.contain(
            baseSize: OriginalLoginLayout.logicalSize,
            viewportSize: Size(
              constraints.maxWidth,
              constraints.maxHeight,
            ),
            safeAreaInsets: safeAreaPadding,
          );
          final dialogRect = _dialogRect();
          final controls = OriginalLoginLayout.resolveLoginControls(
            dialogRect.topLeft,
          );
          _logCoordinateDebug(
            transform: transform,
            safeAreaPadding: safeAreaPadding,
            statusBarHeight: media.viewPadding.top,
            dialogRect: dialogRect,
            controls: controls,
          );
          return Stack(
            key: _sceneKey,
            fit: StackFit.expand,
            children: [
              Positioned.fill(
                child: CustomPaint(
                  painter: _OriginalLoginPainter(
                    frames: _frames,
                    images: _images,
                    transform: transform,
                  ),
                ),
              ),
              for (final field in OriginalLoginLayout.loginFields)
                _buildInputField(field, transform),
              for (final control in controls)
                _buildButtonHitTarget(control, transform),
              Positioned(
                left: 8,
                bottom: 4,
                child: IgnorePointer(
                  child: Text(
                    _status,
                    style: const TextStyle(
                      color: Colors.white70,
                      fontSize: 10,
                    ),
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}

class _OriginalLoginPainter extends CustomPainter {
  const _OriginalLoginPainter({
    required this.frames,
    required this.images,
    required this.transform,
  });

  final Map<String, AnniversaryWilFrame> frames;
  final Map<String, ui.Image> images;
  final ViewportTransform transform;

  void _draw(
    Canvas canvas,
    String id,
    Offset controlBaseAnchor, {
    bool useSpriteOrigin = true,
  }) {
    final image = images[id];
    final frame = frames[id];
    if (image == null || frame == null) return;
    final spriteOrigin = useSpriteOrigin ? frame.origin : Offset.zero;
    final baseTopLeft = OriginalLoginLayout.spriteTopLeft(
      controlBaseAnchor,
      spriteOrigin,
    );
    final renderTopLeft = transform.baseToRender(baseTopLeft);
    final renderSize = transform.baseSizeToRender(
      Size(image.width.toDouble(), image.height.toDouble()),
    );
    final destination = Rect.fromLTWH(
      renderTopLeft.dx,
      renderTopLeft.dy,
      renderSize.width,
      renderSize.height,
    );
    canvas.drawImageRect(
      image,
      Rect.fromLTWH(
        0,
        0,
        image.width.toDouble(),
        image.height.toDouble(),
      ),
      destination,
      Paint()..filterQuality = FilterQuality.none,
    );
  }

  @override
  void paint(Canvas canvas, Size size) {
    // Background, stone panel and controls are all expressed in base-canvas
    // coordinates and independently mapped through this exact transform.
    final background = frames['login-background'];
    if (background != null) {
      final rect = OriginalLoginLayout.centeredBackgroundRect(
        OriginalLoginLayout.logicalSize,
        Size(
          background.width.toDouble(),
          background.height.toDouble(),
        ),
      );
      _draw(
        canvas,
        'login-background',
        rect.topLeft,
        useSpriteOrigin: false,
      );
    }

    final dialog = frames['login-dialog'];
    if (dialog != null) {
      final dialogRect = OriginalLoginLayout.centeredDialogRect(
        Size(dialog.width.toDouble(), dialog.height.toDouble()),
      );
      _draw(canvas, 'login-dialog', dialogRect.topLeft);
      final controls = OriginalLoginLayout.resolveLoginControls(
        dialogRect.topLeft,
      );
      for (final control in controls) {
        _draw(canvas, control.id, control.controlBaseAnchor);
      }
    }
  }

  @override
  bool shouldRepaint(covariant _OriginalLoginPainter oldDelegate) =>
      !identical(oldDelegate.images, images) ||
      !identical(oldDelegate.frames, frames) ||
      oldDelegate.transform.scale != transform.scale ||
      oldDelegate.transform.offset != transform.offset ||
      oldDelegate.transform.viewportSize != transform.viewportSize;
}

/// Keeps native diagnostic logging behind a tiny adapter.
class NativeBridgeLog {
  static Future<void> write(String line) async {
    await NativeBridge.writeLog(line);
  }
}
