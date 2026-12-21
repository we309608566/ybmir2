import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';
import 'dart:ui' as ui;

import '../render/tile_batch_layer.dart';

import '../manager/game_logger.dart';
import '../manager/permission_manager.dart';

class MapTile {
  const MapTile({
    required this.backImage, required this.middleImage, required this.frontImage,
    required this.blocked, required this.doorIndex, required this.doorOffset,
    required this.animationFrame, required this.animationTick, required this.area, required this.light,
  });
  final int backImage, middleImage, frontImage;
  final bool blocked;
  final int doorIndex, doorOffset, animationFrame, animationTick, area, light;
  bool get hasDoor => (doorIndex & 0x80) != 0;
  bool get isDoorOpen => (doorOffset & 0x80) != 0;
}

class MapData {
  MapData({required this.path, required this.title, required this.width, required this.height,
    required this.tiles, required this.blocked, required this.doorIndices, required this.doorOffsets, required this.cellStride});
  final String path, title;
  final int width, height;
  /// Verified MirGo/Delphi record stride: 12, 14 or 20 bytes.
  final int cellStride;
  final List<MapTile> tiles;
  final Uint8List blocked, doorIndices, doorOffsets;
  int get cellCount => width * height;
  bool contains(int x, int y) => x >= 0 && y >= 0 && x < width && y < height;
  int indexOf(int x, int y) => y * width + x;
  bool canWalkCell(int x, int y) {
    if (!contains(x, y)) return false;
    final i = indexOf(x, y);
    if (blocked[i] != 0) return false;
    final door = doorIndices[i];
    return (door & 0x80) == 0 || (doorOffsets[i] & 0x80) != 0;
  }

  /// Rebuilds only visible background tiles into Stage 4's shared static batch.
  /// Resolver must be a cache-only lookup; it must not perform file IO or decode.
  void updateVisibleGroundBatch({
    required TileBatchLayer layer,
    required ui.Rect visibleWorldRect,
    required TileBatchItem? Function(int imageIndex, int mapX, int mapY, ui.Offset destination) resolve,
    required double tileWidth,
    required double tileHeight,
    ui.Offset worldOrigin = ui.Offset.zero,
  }) {
    if (tileWidth <= 0 || tileHeight <= 0) { layer.clear(); return; }
    final left = ((((visibleWorldRect.left - worldOrigin.dx) / tileWidth).floor()).clamp(0, width)).toInt();
    final top = ((((visibleWorldRect.top - worldOrigin.dy) / tileHeight).floor()).clamp(0, height)).toInt();
    final right = ((((visibleWorldRect.right - worldOrigin.dx) / tileWidth).ceil()).clamp(0, width)).toInt();
    final bottom = ((((visibleWorldRect.bottom - worldOrigin.dy) / tileHeight).ceil()).clamp(0, height)).toInt();
    final items = <TileBatchItem>[];
    for (var y = top; y < bottom; y++) {
      for (var x = left; x < right; x++) {
        final imageIndex = tiles[indexOf(x, y)].backImage;
        if (imageIndex < 0) continue;
        final destination = ui.Offset(worldOrigin.dx + x * tileWidth, worldOrigin.dy + y * tileHeight);
        final item = resolve(imageIndex, x, y, destination);
        if (item != null) items.add(item);
      }
    }
    layer.replaceVisibleTiles(items);
  }
}

typedef MapReleaseCallback = void Function(MapData map);

/// Delphi MAP loader: 52-byte header + exact 12-byte TMapInfo cells.
/// Unknown variants are rejected. File IO and parsing run in a worker isolate.
class MapDataLoader {
  MapDataLoader({this.onReleaseMapResources});
  final MapReleaseCallback? onReleaseMapResources;
  final Map<String, MapData> _cache = <String, MapData>{};
  final Map<String, Future<MapData?>> _pending = <String, Future<MapData?>>{};
  MapData? _current;
  MapData? get currentMap => _current;
  int get cachedMapCount => _cache.length;

