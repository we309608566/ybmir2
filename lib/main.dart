import 'package:flame/game.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'core/permission_handler.dart';
import 'core/vfs.dart';
import 'game/debug_panel.dart';
import 'game/ybmir2_game.dart';
import 'ui/character_select_page.dart';
import 'ui/login_page.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await SystemChrome.setPreferredOrientations(const <DeviceOrientation>[
    DeviceOrientation.landscapeLeft,
    DeviceOrientation.landscapeRight,
  ]);
  await SystemChrome.setEnabledSystemUIMode(SystemUiMode.immersiveSticky);
  runApp(const YbMir2App());
}

class YbMir2App extends StatelessWidget {
  const YbMir2App({super.key});

  @override
  Widget build(BuildContext context) {
    return const MaterialApp(
      title: '东夷蛮荒',
      debugShowCheckedModeBanner: false,
      home: StartupGate(),
    );
  }
}

/// 启动门：先取得 Android 全文件访问权限，再初始化固定资源根目录。
class StartupGate extends StatefulWidget {
  const StartupGate({super.key});

  @override
  State<StartupGate> createState() => _StartupGateState();
}

class _StartupGateState extends State<StartupGate> with WidgetsBindingObserver {
  bool _checking = true;
  bool _granted = false;
  bool _navigating = false;
  bool _initialRequestDone = false;
  String _message = '正在检查资源访问权限…';

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _check();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _check();
  }

  Future<void> _check() async {
    var granted = await Mir2PermissionHandler.hasAccess();
    if (!granted && !_initialRequestDone) {
      _initialRequestDone = true;
      granted = await Mir2PermissionHandler.requestAccess();
    }
    if (!mounted) return;
    setState(() {
      _granted = granted;
      _checking = false;
      _message = granted
          ? '正在检查 /storage/emulated/0/mir2/'
          : '需要授予“所有文件访问权限”，才能读取原版 MAP/WIL/WIX 素材。';
    });
    if (granted) await _openOriginalLogin();
  }

  Future<void> _request() async {
    _initialRequestDone = true;
    setState(() {
      _checking = true;
      _message = '正在打开 Android 文件访问授权…';
    });
    final granted = await Mir2PermissionHandler.requestAccess();
    if (!mounted) return;
    setState(() {
      _granted = granted;
      _checking = false;
    });
    if (granted) await _openOriginalLogin();
  }

  Future<void> _openOriginalLogin() async {
    if (_navigating) return;
    _navigating = true;
    try {
      final vfs = await Mir2Vfs.initialize();
      final pair = await vfs.wilPair('Prguse');
      if (!mounted) return;
      Navigator.of(context).pushReplacement(
        MaterialPageRoute<void>(
          builder: (loginContext) => LoginPage(
            prguseWil: pair.wil.path,
            prguseWix: pair.wix.path,
            onLogin: () => Navigator.of(loginContext).push(
              MaterialPageRoute<void>(
                builder: (context) => CharacterSelectPage(
                  onEnterGame: () => Navigator.of(context).push(
                    MaterialPageRoute<void>(
                      builder: (_) => GamePage(vfs: vfs),
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      );
    } catch (error) {
      _navigating = false;
      if (!mounted) return;
      setState(() {
        _message = '资源目录或登录素材缺失：$error\n请确认目录结构：mir2/Data/Prguse.wil、Prguse.wix';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    if (_checking) {
      return Scaffold(body: Center(child: Text(_message, textAlign: TextAlign.center)));
    }
    return Scaffold(
      body: Center(
        child: ConstrainedBox(
          constraints: const BoxConstraints(maxWidth: 420),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Text(_message, textAlign: TextAlign.center),
              const SizedBox(height: 18),
              ElevatedButton(
                onPressed: _request,
                child: const Text('授予所有文件访问权限并继续'),
              ),
              if (_granted)
                const Text('已授权，但资源目录初始化失败；请检查 mir2 目录。'),
            ],
          ),
        ),
      ),
    );
  }
}

class GamePage extends StatefulWidget {
  const GamePage({super.key, required this.vfs});

  final Mir2Vfs vfs;

  @override
  State<GamePage> createState() => _GamePageState();
}

class _GamePageState extends State<GamePage> {
  late final YbMir2Game _game;

  @override
  void initState() {
    super.initState();
    _game = YbMir2Game(resourceRoot: widget.vfs.rootPath);
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          // GameWidget 仅驱动 Flame update；render() 被覆盖为空。
          IgnorePointer(child: GameWidget(game: _game)),
          Positioned.fill(
            child: AnimatedBuilder(
              animation: _game.frameNotifier,
              builder: (context, _) => CustomPaint(painter: _game.painter),
            ),
          ),
          const Positioned(
            left: 10,
            top: 10,
            child: SafeArea(child: DebugPanel()),
          ),
          Positioned(
            right: 10,
            top: 8,
            child: SafeArea(
              child: IconButton(
                tooltip: '返回登录界面',
                onPressed: () => Navigator.of(context).popUntil((route) => route.isFirst),
                icon: const Icon(Icons.close),
              ),
            ),
          ),
        ],
      ),
    );
  }

  @override
  void dispose() {
    super.dispose();
  }
}
