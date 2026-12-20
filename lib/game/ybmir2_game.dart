import 'dart:ui';

import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/foundation.dart';

import '../core/texture_cache.dart';
import 'components/map_component.dart';
import 'components/player_component.dart';
import 'components/tree_component.dart';
import 'npc_component.dart';

/// Phase 3：实物地图、Hum 人物动画、点击移动与 Y-Sort 测试。
class YbMir2Game extends FlameGame {
  YbMir2Game({this.clientAssets = '/storage/emulated/0/mir2'});

  final String clientAssets;
  MapComponent? mapComponent;
  PlayerComponent? playerComponent;
  NpcComponent? npcComponent;
  final List<TreeComponent> _depthTestTrees = <TreeComponent>[];

  @override
  Color backgroundColor() => const Color(0xFF120909);

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    camera.viewfinder.anchor = Anchor.center;

    final map = MapComponent(clientAssets: clientAssets)
      ..priority = -1000000;
    mapComponent = map;
    await world.add(map);

    final mapData = map.map!;
    final startX = mapData.header.wWidth ~/ 2;
    final startY = mapData.header.wHeight ~/ 2;
    final start = Vector2(
      startX * MapComponent.tileWidth + MapComponent.tileWidth / 2,
      (startY + 1) * MapComponent.tileHeight,
    );

    final hum = map.hum!;
    final image = await TextureCache.instance.getOrLoad(
      'Hum.wil#0',
      () => hum.decodeImage(0),
    );
    if (image == null) {
      throw StateError('Hum.wil[0] 无法解码，不能用色块替代玩家形象');
    }

    debugPrint('[PLAYER] source=Hum.wil[0] size=${image.width}x${image.height}');
    playerComponent = PlayerComponent(hum: hum, image: image, position: start);
    await world.add(playerComponent!);

    await _addYSortTestTrees(map, start);
    debugPrint('[YSORT] enabled: player and test props share the same World');
    debugPrint('[YSORT] test props=${_depthTestTrees.length}; '
        'Objects.wil candidate indexes=99,100,101 (zero-based; visual identity still needs device confirmation)');

    camera.follow(playerComponent!);
    camera.viewfinder.position = start;
  }

  Future<void> _addYSortTestTrees(MapComponent map, Vector2 start) async {
    final offsets = <Vector2>[
      Vector2(-112, -48),
      Vector2(112, -80),
      Vector2(0, 80),
    ];

    for (var i = 0; i < offsets.length; i++) {
      final index = 99 + i;
      var image = await map.loadObjectImage(0, index);
      var key = 'Objects.wil#$index';
      if (image == null) {
        image = await map.loadSmTileImage(index);
        key = 'SmTiles.wil#$index';
      }
      if (image == null) {
        debugPrint('[YSORT][WARN] test prop image unavailable: objectIndex=$index');
        continue;
      }

      final root = start + offsets[i];
      final tree = TreeComponent(
        image: image,
        textureKey: key,
        rootPosition: root,
        sourceIndex: index,
      );
      _depthTestTrees.add(tree);
      await world.add(tree);
      debugPrint('[YSORT] prop source=$key size=${image.width}x${image.height} '
          'root=(${root.x.toStringAsFixed(1)},${root.y.toStringAsFixed(1)})');
    }
  }

  void updateNpcPosition(double x, double y) {
    npcComponent?.position.setValues(x, y);
  }

  /// screenPoint 是 GameWidget 内屏幕坐标；换算为相机中心对应的世界坐标。
  /// 点击回调只计算目标点并交给 PlayerComponent，不直接修改玩家 position。
  void movePlayerTo(Vector2 screenPoint) {
    final player = playerComponent;
    final map = mapComponent?.map;
    if (player == null || map == null) return;

    final zoom = camera.viewfinder.zoom;
    final worldPoint = camera.viewfinder.position +
        Vector2(
          (screenPoint.x - size.x / 2) / zoom,
          (screenPoint.y - size.y / 2) / zoom,
        );
    final x = (worldPoint.x / MapComponent.tileWidth).floor();
    final y = (worldPoint.y / MapComponent.tileHeight).floor();
    if (x < 0 || x >= map.header.wWidth || y < 0 || y >= map.header.wHeight) {
      debugPrint('[MOVE] ignored out-of-map tap world=(${worldPoint.x.toStringAsFixed(1)},'
          '${worldPoint.y.toStringAsFixed(1)})');
      return;
    }

    final target = Vector2(
      x * MapComponent.tileWidth + MapComponent.tileWidth / 2,
      (y + 1) * MapComponent.tileHeight,
    );

    // 只设置 targetPosition；实际位移统一在 PlayerComponent.update(dt) 内完成。
    player.setTargetPosition(target);
  }
}
