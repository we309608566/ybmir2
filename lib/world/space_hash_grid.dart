import 'dart:math' as math;

import 'package:vector_math/vector_math_64.dart';

import 'actor.dart';

/// Uniform spatial hash. Cell size is fixed at the requested 64 world pixels.
class SpaceHashGrid {
  SpaceHashGrid({this.cellSize = 64, this.lowFrequencyDistance = 800})
      : assert(cellSize == 64, 'Legend world grid cell size is fixed at 64px'),
        assert(lowFrequencyDistance > 0);

  final int cellSize;
  final double lowFrequencyDistance;

  final Map<(int, int), Set<Actor>> _cells = {};
  final Map<Actor, (int, int)> _actorCells = {};
  final Set<Actor> _lastActiveActors = {};

  int get actorCount => _actorCells.length;
  int get occupiedCellCount => _cells.length;

  (int, int) _cellFor(Vector2 position) =>
      ((position.x / cellSize).floor(), (position.y / cellSize).floor());

  void insertActor(Actor actor) {
    final oldCell = _actorCells[actor];
    final nextCell = _cellFor(actor.worldPos);
    if (oldCell == nextCell) return;
    if (oldCell != null) _removeFromCell(actor, oldCell);
    (_cells[nextCell] ??= <Actor>{}).add(actor);
    _actorCells[actor] = nextCell;
  }

  void removeActor(Actor actor) {
    final cell = _actorCells.remove(actor);
    if (cell != null) _removeFromCell(actor, cell);
    _lastActiveActors.remove(actor);
    actor.lowFreqUpdate = false;
  }

  /// Call after changing actor.worldPos. No work is done if the cell is unchanged.
  void updateActorPosition(Actor actor) {
    final nextCell = _cellFor(actor.worldPos);
    final oldCell = _actorCells[actor];
    if (oldCell == nextCell) return;
    if (oldCell != null) _removeFromCell(actor, oldCell);
    (_cells[nextCell] ??= <Actor>{}).add(actor);
    _actorCells[actor] = nextCell;
  }

  /// Returns only actors within [radius] (exact circular distance).
  /// Also refreshes low-frequency status for candidates within 800px of center.
  List<Actor> getNearby(Vector2 center, double radius) {
    if (!radius.isFinite || radius < 0) {
      throw ArgumentError.value(radius, 'radius', 'must be finite and >= 0');
    }

    final scanRadius = math.max(radius, lowFrequencyDistance);
    final minX = ((center.x - scanRadius) / cellSize).floor();
    final maxX = ((center.x + scanRadius) / cellSize).floor();
    final minY = ((center.y - scanRadius) / cellSize).floor();
    final maxY = ((center.y + scanRadius) / cellSize).floor();
    final scanSquared = scanRadius * scanRadius;
    final result = <Actor>[];
    final nextActive = <Actor>{};

    for (var y = minY; y <= maxY; y++) {
      for (var x = minX; x <= maxX; x++) {
        final actors = _cells[(x, y)];
        if (actors == null) continue;
        for (final actor in actors) {
          final dx = actor.worldPos.x - center.x;
          final dy = actor.worldPos.y - center.y;
          final distanceSquared = dx * dx + dy * dy;
          if (distanceSquared > scanSquared) continue;
          final isLowFrequency = distanceSquared > lowFrequencyDistance * lowFrequencyDistance;
          actor.lowFreqUpdate = isLowFrequency;
          if (!isLowFrequency) nextActive.add(actor);
          if (distanceSquared <= radius * radius) result.add(actor);
        }
      }
    }

    // Actors that were previously near but have left the scanned region become
    // low-frequency without traversing every actor in the world.
    for (final actor in _lastActiveActors) {
      if (!nextActive.contains(actor) && _actorCells.containsKey(actor)) {
        actor.lowFreqUpdate = true;
      }
    }
    _lastActiveActors
      ..clear()
      ..addAll(nextActive);
    return result;
  }

  void clear() {
    for (final actor in _actorCells.keys) {
      actor.lowFreqUpdate = false;
    }
    _cells.clear();
    _actorCells.clear();
    _lastActiveActors.clear();
  }

  void _removeFromCell(Actor actor, (int, int) cell) {
    final actors = _cells[cell];
    actors?.remove(actor);
    if (actors != null && actors.isEmpty) _cells.remove(cell);
  }
}
