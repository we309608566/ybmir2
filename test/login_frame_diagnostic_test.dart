import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/resource/anniversary_wil_library.dart';

void main() {
  test('extracts the four original WMainImages login frame dimensions', () async {
    final root = Platform.environment['MIR2_ASSET_ROOT'] ??
        'reference-mir2/Data';
    final wil = File('$root/Prguse.wil');
    final wix = File('$root/Prguse.WIX');
    expect(await wil.exists(), isTrue, reason: wil.path);
    expect(await wix.exists(), isTrue, reason: wix.path);

    final wilSha256 = Platform.environment['PRGUSE_WIL_SHA256'];
    final wixSha256 = Platform.environment['PRGUSE_WIX_SHA256'];
    expect(wilSha256, matches(RegExp(r'^[0-9a-f]{64}      wilFile: wil,
      wixFile: wix,
    );

    const anchors = <int, (int, int)>{
      53: (130, 207),
      61: (25, 207),
      62: (169, 163),
      64: (252, 28),
    };

    final frames = <Map<String, Object?>>[];
    for (final entry in anchors.entries) {
      final frame = await library.decodeFrame(entry.key);
      expect(frame, isNotNull, reason: 'WMainImages[${entry.key}] is empty');
      final decoded = frame!;
      expect(decoded.width, inInclusiveRange(1, 4096));
      expect(decoded.height, inInclusiveRange(1, 4096));
      expect(decoded.rgba.length, decoded.width * decoded.height * 4);

      frames.add({
        'logicalLibrary': 'WMainImages',
        'physicalWil': 'Data/Prguse.wil',
        'physicalWix': 'Data/Prguse.WIX',
        'frameIndex': entry.key,
        'width': decoded.width,
        'height': decoded.height,
        'wilHotX': decoded.hotX,
        'wilHotY': decoded.hotY,
        'fileOffset': decoded.fileOffset,
        'controlBaseAnchor': {'x': entry.value.$1, 'y': entry.value.$2},
        'hotRect': {
          'x': entry.value.$1,
          'y': entry.value.$2,
          'width': decoded.width,
          'height': decoded.height,
        },
      });
      // ignore: avoid_print
      print('TARGET_FRAME index=${entry.key} '
          'size=${decoded.width}x${decoded.height} '
          'hot=${decoded.hotX},${decoded.hotY} offset=${decoded.fileOffset}');
    }

    final report = <String, Object?>{
      'status': 'all_target_frames_decoded',
      'referenceRepository': 'we309608566/mir2',
      'referenceCommit': '1e306daad5c380ed41c20e3cb40b6f80bf9091c6',
      'resourceSet': 'ten-anniversary client Data',
      'logicalLibraryMapping':
          'WMainImages -> Data/Prguse.wil + Data/Prguse.WIX',
      'format': 'ten-anniversary #ILIB/#INDX',
      'imageCount': library.imageCount,
      'colorCount': library.colorCount,
      'recordHeaderVersion': library.btVersion,
      'wilBytes': await wil.length(),
      'wixBytes': await wix.length(),
      'wilSha256': wilSha256,
      'wixSha256': wixSha256,
      'extractionMethod':
          'AnniversaryWilLibrary.open + decodeFrame; dimensions read from WIL frame record header; no alpha-bound inference',
      'hotRectSemantics':
          'historical WIL frame dimensions frozen as layout constants; runtime hitbox independent from WIL and sprite origin',
      'frames': frames,
    };

    final output = File('build/login-frame-diagnostics.json');
    await output.parent.create(recursive: true);
    await output.writeAsString(
      const JsonEncoder.withIndent('  ').convert(report) + '\n',
    );
    // ignore: avoid_print
    print('DIAGNOSTIC_REPORT=${output.path}');
  });
}
)));
    expect(wixSha256, matches(RegExp(r'^[0-9a-f]{64}      wilFile: wil,
      wixFile: wix,
    );

    const anchors = <int, (int, int)>{
      53: (130, 207),
      61: (25, 207),
      62: (169, 163),
      64: (252, 28),
    };

    final frames = <Map<String, Object?>>[];
    for (final entry in anchors.entries) {
      final frame = await library.decodeFrame(entry.key);
      expect(frame, isNotNull, reason: 'WMainImages[${entry.key}] is empty');
      final decoded = frame!;
      expect(decoded.width, inInclusiveRange(1, 4096));
      expect(decoded.height, inInclusiveRange(1, 4096));
      expect(decoded.rgba.length, decoded.width * decoded.height * 4);

      frames.add({
        'logicalLibrary': 'WMainImages',
        'physicalWil': 'Data/Prguse.wil',
        'physicalWix': 'Data/Prguse.WIX',
        'frameIndex': entry.key,
        'width': decoded.width,
        'height': decoded.height,
        'wilHotX': decoded.hotX,
        'wilHotY': decoded.hotY,
        'fileOffset': decoded.fileOffset,
        'controlBaseAnchor': {'x': entry.value.$1, 'y': entry.value.$2},
        'hotRect': {
          'x': entry.value.$1,
          'y': entry.value.$2,
          'width': decoded.width,
          'height': decoded.height,
        },
      });
      // ignore: avoid_print
      print('TARGET_FRAME index=${entry.key} '
          'size=${decoded.width}x${decoded.height} '
          'hot=${decoded.hotX},${decoded.hotY} offset=${decoded.fileOffset}');
    }

    final report = <String, Object?>{
      'status': 'all_target_frames_decoded',
      'referenceRepository': 'we309608566/mir2',
      'referenceCommit': '1e306daad5c380ed41c20e3cb40b6f80bf9091c6',
      'resourceSet': 'ten-anniversary client Data',
      'logicalLibraryMapping':
          'WMainImages -> Data/Prguse.wil + Data/Prguse.WIX',
      'format': 'ten-anniversary #ILIB/#INDX',
      'imageCount': library.imageCount,
      'colorCount': library.colorCount,
      'recordHeaderVersion': library.btVersion,
      'wilBytes': await wil.length(),
      'wixBytes': await wix.length(),
      'extractionMethod':
          'AnniversaryWilLibrary.open + decodeFrame; dimensions read from WIL frame record header; no alpha-bound inference',
      'hotRectSemantics':
          'historical WIL frame dimensions frozen as layout constants; runtime hitbox independent from WIL and sprite origin',
      'frames': frames,
    };

    final output = File('build/login-frame-diagnostics.json');
    await output.parent.create(recursive: true);
    await output.writeAsString(
      const JsonEncoder.withIndent('  ').convert(report) + '\n',
    );
    // ignore: avoid_print
    print('DIAGNOSTIC_REPORT=${output.path}');
  });
}
)));

    final library = await AnniversaryWilLibrary.open(
      wilFile: wil,
      wixFile: wix,
    );

    const anchors = <int, (int, int)>{
      53: (130, 207),
      61: (25, 207),
      62: (169, 163),
      64: (252, 28),
    };

    final frames = <Map<String, Object?>>[];
    for (final entry in anchors.entries) {
      final frame = await library.decodeFrame(entry.key);
      expect(frame, isNotNull, reason: 'WMainImages[${entry.key}] is empty');
      final decoded = frame!;
      expect(decoded.width, inInclusiveRange(1, 4096));
      expect(decoded.height, inInclusiveRange(1, 4096));
      expect(decoded.rgba.length, decoded.width * decoded.height * 4);

      frames.add({
        'logicalLibrary': 'WMainImages',
        'physicalWil': 'Data/Prguse.wil',
        'physicalWix': 'Data/Prguse.WIX',
        'frameIndex': entry.key,
        'width': decoded.width,
        'height': decoded.height,
        'wilHotX': decoded.hotX,
        'wilHotY': decoded.hotY,
        'fileOffset': decoded.fileOffset,
        'controlBaseAnchor': {'x': entry.value.$1, 'y': entry.value.$2},
        'hotRect': {
          'x': entry.value.$1,
          'y': entry.value.$2,
          'width': decoded.width,
          'height': decoded.height,
        },
      });
      // ignore: avoid_print
      print('TARGET_FRAME index=${entry.key} '
          'size=${decoded.width}x${decoded.height} '
          'hot=${decoded.hotX},${decoded.hotY} offset=${decoded.fileOffset}');
    }

    final report = <String, Object?>{
      'status': 'all_target_frames_decoded',
      'referenceRepository': 'we309608566/mir2',
      'referenceCommit': '1e306daad5c380ed41c20e3cb40b6f80bf9091c6',
      'resourceSet': 'ten-anniversary client Data',
      'logicalLibraryMapping':
          'WMainImages -> Data/Prguse.wil + Data/Prguse.WIX',
      'format': 'ten-anniversary #ILIB/#INDX',
      'imageCount': library.imageCount,
      'colorCount': library.colorCount,
      'recordHeaderVersion': library.btVersion,
      'wilBytes': await wil.length(),
      'wixBytes': await wix.length(),
      'extractionMethod':
          'AnniversaryWilLibrary.open + decodeFrame; dimensions read from WIL frame record header; no alpha-bound inference',
      'hotRectSemantics':
          'historical WIL frame dimensions frozen as layout constants; runtime hitbox independent from WIL and sprite origin',
      'frames': frames,
    };

    final output = File('build/login-frame-diagnostics.json');
    await output.parent.create(recursive: true);
    await output.writeAsString(
      const JsonEncoder.withIndent('  ').convert(report) + '\n',
    );
    // ignore: avoid_print
    print('DIAGNOSTIC_REPORT=${output.path}');
  });
}
