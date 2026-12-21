import 'dart:typed_data';

/// Conservative probe for the Delphi TWMImageHeader layout.
///
/// Delphi's String[40] occupies 41 bytes (length byte + 40 data bytes).
/// This deliberately does not interpret the separate 10th-anniversary WILI
/// signature: that variant needs a real sample and independent verification.
class WilWixHeaderProbe {
  static const int delphiTitleBytes = 41;
  static const int wilHeaderBytes = 57;
  static const int wixHeaderBytes = 49;

  static WilHeaderProbeResult inspectWil(Uint8List bytes) {
    if (bytes.length < 4) {
      return const WilHeaderProbeResult.unsupported('文件不足 4 字节');
    }
    if (_ascii(bytes, 0, 4) == 'WILI') {
      return const WilHeaderProbeResult.unsupported(
        '检测到 WILI 标记；该变体尚未核实，拒绝按 Delphi WIL 结构解析',
      );
    }
    if (bytes.length < wilHeaderBytes) {
      return const WilHeaderProbeResult.unsupported('不足 Delphi WIL 头部长度');
    }

    final titleLength = bytes[0];
    if (titleLength > 40) {
      return const WilHeaderProbeResult.unsupported('Delphi ShortString 标题长度非法');
    }
    final data = ByteData.sublistView(bytes);
    final imageCount = data.getInt32(delphiTitleBytes, Endian.little);
    final colorCount = data.getInt32(delphiTitleBytes + 4, Endian.little);
    final paletteSize = data.getInt32(delphiTitleBytes + 8, Endian.little);
    final verFlag = data.getInt32(delphiTitleBytes + 12, Endian.little);
    if (imageCount <= 0 || imageCount > 100000) {
      return const WilHeaderProbeResult.unsupported('图像数量超出安全范围');
    }
    if (colorCount < 0 || colorCount > 65536 || paletteSize < 0) {
      return const WilHeaderProbeResult.unsupported('颜色数量或调色板长度非法');
    }
    return WilHeaderProbeResult(
      supportedLayout: true,
      title: String.fromCharCodes(bytes.sublist(1, 1 + titleLength)),
      imageCount: imageCount,
      colorCount: colorCount,
      paletteSize: paletteSize,
      versionFlag: verFlag,
      headerBytes: wilHeaderBytes,
      diagnostic: '匹配 Delphi TWMImageHeader 字段布局；尚未解析图像记录',
    );
  }

  static WixHeaderProbeResult inspectWix(Uint8List bytes) {
    if (bytes.length < 4) {
      return const WixHeaderProbeResult.unsupported('索引文件不足 4 字节');
    }
    if (_ascii(bytes, 0, 4) == 'WILI' || _ascii(bytes, 0, 4) == '#IND') {
      return const WixHeaderProbeResult.unsupported(
        '检测到非 Delphi 标准 WIX 标记；当前探针不解释该变体',
      );
    }
    if (bytes.length < wixHeaderBytes) {
      return const WixHeaderProbeResult.unsupported('不足 Delphi WIX 头部长度');
    }
    final titleLength = bytes[0];
    if (titleLength > 40) {
      return const WixHeaderProbeResult.unsupported('Delphi ShortString 标题长度非法');
    }
    final data = ByteData.sublistView(bytes);
    final indexCount = data.getInt32(delphiTitleBytes, Endian.little);
    final verFlag = data.getInt32(delphiTitleBytes + 4, Endian.little);
    if (indexCount <= 0 || indexCount > 100000) {
      return const WixHeaderProbeResult.unsupported('索引数量超出安全范围');
    }
    return WixHeaderProbeResult(
      supportedLayout: true,
      title: String.fromCharCodes(bytes.sublist(1, 1 + titleLength)),
      indexCount: indexCount,
      versionFlag: verFlag,
      headerBytes: wixHeaderBytes,
      diagnostic: '匹配 Delphi TWMIndexHeader 字段布局；尚未读取偏移表',
    );
  }

  static String _ascii(Uint8List bytes, int start, int length) =>
      String.fromCharCodes(bytes.sublist(start, start + length));
}

class WilHeaderProbeResult {
  const WilHeaderProbeResult({
    required this.supportedLayout,
    required this.title,
    required this.imageCount,
    required this.colorCount,
    required this.paletteSize,
    required this.versionFlag,
    required this.headerBytes,
    required this.diagnostic,
  });

  const WilHeaderProbeResult.unsupported(this.diagnostic)
      : supportedLayout = false,
        title = '',
        imageCount = 0,
        colorCount = 0,
        paletteSize = 0,
        versionFlag = 0,
        headerBytes = 0;

  final bool supportedLayout;
  final String title;
  final int imageCount;
  final int colorCount;
  final int paletteSize;
  final int versionFlag;
  final int headerBytes;
  final String diagnostic;
}

class WixHeaderProbeResult {
  const WixHeaderProbeResult({
    required this.supportedLayout,
    required this.title,
    required this.indexCount,
    required this.versionFlag,
    required this.headerBytes,
    required this.diagnostic,
  });

  const WixHeaderProbeResult.unsupported(this.diagnostic)
      : supportedLayout = false,
        title = '',
        indexCount = 0,
        versionFlag = 0,
        headerBytes = 0;

  final bool supportedLayout;
  final String title;
  final int indexCount;
  final int versionFlag;
  final int headerBytes;
  final String diagnostic;
}
