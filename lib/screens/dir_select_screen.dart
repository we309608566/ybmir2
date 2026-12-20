import 'package:flutter/material.dart';

import '../manager/permission_manager.dart';

class DirSelectScreen extends StatefulWidget {
  const DirSelectScreen({super.key});
  @override
  State<DirSelectScreen> createState() => _DirSelectScreenState();
}

class _DirSelectScreenState extends State<DirSelectScreen> {
  final _manager = PermissionManager.instance;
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
    await _manager.selectMir2Directory();
    final valid = await _manager.validateMir2Root();
    if (!mounted) return;
    setState(() {
      _busy = false;
      _status = _manager.statusText.value;
    });
    if (valid) {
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
                  child: Text(_busy ? '正在检查目录…' : '重新检查目录'),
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
          child: Text('固定游戏目录校验通过。资源加载路径统一限定在 /storage/emulated/0/mir2。'),
        ),
      );
}
