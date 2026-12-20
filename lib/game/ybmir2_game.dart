import 'dart:ui';

import 'package:flame/components.dart';
import 'package:flame/game.dart';
import 'package:flutter/foundation.dart';

import '../core/texture_cache.dart';
import 'components/map_component.dart';
import 'npc_component.dart';
import 'player_component.dart';

/// Phase 2.2 实物地图场景：Delphi .map + MirGo 核实的 WIL/WIX 资源映射。
class YbMir2Game extends FlameGame {
  YbMir2Game({this.clientAssets = '/storage/emulated/0/mir2'});

  final String clientAssets;
  MapComponent? mapComponent;
  PlayerComponent? playerComponent;
  NpcComponent? npcComponent;

  @override
  Color backgroundColor() => const Color(0xFF120909);

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    camera.viewfinder.anchor = Anchor.center;

    final map = MapComponent(clientAssets: clientAssets);
    mapComponent = map;
    await world.add(map);

    final mapData = map.map!;
    final startX = mapData.header.wWidth ~/ 2;
    final startY = mapData.header.wHeight ~/ 2;
    final start = Vector2(
      startX * MapComponent.tileWidth + MapComponent.tileWidth / 2,
      (startY + 1) * MapComponent.tileHeight,
    );

    // MirGo actor resource manager loads Hum.wil. Index 0 is the initial placeholder frame.
    final image = await TextureCache.instance.getOrLoad(
      'Hum.wil#0', () => map.hum!.decodeImage(0));
    if (image == null) {
      throw StateError('Hum.wil[0] 无法解码，不能用色块替代玩家形象');
    }
    TextureCache.instance.pin('Hum.wil#0');
    debugPrint('[PLAYER] source=Hum.wil[0] size=${image.width}x${image.height}');
    playerComponent = PlayerComponent(image: image, position: start);
    await world.add(playerComponent!);
    camera.follow(playerComponent!);
    camera.viewfinder.position = start;
  }

  @override
  void update(double dt) {
    super.update(dt);
    playerComponent?.moveTowardTarget(dt);
  }

  void updateNpcPosition(double x, double y) {
    npcComponent?.position.setValues(x, y);
  }

  void movePlayerTo(Vector2 screenPoint) {
    final player = playerComponent;
    final map = mapComponent?.map;
    if (player == null || map == null) return;
    final zoom = camera.viewfinder.zoom;
    final worldPoint = camera.viewfinder.position +
        Vector2((screenPoint.x - size.x / 2) / zoom,
            (screenPoint.y - size.y / 2) / zoom);
    final x = (worldPoint.x / MapComponent.tileWidth).floor();
    final y = (worldPoint.y / MapComponent.tileHeight).floor();
    if (x < 0 || x >= map.header.wWidth || y < 0 || y >= map.header.wHeight) return;
    player.setMoveTarget(Vector2(
      x * MapComponent.tileWidth + MapComponent.tileWidth / 2,
      (y + 1) * MapComponent.tileHeight,
    ));
  }
}
