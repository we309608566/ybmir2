import 'dart:io';
import 'dart:math' as math;
import 'package:flutter/material.dart';

import '../core/wil_parser.dart';
import '../game/texture_cache.dart';

/// 原版界面资源索引配置。
/// 索引必须通过实际 Prguse.wil 素材表核对；这里不伪称已确认原版编号。
class OriginalUiAssets {
  const OriginalUiAssets({
    this.background = 0,
    this.loginButton = 1,
    this.exitButton = 2,
    this.accountField = -1,
    this.passwordField = -1,
    this.loginBounds = const Rect.fromLTWH(285, 420, 230, 58),
    this.exitBounds = const Rect.fromLTWH(535, 420, 90, 58),
    this.accountBounds = const Rect.fromLTWH(312, 294, 192, 34),
    this.passwordBounds = const Rect.fromLTWH(312, 336, 192, 34),
  });

  final int background;
  final int loginButton;
  final int exitButton;
  final int accountField;
  final int passwordField;
  final Rect loginBounds;
  final Rect exitBounds;
  final Rect accountBounds;
  final Rect passwordBounds;
}

/// 原版坐标系下的点击热区，不负责绘制。
class HitBox {
  const HitBox({
    required this.x,
    required this.y,
    required this.width,
    required this.height,
    required this.actionId,
  });

  final double x;
  final double y;
  final double width;
  final double height;
  final String actionId;

  bool contains(double px, double py) =>
      px >= x && py >= y && px < x + width && py < y + height;
}

/// 仅从 Prguse.wil 读取图像。没有 Canvas 绘制按钮、边框或文字。
class OriginalUIRenderer extends CustomPainter {
  OriginalUIRenderer({
    required this.textures,
    required this.assets,
    required this.designSize,
    this.revision = 0,
  });

  final TextureCache textures;
  final OriginalUiAssets assets;
  final Size designSize;
  final int revision;

  List<HitBox> get hitBoxes => <HitBox>[
        HitBox(x: assets.loginBounds.left, y: assets.loginBounds.top, width: assets.loginBounds.width, height: assets.loginBounds.height, actionId: 'login'),
        HitBox(x: assets.exitBounds.left, y: assets.exitBounds.top, width: assets.exitBounds.width, height: assets.exitBounds.height, actionId: 'exit'),
      ];

  static final Paint _uiPaint = Paint()..filterQuality = FilterQuality.low;

  @override
  void paint(Canvas canvas, Size size) {
    final scale = math.min(size.width / designSize.width, size.height / designSize.height).toDouble();
    final offsetX = (size.width - designSize.width * scale) * 0.5;
    final offsetY = (size.height - designSize.height * scale) * 0.5;
    canvas.save();
    canvas.translate(offsetX, offsetY);
    canvas.scale(scale, scale);
    _drawImage(canvas, assets.background, Rect.fromLTWH(
      0, 0, designSize.width, designSize.height,
    ));
    _drawImage(canvas, assets.loginButton, assets.loginBounds);
    _drawImage(canvas, assets.exitButton, assets.exitBounds);
    canvas.restore();
  }

  void _drawImage(Canvas canvas, int index, Rect destination) {
    if (index < 0) return;
    final image = textures.imageAt(index);
    if (image == null) return;
    canvas.drawImageRect(
      image,
      Rect.fromLTWH(0, 0, image.width.toDouble(), image.height.toDouble()),
      destination,
      _uiPaint,
    );
  }

  @override
  bool shouldRepaint(covariant OriginalUIRenderer oldDelegate) =>
      !identical(textures, oldDelegate.textures) ||
      revision != oldDelegate.revision ||
      assets.background != oldDelegate.assets.background ||
      assets.loginButton != oldDelegate.assets.loginButton ||
      assets.exitButton != oldDelegate.assets.exitButton ||
      assets.loginBounds != oldDelegate.assets.loginBounds ||
      assets.exitBounds != oldDelegate.assets.exitBounds ||
      assets.accountBounds != oldDelegate.assets.accountBounds ||
      assets.passwordBounds != oldDelegate.assets.passwordBounds;
}

/// 原版登录页：WIL 负责背景和按钮，Flutter 原生输入控件仅覆盖账号/密码热区。
class OriginalLoginPage extends StatefulWidget {
  const OriginalLoginPage({
    super.key,
    required this.prguseWil,
    required this.prguseWix,
    required this.onLogin,
    this.assets = const OriginalUiAssets(),
  });

