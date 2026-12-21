import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

const defaultGameRootPath = '/storage/emulated/0/mir2';
const wixHeaderLength = 44;
const maxIndexCount = 1000000;

enum ProbeStatus { ok, fileMissing, headerUnrecognized, indexCorrupt }

class WilWixProbeReport {
  const WilWixProbeReport({
    required this.status, required this.wilPath, required this.wixPath,
    required this.wilLength, required this.wixLength, required this.wilMagicHex,
    required this.wilMagicText, required this.wixHeader, required this.wixHeaderHex,
    required this.indexCount, required this.offsets, required this.message,
  });
  final ProbeStatus status;
  final String wilPath, wixPath, wilMagicHex, wilMagicText, wixHeader, wixHeaderHex, message;
  final int? wilLength, wixLength, indexCount;
  final List<int> offsets;

  Map<String, Object?> toJson() => {
    'status': status.name, 'wilPath': wilPath, 'wixPath': wixPath,
    'wilLength': wilLength, 'wixLength': wixLength,
    'wilMagicHex': wilMagicHex, 'wilMagicText': wilMagicText,
    'wixHeader': wixHeader, 'wixHeaderHex': wixHeaderHex,
    'indexCount': indexCount, 'indexEntryBytes': 4,
    'layout': 'uint32-offset-table-at-byte-44',
    'firstOffsets': offsets.take(5).toList(),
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
      'fileMissing: 配对 WIX 文件不存在；拒绝仅凭 WIL 推断帧索引',
      wilLength: wilLength, magic: magic);
  }
  final wixLength = await wix.length();
  final headerBytes = await _readRange(wix, 0, wixLength < wixHeaderLength ? wixLength : wixHeaderLength);
  final header = ascii.decode(headerBytes, allowInvalid: true).replaceAll('\x00', '').trim();
  if (wilLength < 4 || wixLength < wixHeaderLength) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'headerUnrecognized: WIL/WIX 头部长度不足', wilLength: wilLength,
      wixLength: wixLength, magic: magic, header: header, headerHex: _hex(headerBytes));
  }
  if (ascii.decode(magic.take(4).toList(), allowInvalid: true) == 'WILI') {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'headerUnrecognized: 检测到 WILI 标记；该变体尚未确认，拒绝猜测解析',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      header: header, headerHex: _hex(headerBytes));
  }
  final upper = header.toUpperCase();
  if (!upper.contains('#INDX') || !upper.contains('WEMADE ENTERTAINMENT INC.')) {
    return _report(ProbeStatus.headerUnrecognized, wilPath, wxPath,
      'headerUnrecognized: WIX 44 字节头不符合已知 #INDX / WEMADE 标识',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      header: header, headerHex: _hex(headerBytes));
  }

  final indexBytes = wixLength - wixHeaderLength;
  if (indexBytes == 0 || indexBytes % 4 != 0 || indexBytes ~/ 4 > maxIndexCount) {
    return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
      'indexCorrupt: WIX 索引区长度非法；header=44，indexBytes=$indexBytes，实际=$wixLength',
      wilLength: wilLength, wixLength: wixLength, magic: magic,
      header: header, headerHex: _hex(headerBytes));
  }
  final count = indexBytes ~/ 4;
  final raw = await _readRange(wix, wixHeaderLength, indexBytes);
  final data = ByteData.sublistView(raw);
  final offsets = <int>[];
  for (var i = 0; i < count; i++) {
    final offset = data.getUint32(i * 4, Endian.little);
    if (offset != 0 && offset >= wilLength) {
      return _report(ProbeStatus.indexCorrupt, wilPath, wxPath,
        'indexCorrupt: 第 $i 条 uint32 offset 越界，offset=$offset，WIL 长度=$wilLength',
        wilLength: wilLength, wixLength: wixLength, magic: magic,
        header: header, headerHex: _hex(headerBytes), count: count, offsets: offsets);
    }
    offsets.add(offset);
  }
  return _report(ProbeStatus.ok, wilPath, wxPath,
    'ok: 使用 WIX byte 44 起始的小端 uint32 offset 表；仅探测索引，不解码图像',
    wilLength: wilLength, wixLength: wixLength, magic: magic,
    header: header, headerHex: _hex(headerBytes), count: count, offsets: offsets);
}

WilWixProbeReport _report(ProbeStatus status, String wilPath, String wixPath, String message, {
  int? wilLength, int? wixLength, Uint8List? magic, String header = '',
  int? count, String headerHex = '', List<int> offsets = const [],
}) {
  final bytes = magic ?? Uint8List(0);
  return WilWixProbeReport(status: status, wilPath: wilPath, wixPath: wixPath,
    wilLength: wilLength, wixLength: wixLength,
    wilMagicHex: _hex(bytes),
    wilMagicText: ascii.decode(bytes, allowInvalid: true).replaceAll(RegExp(r'[^\x20-\x7e]'), '.'),
    wixHeader: header, wixHeaderHex: headerHex, indexCount: count,
    offsets: List.unmodifiable(offsets), message: message);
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
  if (args.length > 2 || name.contains('/') || name.contains(r'\\')) {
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
