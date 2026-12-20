import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/manager/global_game_config.dart';

void main() {
  group('GlobalGameConfig', () {
    test('is a stable singleton', () {
      expect(identical(GlobalGameConfig.instance, GlobalGameConfig.instance), isTrue);
    });

    test('exposes and updates configured defaults', () {
      final config = GlobalGameConfig.instance;
      config.logicTickRate = 20.0;
      config.defaultPlayerMoveSpeed = 72.0;
      config.defaultPlayerAttackInterval = 0.65;
      config.lruMaxCommonFrame = 1500;
      config.lruMaxEffectFrame = 500;
      config.enableSpacePartition = false;
      config.enableDebugLog = false;

      expect(config.logicTickRate, 20.0);
      expect(config.defaultPlayerMoveSpeed, 72.0);
      expect(config.defaultPlayerAttackInterval, 0.65);
      expect(config.lruMaxCommonFrame, 1500);
      expect(config.lruMaxEffectFrame, 500);
      expect(config.enableSpacePartition, isFalse);
      expect(config.enableDebugLog, isFalse);

      config.defaultPlayerMoveSpeed = 60.0;
      config.defaultPlayerAttackInterval = 0.8;
      config.lruMaxCommonFrame = 1200;
      config.lruMaxEffectFrame = 400;
      config.enableSpacePartition = true;
      config.enableDebugLog = true;
    });
  });
}
