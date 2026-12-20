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
  String _status = '请选择包含 Hum.wil、map/、server/ 的 mir2 根目录';
  Future<void> _select() async {
    if (_busy) return; setState(() => _busy = true);
    final selected = await _manager.selectMir2Directory();
    if (!mounted) return;
    if (!selected) { setState(() { _busy = false; _status = _manager.statusText.value; }); return; }
    final valid = await _manager.validateMir2Root();
    if (!mounted) return;
    setState(() { _busy = false; _status = _manager.statusText.value; });
    if (valid) await Navigator.of(context).push(MaterialPageRoute<void>(builder: (_) => const _PreloadPlaceholderScreen()));
  }
  @override
  Widget build(BuildContext context) => Scaffold(appBar: AppBar(title: const Text('选择游戏目录')),
    body: Center(child: Padding(padding: const EdgeInsets.all(24), child: Column(mainAxisSize: MainAxisSize.min, children: [
      const Icon(Icons.folder_open, size: 56), const SizedBox(height: 16), Text(_status, textAlign: TextAlign.center),
      if (_manager.gameRootPath != null) ...[const SizedBox(height: 8), SelectableText(_manager.gameRootPath!, textAlign: TextAlign.center)],
      const SizedBox(height: 20), FilledButton(onPressed: _busy ? null : _select, child: Text(_busy ? '正在校验…' : '选择 mir2 文件夹')),
    ]))));
}
class _PreloadPlaceholderScreen extends StatelessWidget {
  const _PreloadPlaceholderScreen();
  @override
  Widget build(BuildContext context) => Scaffold(appBar: AppBar(title: const Text('游戏加载')),
    body: const Center(child: Text('阶段 1：目录校验已通过。资源预热将在阶段 2 实现。')));
}
