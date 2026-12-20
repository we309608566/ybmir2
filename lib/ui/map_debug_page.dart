import 'dart:io';
import 'package:flutter/material.dart';
import '../core/map_parser.dart';
import '../core/path_manager.dart';

/// 只验证地图二进制布局，不执行 Flame 绘制。
class MapDebugPage extends StatefulWidget {
  const MapDebugPage({super.key});
  @override
  State<MapDebugPage> createState() => _MapDebugPageState();
}

class _MapDebugPageState extends State<MapDebugPage> {
  static const Color _gold = Color(0xFFD4AF37);
  final List<String> _logs = <String>[];
  final ScrollController _scroll = ScrollController();
  bool _busy = false;
  String? _path;

  void _log(String value) {
    if (!mounted) return;
    setState(() => _logs.add(value));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_scroll.hasClients) _scroll.jumpTo(_scroll.position.maxScrollExtent);
    });
  }

  Future<void> _parseMap() async {
    if (_busy) return;
    setState(() { _busy = true; _logs.clear(); });
    try {
      final paths = await PathManager.loadPaths();
      final path = '${paths.clientAssets}/Map/0.map';
      _path = path;
      _log('[INFO] 默认地图：$path');
      await MapParser.parse(path, onLog: _log);
    } on FileSystemException catch (e) {
      _log('[ERROR] 文件访问失败：${e.message}');
      _log('[HINT] 确认 0.map 位于客户端目录/Map/，并检查 Android 文件访问权限。');
    } on FormatException catch (e) {
      _log('[FORMAT ERROR] $e');
    } catch (e) {
      _log('[ERROR] $e');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  void dispose() { _scroll.dispose(); super.dispose(); }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Phase 2.1 · 地图结构诊断')),
    body: SafeArea(child: Padding(
      padding: const EdgeInsets.all(12),
      child: Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
        ElevatedButton.icon(
          onPressed: _busy ? null : _parseMap,
          icon: _busy ? const SizedBox(width: 16, height: 16,
            child: CircularProgressIndicator(strokeWidth: 2)) : const Icon(Icons.science_outlined),
          label: Text(_busy ? '正在解析...' : '解析 0.map'),
        ),
        if (_path != null) Padding(padding: const EdgeInsets.symmetric(vertical: 5),
          child: Text(_path!, style: const TextStyle(color: Colors.white60, fontSize: 11))),
        const Text('诊断日志（仅解析，不绘制地图）',
          style: TextStyle(color: _gold, fontWeight: FontWeight.bold)),
        const SizedBox(height: 6),
        Expanded(child: Container(
          decoration: BoxDecoration(color: const Color(0xFF100909),
            border: Border.all(color: const Color(0xFF5A3D24)), borderRadius: BorderRadius.circular(6)),
          child: _logs.isEmpty
            ? const Center(child: Text('点击“解析 0.map”开始', style: TextStyle(color: Colors.white38)))
            : ListView.builder(controller: _scroll, padding: const EdgeInsets.all(10),
              itemCount: _logs.length, itemBuilder: (_, i) => Padding(
                padding: const EdgeInsets.only(bottom: 5),
                child: SelectableText(_logs[i], style: const TextStyle(color: _gold,
                  fontSize: 11, height: 1.35, fontFamily: 'monospace')),
              )),
        )),
      ]),
    )),
  );
}
