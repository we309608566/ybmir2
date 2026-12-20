import 'dart:ui' as ui;

import '../core/wil_parser.dart';

/// WIL 图像缓存门面。渲染阶段只允许同步读取已解码图像。
class TextureCache {
  TextureCache(this.parser);

  final WilParser parser;

  ui.Image? imageAt(int index) => parser.imageCache[index];

  WilImageInfo? infoAt(int index) {
    if (index < 0 || index >= parser.imageCount || parser.offsets[index] == 0) {
      return null;
    }
    try {
      return parser.getImageInfo(index);
    } on FormatException {
      return null;
    } on RangeError {
      return null;
    }
  }

  /// 资源加载阶段调用；不要从 paint/update 调用。
  Future<ui.Image> preload(int index) => parser.decodeImage(index);

  bool get isDisposed => parser.isDisposed;

  void dispose() => parser.dispose();
}
