import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

const defaultGameRootPath = '/storage/emulated/0/mir2';
const wixHeaderLength = 44;
const wixCountOffset = 44;
const wixIndexStart = 48;
const maxIndexCount = 1000000;

enum ProbeStatus { ok, fileMissing, headerUnrecognized, indexCorrupt }
enum WixIndexLayout { offset32, offsetAndSize64, unknown }

class WixEntry {
  const WixEntry(this.offset, [this.size]);
  final int offset;
  final int? size;
  Map<String, Object?> toJson() => {'offset': offset, if (size != null) 'size': size};
}

class WilWixProbeReport {
  const WilWixProbeReport({
    required this.status, required this.wilPath, required this.wixPath,
    required this.wilLength, required this.wixLength, required this.wilMagicHex,
    required this.wilMagicText, required this.wixHeader, required this.wixHeaderHex, required this.indexCount,
    required this.layout, required this.entries, required this.message,
  });
  final ProbeStatus status;
  final String wilPath, wixPath, wilMagicHex, wilMagicText, wixHeader, wixHeaderHex, message;
  final int? wilLength, wixLength, indexCount;
  final WixIndexLayout layout;
  final List<WixEntry> entries;

  Map<String, Object?> toJson() => {
    'status': status.name, 'wilPath': wilPath, 'wixPath': wixPath,
    'wilLength': wilLength, 'wixLength': wixLength,
    'wilMagicHex': wilMagicHex, 'wilMagicText': wilMagicText,
    'wixHeader': wixHeader, 'wixHeaderHex': wixHeaderHex, 'indexCount': indexCount,
    'indexEntryBytes': layout == WixIndexLayout.offset32 ? 4 :
      layout == WixIndexLayout.offsetAndSize64 ? 8 : null,
    'layout': layout == WixIndexLayout.offset32 ? 'classic-offset-only' :
      layout == WixIndexLayout.offsetAndSize64 ? 'offset-plus-size' : 'unknown',
    'firstEntries': entries.take(5).map((e) => e.toJson()).toList(),
    'message': message,
  };
}

Future<WilWixProbeReport> probeWilWix({required String wilPath, String? wixPath}) async {
  final wxPath = wixPath ?? _replaceExtension(wilPath, '.wix');
  final wil = File(wilPath), wix = File(wxPath);
  if (!await wil.exists()) {
    return _report(ProbeStatus.fileMissing, wilPath, wxPath, 'fileMissing: WIL 文件不存在');
  }
  final wilLength = await wil.length();
  final magic = await _readPrefix(wil, 16);
  if (!await wix.exists()) {
    return _report(ProbeStatus.fileMissing, wilPath, wxPath,
      'fileMissing: 配对 WIX 文件不存在；WIL 可单独保留，当前无法按索引读取',
      wilLength: wilLength, magic: magic);
  }
  final wixLength = await wix.length();
  final headerBytes = await _readRange(wix, 0, wixLength < wixHeaderLength ? wixLength : wixHeaderLength);
  final header = ascii.decode(headerBytes, allowInvalid: true).replaceAll('\x00', '').trim();
  if (wilLength < 4 || wixLength < wixIndexStart) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath, 'headerUnrecognized: WIL/WIX 头部长度不足',
      wilLength: wilLength, wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes));
  }
  if (ascii.decode(magic.take(4).toList(), allowInvalid: true) == 'WILI') {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'headerUnrecognized: 检测到 WILI 标记，但该变体索引结构尚无实机样本确认；拒绝猜测解析',
      wilLength: wilLength, wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes));
  }
  final headerUpper = header.toUpperCase();
  if (!headerUpper.contains('#INDX') || !headerUpper.contains('WEMADE ENTERTAINMENT INC.')) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'headerUnrecognized: WIX 头部不是已知 #INDX / WEMADE 标识；原始头部已输出',
      wilLength: wilLength, wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes));
  }

  final countBytes = await _readRange(wix, wixCountOffset, 4);
  final count = ByteData.sublistView(countBytes).getInt32(0, Endian.little);
  if (count <= 0 || count > maxIndexCount) {
    return _report(ProbeStatus.indexCorrupt, wilPath, wxPath, 'indexCorrupt: indexCount 非法 ($count)',
      wilLength: wilLength, wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes), count: count);
  }
  final len4 = wixIndexStart + count * 4, len8 = wixIndexStart + count * 8;
  final WixIndexLayout layout;
  if (wixLength == len4) {
    layout = WixIndexLayout.offset32;
  } else if (wixLength == len8) {
    layout = WixIndexLayout.offsetAndSize64;
  } else {
    return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
      'indexCorrupt: WIX 长度不匹配；4-byte 预期=$len4，8-byte 预期=$len8，实际=$wixLength',
      wilLength: wilLength, wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes), count: count);
  }

  final stride = layout == WixIndexLayout.offset32 ? 4 : 8;
  final raw = await _readRange(wix, wixIndexStart, count * stride);
  final data = ByteData.sublistView(raw);
  final entries = <WixEntry>[];
  for (var i = 0; i < count; i++) {
    final p = i * stride;
    final offset = data.getInt32(p, Endian.little);
    final size = stride == 8 ? data.getInt32(p + 4, Endian.little) : null;
    if (offset < 0 || (offset != 0 && offset >= wilLength)) {
      return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
        'indexCorrupt: 第 $i 条 offset 越界，offset=$offset，WIL 长度=$wilLength',
        wilLength: wilLength, wixLength: wixLength, magic: magic, header: header,
        count: count, layout: layout, entries: entries, headerHex: _hex(headerBytes));
    }
    if (size != null && (size < 0 || (offset == 0 && size != 0) ||
        (offset > 0 && offset + size > wilLength))) {
      return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
        'indexCorrupt: 第 $i 条 size/范围非法，offset=$offset，size=$size，WIL 长度=$wilLength',
        wilLength: wilLength, wixLength: wixLength, magic: magic, header: header,
        count: count, layout: layout, entries: entries, headerHex: _hex(headerBytes));
    }
    entries.add(WixEntry(offset, size));
  }
  return _report(ProbeStatus.ok, wilPath, wxPath,
    'ok: 已根据 WIX 实际长度识别索引结构；仅完成索引探测，未解码图像帧',
    wilLength: wilLength, wixLength: wixLength, magic: magic, header: header,
    count: count, layout: layout, entries: entries, headerHex: _hex(headerBytes));
}

