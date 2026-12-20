/// 调试面板与游戏逻辑共享的运行时配置。
/// 静态数值在启动时初始化，Slider 只更新数值，不替换配置对象。
class GameConfig {
  GameConfig._();

  static double movementSpeed = 2.0;
  static double attackFrameDuration = 0.12;
  static const double walkSpeedMultiplier = 1.0;
  static const double runSpeedMultiplier = 2.0;
  static const double runThreshold = 0.95;
  static const int attackAction = 3;
  static const int attackFrameCount = 6;
}
