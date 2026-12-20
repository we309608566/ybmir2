import 'package:file_picker/file_picker.dart';
import 'package:flame/game.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'game/components/debug_panel.dart';
import 'game/components/npc_component.dart';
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
  NpcDialogData? _npcDialog;
  String? _questMessage;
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
      onNpcDialog: (dialog) {
        if (!mounted) return;
        setState(() => _npcDialog = dialog);
      },
    );
    setState(() {
      _game = game;
      _message = '正在加载地图与素材…';
    });
  }

  Widget _buildNpcDialog(NpcDialogData dialog) {
    return ColoredBox(
      color: const Color(0x66000000),
      child: Center(
        child: Dialog(
          backgroundColor: const Color(0xFF1D0B0B),
          shape: RoundedRectangleBorder(
            side: const BorderSide(color: Color(0xFFD4AF37), width: 1.5),
            borderRadius: BorderRadius.circular(8),
          ),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 460),
            child: Padding(
              padding: const EdgeInsets.fromLTRB(22, 18, 22, 18),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  const Text(
                    '比奇省向导',
                    style: TextStyle(
                      color: Color(0xFFD4AF37),
                      fontSize: 20,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                  const Divider(color: Color(0xFF8B2525), height: 22),
                  Text(
                    dialog.text,
                    style: const TextStyle(
                      color: Color(0xFFE8D8B0),
                      fontSize: 16,
                      height: 1.5,
                    ),
                  ),
                  const SizedBox(height: 14),
                  for (final option in dialog.options)
                    Padding(
                      padding: const EdgeInsets.only(top: 7),
                      child: OutlinedButton(
                        style: OutlinedButton.styleFrom(
                          foregroundColor: const Color(0xFFE8D8B0),
                          side: const BorderSide(color: Color(0xFF9B7528)),
                        ),
                        onPressed: () {
                          if (option.action == 'accept_quest') {
                            setState(() {
                              _questMessage = '已接受任务：击杀10只鸡';
                              _npcDialog = null;
                            });
                          } else {
                            setState(() => _npcDialog = null);
                          }
                        },
                        child: Text(option.text),
                      ),
                    ),
                  if (dialog.options.isEmpty)
                    Align(
                      alignment: Alignment.centerRight,
                      child: TextButton(
                        onPressed: () => setState(() => _npcDialog = null),
                        child: const Text(
                          '关闭',
                          style: TextStyle(color: Color(0xFFD4AF37)),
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
          if (_npcDialog != null)
            Positioned.fill(child: _buildNpcDialog(_npcDialog!)),
          if (_questMessage != null)
            Positioned(
              left: 0,
              right: 0,
              bottom: 12,
              child: Center(
                child: DecoratedBox(
                  decoration: BoxDecoration(
                    color: const Color(0xDD1D0B0B),
                    border: Border.all(color: const Color(0xFFD4AF37)),
                    borderRadius: BorderRadius.circular(6),
                  ),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 7),
                    child: Text(
                      _questMessage!,
                      style: const TextStyle(color: Color(0xFFE8D8B0)),
                    ),
                  ),
                ),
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