  final String prguseWil;
  final String prguseWix;
  final VoidCallback onLogin;
  final OriginalUiAssets assets;

  @override
  State<OriginalLoginPage> createState() => _OriginalLoginPageState();
}

class _OriginalLoginPageState extends State<OriginalLoginPage> {
  TextureCache? _textures;
  Size _designSize = const Size(800, 600);
  String? _loadError;
  final TextEditingController _account = TextEditingController();
  final TextEditingController _password = TextEditingController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    try {
      final parser = await WilParser.fromFiles(
        wilFile: File(widget.prguseWil),
        wixFile: File(widget.prguseWix),
      );
      final cache = TextureCache(parser);
      final background = widget.assets.background;
      final backgroundInfo = background >= 0 &&
              background < parser.imageCount &&
              parser.offsets[background] != 0
          ? parser.getImageInfo(background)
          : null;
      final designSize = backgroundInfo == null
          ? const Size(800, 600)
          : Size(backgroundInfo.width.toDouble(), backgroundInfo.height.toDouble());
      final indices = <int>{
        widget.assets.background,
        widget.assets.loginButton,
        widget.assets.exitButton,
      }..removeWhere((index) => index < 0 || index >= parser.imageCount || parser.offsets[index] == 0);
      for (final index in indices) {
        await cache.preload(index);
      }
      if (!mounted) {
        cache.dispose();
        return;
      }
      setState(() {
        _textures = cache;
        _designSize = designSize;
      });
    } catch (error) {
      if (mounted) setState(() => _loadError = error.toString());
    }
  }

  @override
  void dispose() {
    _account.dispose();
    _password.dispose();
    _textures?.dispose();
    super.dispose();
  }

  void _tap(TapUpDetails details, Size size) {
    final scale = math.min(size.width / _designSize.width, size.height / _designSize.height).toDouble();
    final offsetX = (size.width - _designSize.width * scale) * 0.5;
    final offsetY = (size.height - _designSize.height * scale) * 0.5;
    final x = (details.localPosition.dx - offsetX) / scale;
    final y = (details.localPosition.dy - offsetY) / scale;
    final renderer = OriginalUIRenderer(textures: _textures!, assets: widget.assets, designSize: _designSize);
    for (final hitBox in renderer.hitBoxes) {
      if (!hitBox.contains(x, y)) continue;
      if (hitBox.actionId == 'login') widget.onLogin();
      return;
    }
  }

  @override
  Widget build(BuildContext context) {
    final textures = _textures;
    if (textures == null) {
      return Scaffold(
        body: Center(
          child: Text(
            _loadError ?? '正在读取原版登录素材…',
            textAlign: TextAlign.center,
          ),
        ),
      );
    }

    return Scaffold(
      body: LayoutBuilder(
        builder: (context, constraints) {
          final size = Size(constraints.maxWidth, constraints.maxHeight);
          return GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTapUp: (details) => _tap(details, size),
            child: Stack(
              fit: StackFit.expand,
              children: [
                CustomPaint(
                  painter: OriginalUIRenderer(
                    textures: textures,
                    assets: widget.assets,
                    designSize: _designSize,
                  ),
                ),
                // 输入框是系统原生输入控件，位置仅覆盖原版界面预留区域。
                Positioned.fromRect(
                  rect: _screenRect(widget.assets.accountBounds, size),
                  child: _input(_account, '账号', false),
                ),
                Positioned.fromRect(
                  rect: _screenRect(widget.assets.passwordBounds, size),
                  child: _input(_password, '密码', true),
                ),
              ],
            ),
          );
        },
      ),
    );
  }

  Rect _screenRect(Rect source, Size size) {
    final scale = math.min(size.width / _designSize.width, size.height / _designSize.height).toDouble();
    final offsetX = (size.width - _designSize.width * scale) * 0.5;
    final offsetY = (size.height - _designSize.height * scale) * 0.5;
    return Rect.fromLTWH(
      offsetX + source.left * scale,
      offsetY + source.top * scale,
      source.width * scale,
      source.height * scale,
    );
  }

  Widget _input(TextEditingController controller, String hint, bool obscure) {
    return TextField(
      controller: controller,
      obscureText: obscure,
      style: const TextStyle(color: Colors.white, fontSize: 14),
      decoration: InputDecoration(
        hintText: hint,
        isDense: true,
        filled: true,
        fillColor: const Color(0x66000000),
        contentPadding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8),
        border: InputBorder.none,
      ),
    );
  }
}
