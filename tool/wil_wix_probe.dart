import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

const defaultGameRootPath = '/storage/emulated/0/mir2';
const delphiWilHeaderWithVersion = 57;
const delphiWilHeaderLegacy = 53;
const delphiWixHeaderWithVersion = 49;
const delphiWixHeaderLegacy = 45;
const maxIndexCount = 1000000;

enum ProbeStatus { ok, fileMissing, wixMissing, headerUnrecognized, indexCorrupt }

class WilWixProbeReport {
  const WilWixProbeReport({
    required this.status, required this.wilPath, required this.wixPath,
    required this.wilLength, required this.wixLength, required this.wilMagicHex,
    required this.wilMagicText, required this.wilTitle, required this.wixTitle,
    required this.version, required this.wilImageCount, required this.wixIndexCount,
    required this.offsets, required this.message,
  });
  final ProbeStatus status;
  final String wilPath, wixPath, wilMagicHex, wilMagicText, wilTitle, wixTitle, message;
  final int? wilLength, wixLength, version, wilImageCount, wixIndexCount;
  final List<int> offsets;

  Map<String, Object?> toJson() => {
    'status': status.name, 'wilPath': wilPath, 'wixPath': wixPath,
    'wilLength': wilLength, 'wixLength': wixLength,
    'wilMagicHex': wilMagicHex, 'wilMagicText': wilMagicText,
    'wilTitle': wilTitle, 'wixTitle': wixTitle, 'version': version,
    'wilImageCount': wilImageCount, 'wixIndexCount': wixIndexCount,
    'indexEntryBytes': 4, 'byteOrder': 'little-endian signed Int32',
    'indexHeaderBytes': version == null ? null : (version == 0 ? 49 : 45),
    'firstFrameOffset': offsets.isEmpty ? null : offsets.first,
    'firstOffsets': offsets.take(5).toList(),
    'message': message,
  };
}

Future<WilWixProbeReport> probeWilWix({required String wilPath, String? wixPath}) async {
  final wxPath = wixPath ?? _replaceExtension(wilPath, '.wix');
  final wil = File(wilPath), wix = File(wxPath);
  if (!await wil.exists()) {
    return _report(ProbeStatus.fileMissing, wilPath, wxPath, 'WIL_FILE_NOT_FOUND: WIL 文件不存在');
  }
  final wilLength = await wil.length();
  final magic = await _readPrefix(wil, 16);
  if (magic.length >= 4 && ascii.decode(magic.take(4).toList(), allowInvalid: true) == 'WILI') {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIL_HEADER_UNRECOGNIZED: 检测到 WILI 标记；该布局尚未由 Delphi 原版源码确认',
      wilLength: wilLength, magic: magic);
  }
  if (wilLength < delphiWilHeaderLegacy + 1024) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIL_HEADER_TRUNCATED: 文件长度不足以容纳 Delphi 头部及 256 项调色板',
      wilLength: wilLength, magic: magic);
  }

  final wilHeaderBytes = await _readRange(wil, 0, delphiWilHeaderWithVersion);
  final wilTitleLength = wilHeaderBytes[0];
  if (wilTitleLength > 40) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIL_HEADER_UNRECOGNIZED: Delphi ShortString 长度非法=$wilTitleLength',
      wilLength: wilLength, magic: magic);
  }
  final wilTitle = _shortString(wilHeaderBytes, 0);
  final wilData = ByteData.sublistView(wilHeaderBytes);
  final imageCount = wilData.getInt32(41, Endian.little);
  final colorCount = wilData.getInt32(45, Endian.little);
  final paletteSize = wilData.getInt32(49, Endian.little);
  // Delphi WIL.pas treats VerFlag == 0 as the legacy 53-byte header.
  final versionFlag = wilData.getInt32(53, Endian.little);
  final version = versionFlag == 0 ? 1 : 0;
  final paletteOffset = version == 0 ? delphiWilHeaderWithVersion : delphiWilHeaderLegacy;
  final frameHeaderBytes = version == 0 ? 12 : 8;
  if (imageCount <= 0 || imageCount > maxIndexCount ||
      colorCount <= 0 || colorCount > 256 ||
      paletteOffset + 1024 > wilLength) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIL_HEADER_INVALID: imageCount=$imageCount colorCount=$colorCount paletteSize=$paletteSize verFlag=$versionFlag paletteOffset=$paletteOffset wilLength=$wilLength',
      wilLength: wilLength, magic: magic, wilTitle: wilTitle, version: version,
      wilImageCount: imageCount);
  }

  if (!await wix.exists()) {
    return _report(ProbeStatus.wixMissing, wilPath, wxPath,
      'WIX_FILE_MISSING: 配对 WIX 文件不存在',
      wilLength: wilLength, magic: magic, wilTitle: wilTitle, version: version,
      wilImageCount: imageCount);
  }
  final wixLength = await wix.length();
  final wixHeaderLength = version == 0 ? delphiWixHeaderWithVersion : delphiWixHeaderLegacy;
  if (wixLength < wixHeaderLength) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIX_HEADER_TRUNCATED: expected=$wixHeaderLength actual=$wixLength',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      wilTitle: wilTitle, version: version, wilImageCount: imageCount);
  }
  final wixHeader = await _readRange(wix, 0, wixHeaderLength);
  final wixTitleLength = wixHeader[0];
  if (wixTitleLength > 40) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'WIX_HEADER_UNRECOGNIZED: Delphi ShortString 长度非法=$wixTitleLength',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      wilTitle: wilTitle, version: version, wilImageCount: imageCount);
  }
  final wixTitle = _shortString(wixHeader, 0);
  final wixData = ByteData.sublistView(wixHeader);
  final indexCount = wixData.getInt32(41, Endian.little);
  final offsetsStart = wixHeaderLength;
  final requiredIndexBytes = indexCount * 4;
  if (indexCount <= 0 || indexCount > maxIndexCount || indexCount != imageCount ||
      offsetsStart + requiredIndexBytes > wixLength) {
    return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
      'WIX_INDEX_INVALID: indexCount=$indexCount wilImageCount=$imageCount offsetsStart=$offsetsStart requiredBytes=$requiredIndexBytes wixLength=$wixLength',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      wilTitle: wilTitle, wixTitle: wixTitle, version: version,
      wilImageCount: imageCount, wixIndexCount: indexCount);
  }

  final raw = await _readRange(wix, offsetsStart, requiredIndexBytes);
  final data = ByteData.sublistView(raw);
  final offsets = <int>[];
  for (var i = 0; i < indexCount; i++) {
    final offset = data.getInt32(i * 4, Endian.little);
    if (offset < 0 || (offset != 0 &&
        (offset < paletteOffset + 1024 || offset + frameHeaderBytes > wilLength))) {
      return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
        'WIX_INDEX_OUT_OF_BOUNDS: index=$i offset=$offset frameHeaderBytes=$frameHeaderBytes paletteEnd=${paletteOffset + 1024} wilLength=$wilLength',
        wilLength: wilLength, wixLength: wixLength, magic: magic,
        wilTitle: wilTitle, wixTitle: wixTitle, version: version,
        wilImageCount: imageCount, wixIndexCount: indexCount, offsets: offsets);
    }
    offsets.add(offset);
  }
  return _report(ProbeStatus.ok, wilPath, wxPath,
    'OK: Delphi WIL/WIX header verified; version=$version wilHeaderBytes=$paletteOffset wixHeaderBytes=$wixHeaderLength indexCount=$indexCount firstFrameOffset=${offsets.first}',
    wilLength: wilLength, wixLength: wixLength, magic: magic,
    wilTitle: wilTitle, wixTitle: wixTitle, version: version,
    wilImageCount: imageCount, wixIndexCount: indexCount, offsets: offsets);
}

