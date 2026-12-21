import 'dart:typed_data';

/// Conservative, isolated format recognition for Mir2 resource pairs.
///
/// Branches are intentionally independent:
/// - Delphi classic: ShortString[40] header.
/// - 10th anniversary: #ILIB WIL and #INDX WIX.
/// - WILI: observed signature, retained as unverified and never decoded here.
///
/// Recognition does not imply that frame records have been decoded.
class WilWixHeaderProbe {
  static const int delphiTitleBytes = 41;
  static const int wilHeaderBytes = 57;
  static const int wixHeaderBytes = 49;

  static const int anniversaryWilFixedHeaderBytes = 56;
  static const int anniversaryPaletteOffset = 56;
  static const int anniversaryPaletteBytes = 1024;
  static const int anniversaryWilHeaderBytes =
      anniversaryPaletteOffset + anniversaryPaletteBytes;
  static const int anniversaryWixTableOffset = 48;
  static const int anniversaryWixCountOffset = 44;

  static WilHeaderProbeResult inspectWil(Uint8List bytes) {
    if (bytes.length < 4) {
      return const WilHeaderProbeResult.unsupported('文件不足 4 字节');
    }

    final signature = _ascii(bytes, 0, 4);
    if (signature == 'WILI') {
      return const WilHeaderProbeResult.unsupported(
        '检测到 WILI；仅登记为未核实变体，不归类为十周年标准格式，拒绝解析',
        formatBranch: WilFormatBranch.unverifiedWili,
      );
    }

    if (bytes.length >= 5 && _ascii(bytes, 0, 5) == '#ILIB') {
      if (bytes.length < anniversaryWilHeaderBytes) {
        return const WilHeaderProbeResult.unsupported(
          '检测到十周年 #ILIB，但文件不足以容纳固定头和 256 项调色板',
          formatBranch: WilFormatBranch.anniversaryIlIb,
        );
      }
      final data = ByteData.sublistView(bytes);
      final versionFlag = data.getInt32(40, Endian.little);
      final imageCount = data.getInt32(44, Endian.little);
      final colorCount = data.getInt32(48, Endian.little);
      final paletteSize = data.getInt32(52, Endian.little);
      if (imageCount <= 0 || imageCount > 100000) {
        return const WilHeaderProbeResult.unsupported(
          '十周年 #ILIB 图像数量超出安全范围',
          formatBranch: WilFormatBranch.anniversaryIlIb,
        );
      }
      if (colorCount <= 0 || colorCount > 65536 || paletteSize < 0) {
        return const WilHeaderProbeResult.unsupported(
          '十周年 #ILIB 颜色数量或调色板长度非法',
          formatBranch: WilFormatBranch.anniversaryIlIb,
        );
      }
      return WilHeaderProbeResult(
        supportedLayout: true,
        formatBranch: WilFormatBranch.anniversaryIlIb,
        title: _ascii(bytes, 5, 35).replaceAll('\u0000', '').trim(),
        imageCount: imageCount,
        colorCount: colorCount,
        paletteSize: paletteSize,
        versionFlag: versionFlag,
        headerBytes: anniversaryWilHeaderBytes,
        paletteOffset: anniversaryPaletteOffset,
        diagnostic:
            '匹配十周年 #ILIB WIL 头；字段位于 40/44/48/52，调色板从 56 开始；尚未解析帧记录',
      );
    }

    if (bytes.length < wilHeaderBytes) {
      return const WilHeaderProbeResult.unsupported('不足 Delphi WIL 头部长度');
    }

    final titleLength = bytes[0];
    if (titleLength > 40) {
      return const WilHeaderProbeResult.unsupported(
        '文件头不匹配已登记格式分支：Delphi ShortString 标题长度非法',
      );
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
      formatBranch: WilFormatBranch.delphiClassic,
      title: String.fromCharCodes(bytes.sublist(1, 1 + titleLength)),
      imageCount: imageCount,
      colorCount: colorCount,
      paletteSize: paletteSize,
      versionFlag: verFlag,
      headerBytes: wilHeaderBytes,
      paletteOffset: wilHeaderBytes,
      diagnostic: '匹配 Delphi TWMImageHeader 字段布局；尚未解析图像记录',
    );
  }

