import 'dart:io';

import 'package:flutter/material.dart';

import '../core/hum_analyzer.dart';
import '../core/map_parser.dart';
import '../core/path_manager.dart';
import '../core/wil_parser.dart';
import '../game/components/map_component.dart';
import 'map_render_page.dart';

/// Delphi 原版 .MAP 与 Hum.wil 帧索引诊断页面。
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
  bool _humBusy = false;
  String? _path;
  List<HumFrameSample> _humSamples = <HumFrameSample>[];

  void _log(String value) {
    if (!mounted) return;
    setState(() => _logs.add(value));
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_scroll.hasClients) {
        _scroll.jumpTo(_scroll.position.maxScrollExtent);
      }
    });
  }

  Future<void> _parseMap() async {
    if (_busy) return;

    setState(() {
      _busy = true;
      _logs.clear();
    });

    try {
      final paths = await PathManager.loadPaths();
      final path = '${paths.clientAssets}/Map/0.map';
      _path = path;
      _log('[INFO] 默认测试地图：$path');
      await MapParser.parse(path, onLog: _log);
    } on FileSystemException catch (error) {
      _log('[ERROR] 文件访问失败：${error.message}');
      _log('[HINT] 确认 0.map 位于客户端目录/Map/，并检查 Android 文件访问权限。');
    } on FormatException catch (error) {
      _log('[FORMAT ERROR] $error');
    } catch (error) {
      _log('[ERROR] $error');
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _analyzeHum() async {
    if (_humBusy) return;
    setState(() {
      _humBusy = true;
      _humSamples = <HumFrameSample>[];
    });

    try {
      final paths = await PathManager.loadPaths();
      final dataDir = Directory('${paths.clientAssets}/Data');
      final rootHum = File('${paths.clientAssets}/Hum.wil');
      final dataHum = File('${dataDir.path}/Hum.wil');
      final humFile = await dataHum.exists() ? dataHum : rootHum;
      if (!await humFile.exists()) {
        throw FileSystemException('找不到 Hum.wil', humFile.path);
      }

      _log('[HUM] loading: ${humFile.path}');
      final parser = await WilParser.load(humFile.path);
      for (final line in HumAnalyzer.diagnosticSummary(parser).split('\n')) {
        _log(line);
      }
      final samples = await HumAnalyzer.loadFirst100(parser);
      if (!mounted) return;
      setState(() => _humSamples = samples);
      _log('[HUM] preview ready: ${samples.length} frames, 8 columns.');
      _log('[HUM] 图片索引按原始顺序展示；请观察动作连续区间，不在此阶段启用猜测性动画。');
    } on FileSystemException catch (error) {
      _log('[HUM][ERROR] 文件访问失败：${error.message}');
      _log('[HUM][HINT] 检查 Hum.wil 与同名 Hum.wix 是否在 Data/ 或客户端根目录。');
    } on FormatException catch (error) {
      _log('[HUM][FORMAT ERROR] $error');
    } catch (error) {
      _log('[HUM][ERROR] $error');
    } finally {
      if (mounted) setState(() => _humBusy = false);
    }
  }

  @override
  void dispose() {
    _scroll.dispose();
    super.dispose();
  }

  Widget _buildHumPreview() {
    if (_humSamples.isEmpty) return const SizedBox.shrink();
    return SizedBox(
      height: 260,
      child: GridView.builder(
        itemCount: _humSamples.length,
        gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
          crossAxisCount: HumAnalyzer.columns,
          crossAxisSpacing: 3,
          mainAxisSpacing: 4,
          childAspectRatio: 1.05,
        ),
        itemBuilder: (context, index) {
          final sample = _humSamples[index];
          return Container(
            decoration: BoxDecoration(
              color: const Color(0xFF1B1411),
              border: Border.all(color: const Color(0xFF5A3D24)),
              borderRadius: BorderRadius.circular(3),
            ),
            padding: const EdgeInsets.all(2),
            child: Column(
              children: [
                Expanded(
                  child: sample.image == null
                      ? const Center(
                          child: Icon(Icons.broken_image,
                              color: Colors.white30, size: 18),
                        )
                      : RawImage(
                          image: sample.image,
                          fit: BoxFit.contain,
                          filterQuality: FilterQuality.none,
                        ),
                ),
                Text(
                  '#${sample.index}',
                  style: const TextStyle(
                    color: _gold,
                    fontSize: 9,
                    fontFamily: 'monospace',
                  ),
                ),
              ],
            ),
          );
        },
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Phase 3 · 人物帧索引诊断')),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(12),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              ElevatedButton.icon(
                onPressed: () => Navigator.of(context).push(
                  MaterialPageRoute<void>(builder: (_) => const MapRenderPage()),
                ),
                icon: const Icon(Icons.sports_esports),
                label: const Text('进入游戏渲染'),
              ),
              const SizedBox(height: 6),
              Row(
                children: [
                  Expanded(
                    child: ElevatedButton.icon(
                      onPressed: _busy ? null : _parseMap,
                      icon: _busy
                          ? const SizedBox(
                              width: 16,
                              height: 16,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.science_outlined),
                      label: Text(_busy ? '正在解析...' : '解析 0.map'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: ElevatedButton.icon(
                      onPressed: _humBusy ? null : _analyzeHum,
                      icon: _humBusy
                          ? const SizedBox(
                              width: 16,
                              height: 16,
                              child: CircularProgressIndicator(strokeWidth: 2),
                            )
                          : const Icon(Icons.animation),
                      label: Text(_humBusy ? '读取帧中...' : '诊断 Hum.wil 前100帧'),
                    ),
                  ),
                ],
              ),
              if (_path != null)
                Padding(
                  padding: const EdgeInsets.symmetric(vertical: 5),
                  child: Text(
                    _path!,
                    style: const TextStyle(color: Colors.white60, fontSize: 11),
                  ),
                ),
              if (_humSamples.isNotEmpty) ...[
                const SizedBox(height: 5),
                const Text(
                  'Hum.wil 原始索引预览（每行 8 张）',
                  style: TextStyle(color: _gold, fontWeight: FontWeight.bold),
                ),
                const SizedBox(height: 4),
                _buildHumPreview(),
              ],
              ValueListenableBuilder<String>(
                valueListenable: MapComponent.perfLine,
                builder: (_, line, __) => Padding(
                  padding: const EdgeInsets.symmetric(vertical: 4),
                  child: SelectableText(
                    line,
                    style: const TextStyle(
                      color: _gold,
                      fontSize: 11,
                      fontFamily: 'monospace',
                    ),
                  ),
                ),
              ),
              const Text(
                '地图与人物素材诊断日志',
                style: TextStyle(color: _gold, fontWeight: FontWeight.bold),
              ),
              const SizedBox(height: 6),
              Expanded(
                child: Container(
                  decoration: BoxDecoration(
                    color: const Color(0xFF100909),
                    border: Border.all(color: const Color(0xFF5A3D24)),
                    borderRadius: BorderRadius.circular(6),
                  ),
                  child: _logs.isEmpty
                      ? const Center(
                          child: Text(
                            '点击“诊断 Hum.wil 前100帧”查看人物素材排列',
                            style: TextStyle(color: Colors.white38),
                          ),
                        )
                      : ListView.builder(
                          controller: _scroll,
                          padding: const EdgeInsets.all(10),
                          itemCount: _logs.length,
                          itemBuilder: (_, index) => Padding(
                            padding: const EdgeInsets.only(bottom: 5),
                            child: SelectableText(
                              _logs[index],
                              style: const TextStyle(
                                color: _gold,
                                fontSize: 11,
                                height: 1.35,
                                fontFamily: 'monospace',
                              ),
                            ),
                          ),
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
