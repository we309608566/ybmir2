class GlobalGameConfig {
  GlobalGameConfig._();
  static final GlobalGameConfig instance = GlobalGameConfig._();
  double _logicTickRate = 20.0;
  double _defaultPlayerMoveSpeed = 60.0;
  double _defaultPlayerAttackInterval = 0.8;
  int _lruMaxCommonFrame = 1200;
  int _lruMaxEffectFrame = 400;
  bool _enableSpacePartition = true;
  bool _enableDebugLog = true;

  double get logicTickRate => _logicTickRate;
  set logicTickRate(double value) {
    if (value <= 0) throw ArgumentError.value(value, 'logicTickRate');
    _logicTickRate = value;
  }
  double get defaultPlayerMoveSpeed => _defaultPlayerMoveSpeed;
  set defaultPlayerMoveSpeed(double value) {
    if (value < 0) throw ArgumentError.value(value, 'defaultPlayerMoveSpeed');
    _defaultPlayerMoveSpeed = value;
  }
  double get defaultPlayerAttackInterval => _defaultPlayerAttackInterval;
  set defaultPlayerAttackInterval(double value) {
    if (value < 0) throw ArgumentError.value(value, 'defaultPlayerAttackInterval');
    _defaultPlayerAttackInterval = value;
  }
  int get lruMaxCommonFrame => _lruMaxCommonFrame;
  set lruMaxCommonFrame(int value) {
    if (value < 0) throw ArgumentError.value(value, 'lruMaxCommonFrame');
    _lruMaxCommonFrame = value;
  }
  int get lruMaxEffectFrame => _lruMaxEffectFrame;
  set lruMaxEffectFrame(int value) {
    if (value < 0) throw ArgumentError.value(value, 'lruMaxEffectFrame');
    _lruMaxEffectFrame = value;
  }
  bool get enableSpacePartition => _enableSpacePartition;
  set enableSpacePartition(bool value) => _enableSpacePartition = value;
  bool get enableDebugLog => _enableDebugLog;
  set enableDebugLog(bool value) => _enableDebugLog = value;
}
