import 'package:flutter/material.dart';

import '../bootstrap/game_boot_orchestrator.dart';
import '../manager/permission_manager.dart';

class DirSelectScreen extends StatefulWidget {
  const DirSelectScreen({super.key});
  @override
  State<DirSelectScreen> createState() => _DirSelectScreenState();
}

class _DirSelectScreenState extends State<DirSelectScreen> {
  final _orchestrator = GameBootOrchestrator();
  bool _busy = false;
  String _status = '固定搜索目录：${PermissionManager.defaultGameRootPath}';

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) => _validate());
  }

  Future<void> _validate() async {
    if (_busy) return;
    setState(() => _busy = true);
    final result = await _orchestrator.prepareGameData();
    if (!mounted) return;
    setState(() {
      _busy = false;
      _status = result.message;
    });
    if (result.success) {
      await Navigator.of(context).push(
        MaterialPageRoute<void>(
          builder: (_) => const _PreloadPlaceholderScreen(),
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('游戏目录检查')),
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.folder_open, size: 56),
                const SizedBox(height: 16),
                const SelectableText(
                  PermissionManager.defaultGameRootPath,
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 8),
                const Text(
                  '资源文件、地图文件和 server/ 服务端配置统一从此目录搜索。无需手动选择其他目录。',
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 16),
                Text(_status, textAlign: TextAlign.center),
                const SizedBox(height: 20),
                FilledButton(
                  onPressed: _busy ? null : _validate,
                  child: Text(_busy ? '正在校验并预热资源…' : '重新检查目录'),
                ),
              ],
            ),
          ),
        ),
      );
}

class _PreloadPlaceholderScreen extends StatelessWidget {
  const _PreloadPlaceholderScreen();

  @override
  Widget build(BuildContext context) => Scaffold(
        appBar: AppBar(title: const Text('游戏加载')),
        body: const Center(
          child: Text('资源索引预热检查通过。游戏资源目录：/storage/emulated/0/mir2'),
        ),
      );
}
