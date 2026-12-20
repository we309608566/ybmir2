import 'dart:ui' as ui;

import 'package:flame/components.dart';

import 'renderable_entity.dart';
import 'tile_batch_layer.dart';

typedef VisibleRenderableProvider = Iterable<RenderableEntity> Function();

/// Collects, sorts and submits visible world entities in fixed layer order.
///
/// The Flame camera remains responsible for world-to-screen transforms and
/// viewport clipping. The provider should query SpaceHashGrid for dynamic
/// actors and append visible static objects/effects; ground tiles are supplied
/// separately through [TileBatchLayer].
class SceneRenderer extends Component {
  SceneRenderer({
    required this.visibleEntities,
    required this.tileLayer,
  });

  final VisibleRenderableProvider visibleEntities;
  final TileBatchLayer tileLayer;

  final List<RenderableEntity> _collected = <RenderableEntity>[];
  int lastVisibleEntityCount = 0;
  int lastBatchCount = 0;

  @override
  void render(ui.Canvas canvas) {
    super.render(canvas);
    _collected
      ..clear()
      ..addAll(visibleEntities());

    lastVisibleEntityCount = _collected.length;
    lastBatchCount = 0;

    // Layer 0: static ground, viewport-cropped by Flame camera and provider.
    tileLayer.render(canvas);
    lastBatchCount += tileLayer.tileCount == 0 ? 0 : 1;

    // Layers 1-3 share a stable sort; layer remains the primary key.
    _collected.removeWhere((entity) =>
        !entity.isVisible || entity.renderLayer == RenderLayer.ground ||
        entity.renderLayer == RenderLayer.ui);
    _collected.sort((a, b) {
      final layerCompare = a.renderLayer.index.compareTo(b.renderLayer.index);
      if (layerCompare != 0) return layerCompare;
      final yCompare = a.ySortBase.compareTo(b.ySortBase);
      if (yCompare != 0) return yCompare;
      return a.renderOrderBias.compareTo(b.renderOrderBias);
    });

    _drawGroups(canvas, _collected);

    // Layer 4: UI hot zones are never world-sorted and always submitted last.
    _collected
      ..clear()
      ..addAll(visibleEntities().where((e) =>
          e.isVisible && e.renderLayer == RenderLayer.ui));
    _drawGroups(canvas, _collected);
  }

  void _drawGroups(ui.Canvas canvas, List<RenderableEntity> entities) {
    final groups = <_BatchKey, List<RenderableEntity>>{};
    for (final entity in entities) {
      final key = _BatchKey(entity.renderLayer, entity.texture, entity.blendMode);
      (groups[key] ??= <RenderableEntity>[]).add(entity);
    }

    // Preserve layer and Y-sort order while batching only adjacent compatible
    // draws. Reordering all same-texture sprites would break painter ordering.
    final orderedGroups = <List<RenderableEntity>>[];
    List<RenderableEntity>? current;
    _BatchKey? currentKey;
    for (final entity in entities) {
      final key = _BatchKey(entity.renderLayer, entity.texture, entity.blendMode);
      if (currentKey == null || currentKey != key) {
        current = <RenderableEntity>[];
        orderedGroups.add(current);
        currentKey = key;
      }
      current!.add(entity);
    }

    for (final batch in orderedGroups) {
      if (batch.isEmpty) continue;
      final texture = batch.first.texture;
      final blendMode = batch.first.blendMode;
      final transforms = <ui.RSTransform>[];
      final rects = <ui.Rect>[];
      for (final entity in batch) {
        transforms.add(ui.RSTransform.fromComponents(
          rotation: entity.rotation,
          scale: 1,
          anchorX: entity.anchor.dx,
          anchorY: entity.anchor.dy,
          translateX: entity.worldPosition.dx,
          translateY: entity.worldPosition.dy,
        ));
        rects.add(entity.sourceRect);
      }
      canvas.drawAtlas(texture, transforms, rects, null, blendMode, null, ui.Paint());
      lastBatchCount++;
    }
  }
}

class _BatchKey {
  const _BatchKey(this.layer, this.texture, this.blendMode);
  final RenderLayer layer;
  final ui.Image texture;
  final ui.BlendMode blendMode;

  @override
  bool operator ==(Object other) =>
      other is _BatchKey &&
      layer == other.layer &&
      identical(texture, other.texture) &&
      blendMode == other.blendMode;

  @override
  int get hashCode => Object.hash(layer, identityHashCode(texture), blendMode);
}
