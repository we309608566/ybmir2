import 'dart:io';
import 'dart:ui' as ui;

import 'wil_parser.dart';

/// 传奇 WIL/WIX 本地素材加载器。
///
/// 文件读取和索引/图头解析由 WilParser 完成；像素字节可在 Isolate 解码，
/// 但 ui.Image 只在主 Isolate 创建和缓存，绝不跨 Isolate 传递。
class WilLoader {
  WilLoader._(this._parser);

  final WilParser _parser;
  bool _disposed = false;

  int get imageCount => _parser.imageCount;
  bool get isDisposed => _disposed;

  static Future<WilLoader> load({
    required String wilPath,
    required String wixPath,
  }) async {
    final wilFile = File(wilPath);
    final wixFile = File(wixPath);
    if (!await wilFile.exists()) {
      throw FileSystemException('找不到 WIL 素材文件', wilPath);
    }
    if (!await wixFile.exists()) {
      throw FileSystemException('找不到 WIX 索引文件', wixPath);
    }
    try {
      final parser = await WilParser.fromFiles(
        wilFile: wilFile,
        wixFile: wixFile,
      );
      return WilLoader._(parser);
    } on FileSystemException {
      rethrow;
    } catch (error) {
      throw FormatException('WIL/WIX 解析失败：$error');
    }
  }

  /// 预加载指定素材。ui.Image 在当前主 Isolate 创建。
  Future<ui.Image> loadImage(int index) {
    if (_disposed) {
      return Future<ui.Image>.error(StateError('WilLoader 已释放'));
    }
    return _parser.decodeImage(index);
  }

  /// 同步取得已加载图像，供 CustomPainter.paint() 使用。
  /// 未预加载时返回 null；禁止在 paint() 中启动异步解码。
  ui.Image? getImage(int index) {
    if (_disposed || index < 0 || index >= _parser.imageCount) return null;
    return _parser.imageCache[index];
  }

  WilImageInfo getImageInfo(int index) => _parser.getImageInfo(index);

  void dispose() {
    if (_disposed) return;
    _disposed = true;
    _parser.dispose();
  }
}
