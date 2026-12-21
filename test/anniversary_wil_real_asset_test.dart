import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/resource/anniversary_wil_library.dart';

void main() {
  final assetRoot = Platform.environment['MIR2_ASSET_ROOT'];

  test(
    'decodes known frames from the ten-anniversary Prguse WIL/WIX assets',
    () async {
      final root = assetRoot!;
      final wil = File('$root/Prguse.wil');
      final wix = File('$root/Prguse.WIX');
      expect(await wil.exists(), isTrue, reason: wil.path);
      expect(await wix.exists(), isTrue, reason: wix.path);

      final library = await AnniversaryWilLibrary.open(
        wilFile: wil,
        wixFile: wix,
      );
      const expected = <int, (int, int)>{
        66: (76, 33),
        67: (76, 33),
        68: (44, 21),
        69: (120, 21),
        70: (120, 21),
        72: (56, 20),
      };
      for (final entry in expected.entries) {
        final frame = await library.decodeFrame(entry.key);
        expect(frame, isNotNull, reason: 'Prguse[\${entry.key}] is empty');
        expect(frame!.width, entry.value.$1,
            reason: 'Prguse[\${entry.key}] width');
        expect(frame.height, entry.value.$2,
            reason: 'Prguse[\${entry.key}] height');
        expect(frame.rgba.length, frame.width * frame.height * 4,
            reason: 'Prguse[\${entry.key}] RGBA byte count');
        // Keep offsets/origins visible in CI logs for later reference comparison.
        // ignore: avoid_print
        print('REAL_WIL_FRAME index=\${frame.index} '
            'size=\${frame.width}x\${frame.height} '
            'hot=\${frame.hotX},\${frame.hotY} offset=\${frame.fileOffset}');
      }
    },
    skip: assetRoot == null
        ? 'MIR2_ASSET_ROOT is only set in the real-LFS-asset CI job'
        : false,
  );
}