  static WixHeaderProbeResult inspectWix(Uint8List bytes) {
    if (bytes.length < 4) {
      return const WixHeaderProbeResult.unsupported('索引文件不足 4 字节');
    }

    final signature = _ascii(bytes, 0, 4);
    if (signature == 'WILI') {
      return const WixHeaderProbeResult.unsupported(
        '检测到 WILI；仅登记为未核实变体，不归类为十周年标准格式，拒绝解析',
        formatBranch: WixFormatBranch.unverifiedWili,
      );
    }

    if (bytes.length >= 5 && _ascii(bytes, 0, 5) == '#INDX') {
      if (bytes.length < anniversaryWixTableOffset) {
        return const WixHeaderProbeResult.unsupported(
          '检测到十周年 #INDX，但头部不足 48 字节',
          formatBranch: WixFormatBranch.anniversaryIndx,
        );
      }
      final indexCount = ByteData.sublistView(bytes)
          .getInt32(anniversaryWixCountOffset, Endian.little);
      if (indexCount <= 0 || indexCount > 100000) {
        return const WixHeaderProbeResult.unsupported(
          '十周年 #INDX 索引数量超出安全范围',
          formatBranch: WixFormatBranch.anniversaryIndx,
        );
      }
      final tableEnd = anniversaryWixTableOffset + indexCount * 4;
      if (tableEnd > bytes.length) {
        return const WixHeaderProbeResult.unsupported(
          '十周年 #INDX 偏移表被截断',
          formatBranch: WixFormatBranch.anniversaryIndx,
        );
      }
      return WixHeaderProbeResult(
        supportedLayout: true,
        formatBranch: WixFormatBranch.anniversaryIndx,
        title: _ascii(bytes, 0, 36).trim(),
        indexCount: indexCount,
        versionFlag: 0,
        headerBytes: anniversaryWixTableOffset,
        indexTableOffset: anniversaryWixTableOffset,
        diagnostic:
            '匹配十周年 #INDX WIX；索引数量位于偏移 44，4 字节偏移表从 48 开始',
      );
    }

    if (bytes.length < wixHeaderBytes) {
      return const WixHeaderProbeResult.unsupported('不足 Delphi WIX 头部长度');
    }
    final titleLength = bytes[0];
    if (titleLength > 40) {
      return const WixHeaderProbeResult.unsupported(
        '文件头不匹配已登记格式分支：Delphi ShortString 标题长度非法',
      );
    }
    final data = ByteData.sublistView(bytes);
    final indexCount = data.getInt32(delphiTitleBytes, Endian.little);
    final verFlag = data.getInt32(delphiTitleBytes + 4, Endian.little);
    if (indexCount <= 0 || indexCount > 100000) {
      return const WixHeaderProbeResult.unsupported('索引数量超出安全范围');
    }
    return WixHeaderProbeResult(
      supportedLayout: true,
      formatBranch: WixFormatBranch.delphiClassic,
      title: String.fromCharCodes(bytes.sublist(1, 1 + titleLength)),
      indexCount: indexCount,
      versionFlag: verFlag,
      headerBytes: wixHeaderBytes,
      indexTableOffset: wixHeaderBytes,
      diagnostic: '匹配 Delphi TWMIndexHeader 字段布局；尚未读取偏移表',
    );
  }

  static String _ascii(Uint8List bytes, int start, int length) =>
      String.fromCharCodes(bytes.sublist(start, start + length));
}

enum WilFormatBranch {
  delphiClassic,
  anniversaryIlIb,
  unverifiedWili,
  unsupported,
}

enum WixFormatBranch {
  delphiClassic,
  anniversaryIndx,
  unverifiedWili,
  unsupported,
}

class WilHeaderProbeResult {
  const WilHeaderProbeResult({
    required this.supportedLayout,
    required this.formatBranch,
    required this.title,
    required this.imageCount,
    required this.colorCount,
    required this.paletteSize,
    required this.versionFlag,
    required this.headerBytes,
    required this.paletteOffset,
    required this.diagnostic,
  });

  const WilHeaderProbeResult.unsupported(
    this.diagnostic, {
    this.formatBranch = WilFormatBranch.unsupported,
  })  : supportedLayout = false,
        title = '',
        imageCount = 0,
        colorCount = 0,
        paletteSize = 0,
        versionFlag = 0,
        headerBytes = 0,
        paletteOffset = 0;

  final bool supportedLayout;
  final WilFormatBranch formatBranch;
  final String title;
  final int imageCount;
  final int colorCount;
  final int paletteSize;
  final int versionFlag;
  final int headerBytes;
  final int paletteOffset;
  final String diagnostic;
}

class WixHeaderProbeResult {
  const WixHeaderProbeResult({
    required this.supportedLayout,
    required this.formatBranch,
    required this.title,
    required this.indexCount,
    required this.versionFlag,
    required this.headerBytes,
    required this.indexTableOffset,
    required this.diagnostic,
  });

  const WixHeaderProbeResult.unsupported(
    this.diagnostic, {
    this.formatBranch = WixFormatBranch.unsupported,
  })  : supportedLayout = false,
        title = '',
        indexCount = 0,
        versionFlag = 0,
        headerBytes = 0,
        indexTableOffset = 0;

  final bool supportedLayout;
  final WixFormatBranch formatBranch;
  final String title;
  final int indexCount;
  final int versionFlag;
  final int headerBytes;
  final int indexTableOffset;
  final String diagnostic;
}
