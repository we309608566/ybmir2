import 'dart:ui' as ui;

import 'package:flame/components.dart';

/// Immutable ground-tile draw data. Tiles are grouped by atlas texture and
/// blend mode, then submitted with Canvas.drawAtlas (one Skia batch per group).
class TileBatchItem {
  const TileBatchItem({
    required this.texture,
    required this.sourceRect,
    required this.destination,
    required this.size,
    this.blendMode = ui.BlendMode.srcOver,
  });

  final ui.Image texture;
  final ui.Rect sourceRect;
  final ui.Offset destination;
  final ui.Size size;
  final ui.BlendMode blendMode;
}

/// Ground tiles are static and never participate in Y sorting.
/// The caller supplies only tiles intersecting the current camera viewport.
class TileBatchLayer extends Component {
  final List<TileBatchItem> _items = <TileBatchItem>[];

  int get tileCount => _items.length;

  void replaceVisibleTiles(Iterable<TileBatchItem> tiles) {
    _items
      ..clear()
      ..addAll(tiles);
  }

  void clear() => _items.clear();

  @override
  void render(ui.Canvas canvas) {
    super.render(canvas);
    if (_items.isEmpty) return;

    final groups = <_TileBatchKey, List<TileBatchItem>>{};
    for (final item in _items) {
      (groups[_TileBatchKey(item.texture, item.blendMode)] ??= <TileBatchItem>[])
          .add(item);
    }

    for (final entry in groups.entries) {
      final items = entry.value;
      final transforms = <ui.RSTransform>[];
      final rects = <ui.Rect>[];
      for (final item in items) {
        transforms.add(ui.RSTransform.fromComponents(
          rotation: 0,
          scale: item.size.width / item.sourceRect.width,
          anchorX: 0,
          anchorY: 0,
          translateX: item.destination.dx,
          translateY: item.destination.dy,
        ));
        rects.add(item.sourceRect);
      }
      canvas.drawAtlas(
        entry.key.texture,
        transforms,
        rects,
        null,
        entry.key.blendMode,
        null,
        ui.Paint(),
      );
    }
  }
}

class _TileBatchKey {
  const _TileBatchKey(this.texture, this.blendMode);
  final ui.Image texture;
  final ui.BlendMode blendMode;

  @override
  bool operator ==(Object other) =>
      other is _TileBatchKey &&
      identical(texture, other.texture) &&
      blendMode == other.blendMode;

  @override
  int get hashCode => Object.hash(identityHashCode(texture), blendMode);
}