  Future<MapData?> loadMap(String relativeOrAbsolutePath) async {
    late final String path;
    try {
      final found = await PermissionManager.instance.findResourceFile(
        relativeOrAbsolutePath,
        searchDirectories: const <String>['map'],
      );
      if (found == null) return null;
      path = found;
    } catch (error, stack) {
      GameLogger.instance.error('Map file not found in map/: $relativeOrAbsolutePath', error, stack);
      return null;
    }
    final cached = _cache[path];
    if (cached != null) { _activate(cached); return cached; }
    var pending = _pending[path];
    if (pending == null) {
      pending = Isolate.run<MapData?>(() => _parseMapFile(path));
      _pending[path] = pending;
    }
    try {
      final parsed = await pending;
      if (parsed == null) {
        GameLogger.instance.warn('Map format rejected or file unreadable: $path');
        return null;
      }
      _cache[path] = parsed;
      _activate(parsed);
      GameLogger.instance.info('Map loaded: $path ${parsed.width}x${parsed.height}');
      return parsed;
    } catch (error, stack) {
      GameLogger.instance.error('Map load failed: $path', error, stack);
      return null;
    } finally {
      if (identical(_pending[path], pending)) _pending.remove(path);
    }
  }

  void _activate(MapData map) {
    final previous = _current;
    if (identical(previous, map)) return;
    if (previous != null) {
      try { onReleaseMapResources?.call(previous); }
      catch (error, stack) { GameLogger.instance.error('Previous map resource release failed', error, stack); }
    }
    _current = map;
  }

  void unloadCurrentMap() {
    final previous = _current;
    _current = null;
    if (previous == null) return;
    try { onReleaseMapResources?.call(previous); }
    catch (error, stack) { GameLogger.instance.error('Map resource release failed', error, stack); }
  }

  void clearCache() { unloadCurrentMap(); _cache.clear(); }

  /// Shared parser entry for deterministic unit tests; production calls it in an isolate.
  static MapData? parseBytesForTesting(Uint8List bytes, {String path = 'memory.map'}) =>
      _parseMapBytes(bytes, path);
}

MapData? _parseMapFile(String path) {
  try { return _parseMapBytes(File(path).readAsBytesSync(), path); }
  catch (_) { return null; }
}

MapData? _parseMapBytes(Uint8List bytes, String path) {
  const headerSize = 52;
  const supportedCellStrides = <int>{12, 14, 20};
  if (bytes.length < headerSize) return null;
  final header = bytes.sublist(0, headerSize);
  final data = ByteData.sublistView(header);
  final width = data.getUint16(0, Endian.little);
  final height = data.getUint16(2, Endian.little);
  final titleLength = header[4];
  if (width == 0 || height == 0 || titleLength > 16) return null;
  final count = width * height;
  if (count > 16000000) return null;
  final remaining = bytes.length - headerSize;
  if (remaining < 0 || remaining % count != 0) return null;
  final cellStride = remaining ~/ count;
  if (!supportedCellStrides.contains(cellStride)) return null;
  final title = String.fromCharCodes(header.sublist(5, 5 + titleLength));
  final raw = bytes.sublist(headerSize);
  final rawData = ByteData.sublistView(raw);
  final tiles = List<MapTile>.filled(count, const MapTile(
    backImage: -1, middleImage: -1, frontImage: -1, blocked: true,
    doorIndex: 0, doorOffset: 0, animationFrame: 0, animationTick: 0, area: 0, light: 0,
  ), growable: false);
  final blocked = Uint8List(count), doors = Uint8List(count), offsets = Uint8List(count);
  // Delphi MapUnit.pas reads full columns: source index = x*height+y.
  // Runtime arrays are normalized to row-major for direct O(1) access.
  for (var x = 0; x < width; x++) {
    for (var y = 0; y < height; y++) {
      final src = (x * height + y) * cellStride, dst = y * width + x;
      final bk = rawData.getUint16(src, Endian.little);
      final mid = rawData.getUint16(src + 2, Endian.little);
      final fr = rawData.getUint16(src + 4, Endian.little);
      final door = raw[src + 6], doorOffset = raw[src + 7];
      final isBlocked = (bk & 0x8000) != 0 || (fr & 0x8000) != 0;
      blocked[dst] = isBlocked ? 1 : 0;
      doors[dst] = door; offsets[dst] = doorOffset;
      tiles[dst] = MapTile(
        backImage: (bk & 0x7fff) - 1,
        middleImage: (mid & 0x7fff) - 1,
        frontImage: (fr & 0x7fff) - 1,
        blocked: isBlocked, doorIndex: door, doorOffset: doorOffset,
        animationFrame: raw[src + 8], animationTick: raw[src + 9],
        area: raw[src + 10], light: raw[src + 11],
      );
    }
  }
  return MapData(path: path, title: title, width: width, height: height, cellStride: cellStride,
    tiles: tiles, blocked: blocked, doorIndices: doors, doorOffsets: offsets);
}
