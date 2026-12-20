/// 调试面板与游戏逻辑共享的运行时配置。
/// 静态数值在启动时初始化，Slider 只更新数值，不替换配置对象。
class GameConfig {
  GameConfig._();

  static double movementSpeed = 2.0;
  static double attackFrameDuration = 0.12;
  static const double walkSpeedMultiplier = 1.0;
  static const double runSpeedMultiplier = 2.0;
  static const double runThreshold = 0.95;
  static const int attackAction = GameAction.attack;
  static const int attackFrameCount = 6;
}

/// 动作编号集中定义，避免 UI、输入和渲染层使用不一致的魔法数字。
class GameAction {
  GameAction._();

  static const int idle = 0;
  static const int walk = 1;
  static const int run = 2;
  static const int attack = 3;
}
