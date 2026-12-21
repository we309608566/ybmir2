import 'dart:math' as math;

import 'package:vector_math/vector_math_64.dart';

import 'actor.dart';

/// Uniform spatial hash. Cell size is fixed at the requested 64 world pixels.
class SpaceHashGrid {
  SpaceHashGrid();

  static const int cellSize = 64;
  static const double lowFrequencyDistance = 800;

  final Map<(int, int), Set<Actor>> _cells = {};
  final Map<Actor, (int, int)> _actorCells = {};
  final Set<Actor> _lastActiveActors = {};

  int get actorCount => _actorCells.length;
  int get lowFrequencyActorCount => _actorCells.keys.where((actor) => actor.lowFreqUpdate).length;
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

  /// Verifies the bidirectional Actor <-> cell index without mutating it.
  /// Intended for periodic diagnostics, not the gameplay tick.
  List<String> debugIntegrityErrors() {
    final errors = <String>[];
    var indexedActors = 0;
    for (final entry in _cells.entries) {
      for (final actor in entry.value) {
        indexedActors++;
        final indexedCell = _actorCells[actor];
        if (indexedCell != entry.key) {
          errors.add('Actor ${actor.actorId} cell index mismatch');
        }
      }
      if (entry.value.isEmpty) {
        errors.add('Spatial hash contains empty cell ${entry.key}');
      }
    }
    if (indexedActors != _actorCells.length) {
      errors.add('Actor add/remove count mismatch: cells=$indexedActors index=${_actorCells.length}');
    }
    for (final entry in _actorCells.entries) {
      if (!(_cells[entry.value]?.contains(entry.key) ?? false)) {
        errors.add('Actor ${entry.key.actorId} missing from indexed cell ${entry.value}');
      }
    }
    for (final actor in _lastActiveActors) {
      if (!_actorCells.containsKey(actor)) {
        errors.add('Unindexed Actor ${actor.actorId} remains in active set');
      }
    }
    return errors;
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
