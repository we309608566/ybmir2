import 'dart:convert';
import 'dart:io';

import '../lib/core/resource/anniversary_wil_library.dart';

Future<void> main(List<String> args) async {
  final assetRoot = _arg(args, '--asset-root') ?? 'reference-mir2/Data';
  final outputPath = _arg(args, '--output') ?? 'build/login-frame-diagnostics.json';
  final wil = File('$assetRoot/Prguse.wil');
  final wix = File('$assetRoot/Prguse.WIX');

  if (!await wil.exists() || !await wix.exists()) {
    throw FileSystemException('Required reference Prguse WIL/WIX pair is missing', assetRoot);
  }

  final library = await AnniversaryWilLibrary.open(wilFile: wil, wixFile: wix);
  const anchors = <int, Map<String, int>>{
    61: {'x': 25, 'y': 207},
    62: {'x': 169, 'y': 163},
    53: {'x': 130, 'y': 207},
    64: {'x': 252, 'y': 28},
  };

  final frames = <Map<String, Object?>>[];
  for (final index in [53, 61, 62, 64]) {
    final frame = await library.decodeFrame(index);
    if (frame == null) throw StateError('WMainImages[$index] is an empty WIL slot');
    final anchor = anchors[index]!;
    frames.add({
      'logicalLibrary': 'WMainImages',
      'physicalWil': 'Data/Prguse.wil',
      'physicalWix': 'Data/Prguse.WIX',
      'frameIndex': index,
      'width': frame.width,
      'height': frame.height,
      'wilHotX': frame.hotX,
      'wilHotY': frame.hotY,
      'fileOffset': frame.fileOffset,
      'controlBaseAnchor': anchor,
      'hotRect': {
        'x': anchor['x'],
        'y': anchor['y'],
        'width': frame.width,
        'height': frame.height,
      },
    });
    stdout.writeln('TARGET_FRAME index=$index size=${frame.width}x${frame.height} '
        'hot=${frame.hotX},${frame.hotY} offset=${frame.fileOffset}');
  }

  final report = <String, Object?>{
    'status': 'all_target_frames_decoded',
    'referenceRepository': 'we309608566/mir2',
    'referenceCommit': '1e306daad5c380ed41c20e3cb40b6f80bf9091c6',
    'resourceSet': 'ten-anniversary client Data',
    'logicalLibraryMapping': 'WMainImages -> Data/Prguse.wil + Data/Prguse.WIX',
    'format': '#ILIB/#INDX',
    'imageCount': library.imageCount,
    'colorCount': library.colorCount,
    'recordHeaderVersion': library.btVersion,
    'wilBytes': await wil.length(),
    'wixBytes': await wix.length(),
    'wilSha256': _arg(args, '--wil-sha256'),
    'wixSha256': _arg(args, '--wix-sha256'),
    'extractionMethod': 'AnniversaryWilLibrary.open + decodeFrame; dimensions read from WIL frame record header, not alpha bounds',
    'hotRectSemantics': 'Historical WIL frame dimensions frozen as layout constants; runtime hitbox is independent of WIL and sprite origin',
    'frames': frames,
  };

  final output = File(outputPath);
  await output.parent.create(recursive: true);
  await output.writeAsString(const JsonEncoder.withIndent('  ').convert(report) + '\n');
  stdout.writeln('DIAGNOSTIC_REPORT=${output.path}');
}

String? _arg(List<String> args, String key) {
  final i = args.indexOf(key);
  return i < 0 || i + 1 >= args.length ? null : args[i + 1];
}