WilWixProbeReport _report(ProbeStatus status, String wilPath, String wixPath, String message, {
  int? wilLength, int? wixLength, Uint8List? magic, String wilTitle = '',
  String wixTitle = '', int? version, int? wilImageCount, int? wixIndexCount,
  List<int> offsets = const [],
}) {
  final bytes = magic ?? Uint8List(0);
  return WilWixProbeReport(status: status, wilPath: wilPath, wixPath: wixPath,
    wilLength: wilLength, wixLength: wixLength,
    wilMagicHex: _hex(bytes),
    wilMagicText: ascii.decode(bytes, allowInvalid: true).replaceAll(RegExp(r'[^\x20-\x7e]'), '.'),
    wilTitle: wilTitle, wixTitle: wixTitle, version: version,
    wilImageCount: wilImageCount, wixIndexCount: wixIndexCount,
    offsets: List.unmodifiable(offsets), message: message);
}

String _shortString(Uint8List bytes, int offset) =>
    ascii.decode(bytes.sublist(offset + 1, offset + 1 + bytes[offset]), allowInvalid: true);

Future<Uint8List> _readPrefix(File file, int max) async {
  final length = await file.length();
  return _readRange(file, 0, length < max ? length : max);
}
Future<Uint8List> _readRange(File file, int offset, int length) async {
  final handle = await file.open(mode: FileMode.read);
  try {
    await handle.setPosition(offset);
    final bytes = await handle.read(length);
    if (bytes.length != length) throw const FormatException('文件短读');
    return Uint8List.fromList(bytes);
  } finally {
    await handle.close();
  }
}
String _replaceExtension(String path, String extension) {
  final slash = path.lastIndexOf(Platform.pathSeparator), dot = path.lastIndexOf('.');
  return dot <= slash ? path + extension : path.substring(0, dot) + extension;
}

Future<int> runProbe(List<String> args) async {
  var root = defaultGameRootPath, name = 'Hum.wil';
  if (args.isNotEmpty) root = args[0];
  if (args.length > 1) name = args[1];
  if (args.length > 2 || name.contains('/') || name.contains(r'\\')) {
    stderr.writeln('Usage: dart run tool/wil_wix_probe.dart [gameRootPath] [WIL-file-name]');
    return 64;
  }
  final data = Directory(root + Platform.pathSeparator + 'data');
  if (!await data.exists()) {
    stderr.writeln('RESOURCE_DIR_NOT_FOUND: ${data.path}');
    return 2;
  }
  final report = await probeWilWix(wilPath: data.path + Platform.pathSeparator + name);
  stdout.writeln(const JsonEncoder.withIndent('  ').convert(report.toJson()));
  return report.status == ProbeStatus.ok ? 0 : 1;
}
Future<void> main(List<String> args) async { exitCode = await runProbe(args); }

String _hex(List<int> bytes) => bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join(' ');
