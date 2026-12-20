import 'package:flutter/material.dart';
import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';
import 'dir_select_screen.dart';

class SplashScreen extends StatefulWidget {
  const SplashScreen({super.key});
  @override
  State<SplashScreen> createState() => _SplashScreenState();
}
class _SplashScreenState extends State<SplashScreen> {
  bool _working = false;
  String _message = '正在初始化客户端。';
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _initialize());
  }
  Future<void> _initialize() async {
    if (_working) return;
    setState(() { _working = true; _message = '正在请求文件访问权限……'; });
    final granted = await PermissionManager.instance.requestStoragePermission();
    if (!mounted) return;
    if (!granted) {
      setState(() {
        _working = false;
        _message = PermissionManager.instance.statusText.value;
      });
      return;
    }
    GameLogger.info('基础初始化完成，进入游戏目录配置。', tag: 'startup');
    Navigator.of(context).pushReplacement(
      MaterialPageRoute<void>(builder: (_) => const DirSelectScreen()),
    );
  }
  @override
  Widget build(BuildContext context) => Scaffold(
    body: SafeArea(
      child: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(mainAxisSize: MainAxisSize.min, children: [
            const Icon(Icons.shield_moon_outlined, size: 64),
            const SizedBox(height: 16),
            const Text('ybmir2', style: TextStyle(
              fontSize: 28, fontWeight: FontWeight.bold)),
            const SizedBox(height: 12),
            Text(_message, textAlign: TextAlign.center),
            const SizedBox(height: 20),
            if (_working) const CircularProgressIndicator()
            else FilledButton(onPressed: _initialize,
              child: const Text('重新请求权限')),
          ]),
        ),
      ),
    ),
  );
}
