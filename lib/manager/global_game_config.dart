class GlobalGameConfig {
  GlobalGameConfig._();
  static final GlobalGameConfig instance = GlobalGameConfig._();
  double _logicTickRate = 20.0, _defaultPlayerMoveSpeed = 60.0, _defaultPlayerAttackInterval = 0.8;
  int _lruMaxCommonFrame = 1200, _lruMaxEffectFrame = 400;
  bool _enableSpacePartition = true, _enableDebugLog = true;
  double get logicTickRate => _logicTickRate;
  set logicTickRate(double v) { if (v <= 0) throw ArgumentError.value(v); _logicTickRate = v; }
  double get defaultPlayerMoveSpeed => _defaultPlayerMoveSpeed;
  set defaultPlayerMoveSpeed(double v) { if (v < 0) throw ArgumentError.value(v); _defaultPlayerMoveSpeed = v; }
  double get defaultPlayerAttackInterval => _defaultPlayerAttackInterval;
  set defaultPlayerAttackInterval(double v) { if (v <= 0) throw ArgumentError.value(v); _defaultPlayerAttackInterval = v; }
  int get lruMaxCommonFrame => _lruMaxCommonFrame;
  set lruMaxCommonFrame(int v) { if (v < 0) throw ArgumentError.value(v); _lruMaxCommonFrame = v; }
  int get lruMaxEffectFrame => _lruMaxEffectFrame;
  set lruMaxEffectFrame(int v) { if (v < 0) throw ArgumentError.value(v); _lruMaxEffectFrame = v; }
  bool get enableSpacePartition => _enableSpacePartition;
  set enableSpacePartition(bool v) => _enableSpacePartition = v;
  bool get enableDebugLog => _enableDebugLog;
  set enableDebugLog(bool v) => _enableDebugLog = v;
}
