import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/material.dart';

import '../core/path_manager.dart';
import '../game/ybmir2_game.dart';

/// 使用用户已配置的真实 Map/0.map 与 WIL/WIX 素材进入 Flame 场景。
class MapRenderPage extends StatefulWidget {
  const MapRenderPage({super.key});

  @override
  State<MapRenderPage> createState() => _MapRenderPageState();
}

class _MapRenderPageState extends State<MapRenderPage> {
  YbMir2Game? _game;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadGame();
  }

  Future<void> _loadGame() async {
    try {
      final paths = await PathManager.loadPaths();
      final game = YbMir2Game(clientAssets: paths.clientAssets);
      if (!mounted) return;
      setState(() => _game = game);
    } catch (error) {
      if (mounted) setState(() => _error = error.toString());
    }
  }

  void _move(TapDownDetails details) {
    _game?.movePlayerTo(
      Vector2(details.localPosition.dx, details.localPosition.dy),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF120909),
      appBar: AppBar(
        title: const Text('Phase 2.2 · 实物地图渲染'),
        backgroundColor: const Color(0xFF241210),
      ),
      body: _error != null
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(20),
                child: Text(_error!,
                    style: const TextStyle(color: Colors.redAccent)),
              ),
            )
          : _game == null
              ? const Center(
                  child: CircularProgressIndicator(color: Color(0xFFD4AF37)))
              : GestureDetector(
                  behavior: HitTestBehavior.opaque,
                  onTapDown: _move,
                  child: GameWidget<YbMir2Game>(game: _game!),
                ),
    );
  }
}
