import 'package:vector_math/vector_math_64.dart';
import 'map_data_loader.dart';

/// Client-only preview; never changes Actor snapshots received from the server.
class MapCollisionChecker {
  MapCollisionChecker({required this.mapData, this.cellSize = 64, this.worldOriginX = 0, this.worldOriginY = 0}) {
    if (cellSize <= 0) throw ArgumentError.value(cellSize, 'cellSize');
  }
  final MapData mapData;
  final int cellSize;
  final double worldOriginX, worldOriginY;

  bool canWalkAt(Vector2 worldPos) {
    if (!worldPos.x.isFinite || !worldPos.y.isFinite) return false;
    final x = ((worldPos.x - worldOriginX) / cellSize).floor();
    final y = ((worldPos.y - worldOriginY) / cellSize).floor();
    return mapData.canWalkCell(x, y);
  }
  bool canWalkCell(int x, int y) => mapData.canWalkCell(x, y);
}
