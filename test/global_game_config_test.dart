import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/manager/global_game_config.dart';

void main() {
  group('GlobalGameConfig', () {
    test('singleton and defaults', () {
      final first = GlobalGameConfig.instance;
      final second = GlobalGameConfig.instance;
      expect(identical(first, second), isTrue);
      expect(first.logicTickRate, 20.0);
      expect(first.defaultPlayerMoveSpeed, 60.0);
      expect(first.defaultPlayerAttackInterval, 0.8);
      expect(first.lruMaxCommonFrame, 1200);
      expect(first.lruMaxEffectFrame, 400);
      expect(first.enableSpacePartition, isTrue);
      expect(first.enableDebugLog, isTrue);
    });
    test('rejects invalid tick rate', () {
      expect(() => GlobalGameConfig.instance.logicTickRate = 0,
          throwsArgumentError);
    });
  });
}
