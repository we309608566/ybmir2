import 'package:flutter/material.dart';
import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';

class DirSelectScreen extends StatefulWidget {
  const DirSelectScreen({super.key});
  @override
  State<DirSelectScreen> createState() => _DirSelectScreenState();
}
class _DirSelectScreenState extends State<DirSelectScreen> {
  final _permission = PermissionManager.instance;
  bool _working = false;
  String _message = '请选择包含 Hum.wil、map/、server/ 的 mir2 根目录。';

  Future<void> _chooseDirectory() async {
    if (_working) return;
    setState(() => _working = true);
    final path = await _permission.selectMir2Directory();
    if (!mounted) return;
    if (path == null) {
      setState(() { _working = false; _message = _permission.statusText.value; });
      return;
    }
    final valid = await _permission.validateMir2Root();
    if (!mounted) return;
    setState(() { _working = false; _message = _permission.statusText.value; });
    if (valid) {
      GameLogger.info('游戏根目录校验通过：$path', tag: 'directory');
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('目录校验通过，资源管理模块尚未接入。')),
      );
    } else {
      GameLogger.warn(_message, tag: 'directory');
    }
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('游戏目录配置')),
    body: SafeArea(
      child: Padding(
        padding: const EdgeInsets.all(20),
        child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
          const Icon(Icons.folder_open_outlined, size: 52),
          const SizedBox(height: 16),
          const Text('选择 mir2 游戏根目录', style: TextStyle(
            fontSize: 20, fontWeight: FontWeight.w600)),
          const SizedBox(height: 8),
          const Text('目录中必须包含 Hum.wil、map/ 和 server/。'),
          const SizedBox(height: 20),
          if (_permission.gameRootPath != null)
            SelectableText(_permission.gameRootPath!),
          const SizedBox(height: 12),
          Text(_message),
          const Spacer(),
          FilledButton.icon(
            onPressed: _working ? null : _chooseDirectory,
            icon: const Icon(Icons.folder),
            label: const Text('选择游戏目录并校验'),
          ),
          if (_working) ...[
            const SizedBox(height: 12),
            const Center(child: CircularProgressIndicator()),
          ],
        ]),
      ),
    ),
  );
}