WilWixProbeReport _report(ProbeStatus status, String wilPath, String wixPath, String message, {
  int? wilLength, int? wixLength, Uint8List? magic, String header = '',
  int? count, String headerHex = '', WixIndexLayout layout = WixIndexLayout.unknown, List<WixEntry> entries = const [],
}) {
  final bytes = magic ?? Uint8List(0);
  return WilWixProbeReport(status: status, wilPath: wilPath, wixPath: wixPath,
    wilLength: wilLength, wixLength: wixLength,
    wilMagicHex: bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join(' '),
    wilMagicText: ascii.decode(bytes, allowInvalid: true).replaceAll(RegExp(r'[^\x20-\x7e]'), '.'),
    wixHeader: header, wixHeaderHex: headerHex, indexCount: count, layout: layout,
    entries: List.unmodifiable(entries), message: message);
}

Future<Uint8List> _readPrefix(File file, int max) async {
  final length = await file.length();
  return _readRange(file, 0, length < max ? length : max);
}
Future<Uint8List> _readRange(File file, int offset, int length) async {
  final handle = await file.open(mode: FileMode.read);
  try {
    await handle.setPosition(offset);
    final bytes = await handle.read(length);
    if (bytes.length != length) throw const FormatException('WIX 文件短读');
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
  if (args.length > 2 || name.contains('/') || name.contains(r'\')) {
    stderr.writeln('Usage: dart run tool/wil_wix_probe.dart [gameRootPath] [WIL-file-name]');
    return 64;
  }
  final data = Directory(root + Platform.pathSeparator + 'data');
  if (!await data.exists()) {
    stderr.writeln('fileMissing: 资源目录不存在：' + data.path);
    return 2;
  }
  final path = data.path + Platform.pathSeparator + name;
  final report = await probeWilWix(wilPath: path);
  stdout.writeln(const JsonEncoder.withIndent('  ').convert(report.toJson()));
  return report.status == ProbeStatus.ok ? 0 : 1;
}
Future<void> main(List<String> args) async { exitCode = await runProbe(args); }

String _hex(List<int> bytes) => bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join(' ');
