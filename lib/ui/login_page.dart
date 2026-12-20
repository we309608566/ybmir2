import 'dart:math' as math;
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import '../core/wil_loader.dart';
import 'hit_area_system.dart';
import 'wil_ui_renderer.dart';

/// WIL 背景 + 透明热区登录页。视觉元素全部来自原版素材。
class LoginPage extends StatefulWidget {
  const LoginPage({super.key, required this.prguseWil, required this.prguseWix, required this.onLogin, this.backgroundIndex = 0});
  final String prguseWil;
  final String prguseWix;
  final VoidCallback onLogin;
  final int backgroundIndex;
  @override
  State<LoginPage> createState() => _LoginPageState();
}

class _LoginPageState extends State<LoginPage> {
  WilLoader? _loader;
  Size _designSize = const Size(800, 600);
  String? _loadError;
  String? _activeInput;
  final TextEditingController _account = TextEditingController();
  final TextEditingController _password = TextEditingController();
  final FocusNode _inputFocus = FocusNode();

  @override
  void initState() { super.initState(); _load(); }

  Future<void> _load() async {
    WilLoader? loader;
    try {
      loader = await WilLoader.load(wilPath: widget.prguseWil, wixPath: widget.prguseWix);
      final image = await loader.loadImage(widget.backgroundIndex);
      if (!mounted) { loader.dispose(); return; }
      setState(() {
        _loader = loader;
        _designSize = Size(image.width.toDouble(), image.height.toDouble());
      });
    } catch (error) {
      loader?.dispose();
      if (mounted) setState(() => _loadError = error.toString());
    }
  }

  @override
  void dispose() {
    _account.dispose(); _password.dispose(); _inputFocus.dispose();
    _loader?.dispose(); super.dispose();
  }

  double _scale(Size size) => math.min(size.width / _designSize.width, size.height / _designSize.height).toDouble();
  Offset _toDesign(Offset p, Size size) {
    final s = _scale(size);
    return Offset((p.dx - (size.width - _designSize.width * s) / 2) / s,
        (p.dy - (size.height - _designSize.height * s) / 2) / s);
  }
  Rect _toScreen(Rect r, Size size) {
    final s = _scale(size);
    final dx = (size.width - _designSize.width * s) / 2;
    final dy = (size.height - _designSize.height * s) / 2;
    return Rect.fromLTWH(dx + r.left * s, dy + r.top * s, r.width * s, r.height * s);
  }

  void _handleAction(String? id) {
    switch (id) {
      case 'account_input':
      case 'password_input':
        setState(() => _activeInput = id == 'account_input' ? 'account' : 'password');
        WidgetsBinding.instance.addPostFrameCallback((_) { if (mounted) _inputFocus.requestFocus(); });
        break;
      case 'start_game':
        setState(() => _activeInput = null);
        FocusScope.of(context).unfocus();
        widget.onLogin();
        break;
      case 'exit_game': SystemNavigator.pop(); break;
      default:
        setState(() => _activeInput = null);
        FocusScope.of(context).unfocus();
    }
  }

  @override
  Widget build(BuildContext context) {
    final loader = _loader;
    if (loader == null) {
      return Scaffold(backgroundColor: Colors.black, body: Center(
        child: Text(_loadError ?? '正在读取 Prguse.wil 原版登录素材…',
          textAlign: TextAlign.center, style: const TextStyle(color: Colors.white))));
    }
    return Scaffold(backgroundColor: Colors.black, body: LayoutBuilder(builder: (context, c) {
      final size = Size(c.maxWidth, c.maxHeight);
      final accountActive = _activeInput == 'account';
      final area = accountActive ? LoginSceneHitAreas.accountInput.rect : LoginSceneHitAreas.passwordInput.rect;
      return GestureDetector(
        behavior: HitTestBehavior.opaque,
        onTapDown: (d) {
          final renderer = WilUiRenderer(wilLoader: loader, designSize: _designSize, backgroundIndex: widget.backgroundIndex);
          _handleAction(renderer.actionAt(_toDesign(d.localPosition, size)));
        },
        child: Stack(fit: StackFit.expand, children: <Widget>[
          CustomPaint(painter: WilUiRenderer(wilLoader: loader, designSize: _designSize, backgroundIndex: widget.backgroundIndex)),
          if (_activeInput != null)
            Positioned.fromRect(rect: _toScreen(area, size), child: Material(
              type: MaterialType.transparency,
              child: TextField(
                controller: accountActive ? _account : _password,
                focusNode: _inputFocus,
                autofocus: true,
                obscureText: !accountActive,
                textInputAction: TextInputAction.done,
                onSubmitted: (_) => setState(() => _activeInput = null),
                style: const TextStyle(color: Colors.white, fontSize: 14),
                cursorColor: Colors.white,
                decoration: const InputDecoration(border: InputBorder.none, isDense: true,
                  contentPadding: EdgeInsets.symmetric(horizontal: 6, vertical: 7)),
              ),
            )),
        ]),
      );
    }));
  }
}
