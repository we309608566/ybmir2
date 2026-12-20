import 'package:file_picker/file_picker.dart';
import 'package:flame/game.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'game/components/debug_panel.dart';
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
    return MaterialApp(
      title: '东夷蛮荒',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        brightness: Brightness.dark,
        scaffoldBackgroundColor: const Color(0xFF100707),
        colorScheme: const ColorScheme.dark(
          primary: Color(0xFFD4AF37),
          secondary: Color(0xFF8B2525),
          surface: Color(0xFF1D0B0B),
        ),
      ),
      initialRoute: '/',
      routes: <String, WidgetBuilder>{
        '/': (context) => LoginPage(
              onLogin: () => Navigator.of(context).pushNamed('/characters'),
            ),
        '/characters': (context) => CharacterSelectPage(
              onEnterGame: () => Navigator.of(context).pushNamed('/game'),
            ),
        '/game': (context) => const GamePage(),
      },
    );
  }
}

/// 资源选择与游戏画面。MAP/WIL/WIX 由用户从手机文件管理器选取。
class GamePage extends StatefulWidget {
  const GamePage({super.key});

  @override
  State<GamePage> createState() => _GamePageState();
}

class _GamePageState extends State<GamePage> {
  YbMir2Game? _game;
  String _message = '请选择一份 MAP、一份 WIL 和对应的 WIX 资源文件';

  Future<void> _selectResources() async {
    final result = await FilePicker.platform.pickFiles(
      allowMultiple: true,
      type: FileType.any,
      withData: false,
    );
    if (result == null) return;

    String? mapPath;
    String? wilPath;
    String? wixPath;
    for (final file in result.files) {
      final path = file.path;
      if (path == null) continue;
      final extension = (file.extension ?? '').toLowerCase();
      if (extension == 'map') mapPath = path;
      if (extension == 'wil') wilPath = path;
      if (extension == 'wix') wixPath = path;
    }

    if (mapPath == null || wilPath == null || wixPath == null) {
      setState(() {
        _message = '文件不完整：请同时选择 MAP、WIL、WIX 三种文件';
      });
      return;
    }

    final game = YbMir2Game(
      mapPath: mapPath,
      wilPath: wilPath,
      wixPath: wixPath,
    );
    setState(() {
      _game = game;
      _message = '正在加载地图与素材…';
    });
  }

  @override
  Widget build(BuildContext context) {
    final game = _game;
    if (game == null) {
      return Scaffold(
        backgroundColor: const Color(0xFF100707),
        appBar: AppBar(
          backgroundColor: const Color(0xFF1D0B0B),
          title: const Text('进入东夷蛮荒'),
        ),
        body: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Icon(Icons.folder_open, color: Color(0xFFD4AF37), size: 42),
              const SizedBox(height: 14),
              Text(
                _message,
                style: const TextStyle(color: Color(0xFFE8D8B0)),
              ),
              const SizedBox(height: 16),
              ElevatedButton(
                onPressed: _selectResources,
                child: const Text('选择本地游戏资源'),
              ),
            ],
          ),
        ),
      );
    }

    return Scaffold(
      body: Stack(
        fit: StackFit.expand,
        children: [
          GameWidget(game: game),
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
                tooltip: '返回角色选择',
                onPressed: () => Navigator.of(context).pop(),
                icon: const Icon(Icons.close, color: Color(0xFFD4AF37)),
              ),
            ),
          ),
        ],
      ),
    );
  }
}
