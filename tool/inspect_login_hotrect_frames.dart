import 'dart:convert';
import 'dart:io';

import '../lib/core/resource/anniversary_wil_library.dart';

Future<void> main(List<String> args) async {
  final assetRoot = _arg(args, '--asset-root') ?? 'reference-mir2/Data';
  final outputPath = _arg(args, '--output') ??
      'build/login-frame-diagnostics.json';
  final wil = File('$assetRoot/Prguse.wil');
  final wix = File('$assetRoot/Prguse.WIX');

  if (!await wil.exists() || !await wix.exists()) {
    throw FileSystemException(
      'Required reference Prguse.wil/Prguse.WIX pair is missing',
      assetRoot,
    );
  }

  final library = await AnniversaryWilLibrary.open(
    wilFile: wil,
    wixFile: wix,
  );

  const targets = <int, Map<String, int>>{
    61: {'x': 25, 'y': 207},
    62: {'x': 169, 'y': 163},
    53: {'x': 130, 'y': 207},
    64: {'x': 252, 'y': 28},
  };

  final frames = <Map<String, Object?>>[];
  for (final index in [53, 61, 62, 64]) {
    final frame = await library.decodeFrame(index);
    if (frame == null) {
      throw StateError('Target WMainImages[$index] is an empty WIL slot');
    }
    final anchor = targets[index]!;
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
      'controlBaseAnchor': {'x': anchor['x'], 'y': anchor['y']},
      'hotRect': {
        'x': anchor['x'],
        'y': anchor['y'],
        'width': frame.width,
        'height': frame.height,
      },
    });
    stdout.writeln(
      'TARGET_FRAME index=$index size=${frame.width}x${frame.height} '
      'hot=${frame.hotX},${frame.hotY} offset=${frame.fileOffset}',
    );
  }

  final report = <String, Object?>{
    'status': 'all_target_frames_decoded',
    'referenceRepository': 'we309608566/mir2',
    'referenceCommit': '1e306daad5c380ed41c20e3cb40b6f80bf9091c6',
    'resourceSet': 'ten-anniversary client Data',
    'logicalLibraryMapping': 'WMainImages -> Data/Prguse.wil + Data/Prguse.WIX',
    'format': 'ten-anniversary #ILIB/#INDX',
    'imageCount': library.imageCount,
    'colorCount': library.colorCount,
    'recordHeaderVersion': library.btVersion,
    'wilBytes': await wil.length(),
    'wixBytes': await wix.length(),
    'extractionMethod':
        'AnniversaryWilLibrary.open + decodeFrame; width/height read from each WIL frame record header; no alpha-bound inference',
    'hotRectSemantics':
        'historical WIL frame dimensions frozen as layout constants; runtime hitbox is independent from WIL and sprite origin',
    'frames': frames,
  };

  final output = File(outputPath);
  await output.parent.create(recursive: true);
  await output.writeAsString(
    const JsonEncoder.withIndent('  ').convert(report) + '\n',
  );
  stdout.writeln('DIAGNOSTIC_REPORT=${output.path}');
}

String? _arg(List<String> args, String key) {
  final index = args.indexOf(key);
  if (index < 0 || index + 1 >= args.length) return null;
  return args[index + 1];
}
