import 'dart:io';
import 'dart:typed_data';

enum WilFormatBranch { classic, anniversary10, wiliTagged, unknown }

/// Strict WIL/WIX branch identification. Recognition does not imply that a
/// decoder exists: callers must reject recognized-but-unsupported branches.
class WilFormatDetector {
  WilFormatDetector._();

  static Future<WilFormatBranch> detect({
    required File wilFile,
    required File wixFile,
  }) async {
    if (!await wilFile.exists() || !await wixFile.exists()) {
      throw FileSystemException('WIL/WIX pair is incomplete', wilFile.path);
    }

    final wil = await wilFile.open();
    late final Uint8List header;
    try {
      header = await wil.read(56);
    } finally {
      await wil.close();
    }
    if (header.length < 5) return WilFormatBranch.unknown;

    final magic5 = String.fromCharCodes(header.take(5));
    if (magic5 == '#ILIB') {
      final wix = await wixFile.open();
      late final Uint8List indexHeader;
      try {
        indexHeader = await wix.read(5);
      } finally {
        await wix.close();
      }
      if (String.fromCharCodes(indexHeader) != '#INDX') {
        return WilFormatBranch.unknown;
      }
      return WilFormatBranch.anniversary10;
    }

    if (header.length >= 4 &&
        String.fromCharCodes(header.take(4)) == 'WILI') {
      return WilFormatBranch.wiliTagged;
    }

    // Classic WIL has a 40-byte title followed by four little-endian Int32
    // fields: image count, color count, palette size, version flag.
    // Require a printable, non-empty title and plausible numeric values so
    // arbitrary/unknown headers are not silently treated as classic.
    if (header.length >= 56) {
      final titleBytes = header.sublist(0, 40);
      final title = titleBytes
          .takeWhile((value) => value != 0)
          .toList(growable: false);
      final printableTitle = title.isNotEmpty &&
          title.every((value) => value >= 0x20 && value <= 0x7e);
      if (printableTitle) {
        final data = ByteData.sublistView(header);
        final imageCount = data.getInt32(40, Endian.little);
        final colorCount = data.getInt32(44, Endian.little);
        final paletteSize = data.getInt32(48, Endian.little);
        if (imageCount > 0 &&
            imageCount <= 100000 &&
            colorCount > 0 &&
            colorCount <= 65536 &&
            paletteSize >= 0 &&
            paletteSize <= 16 * 1024 * 1024) {
          return WilFormatBranch.classic;
        }
      }
    }

    return WilFormatBranch.unknown;
  }
}
