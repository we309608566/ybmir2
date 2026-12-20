import '../core/map_parser.dart';

/// 地图数据统一类型名，复用解析器的列优先 Tile 存储。
typedef MapData = MapParser;

/// 纯数据实体，不持有 Canvas、Flame Component、Image 等渲染对象。
///
/// x/y 使用地图格坐标（允许小数）；z 是同一 Y 深度内的细分排序层级。
class EntityData {
  EntityData({
    required this.x,
    required this.y,
    this.z = 0,
    this.spriteIndex = 0,
    this.action = 0,
    this.direction = 0,
    this.hp = 0,
    this.maxHp = 0,
    this.animationFrame = 0,
    this.animationElapsed = 0,
    this.moveFromX = 0,
    this.moveFromY = 0,
    this.moveToX = 0,
    this.moveToY = 0,
    this.moveElapsed = 0,
    this.moveDuration = 0,
    this.moving = false,
  });

  double x;
  double y;
  int z;
  int spriteIndex;
  int action;
  int direction;
  int hp;
  int maxHp;

  int animationFrame;
  double animationElapsed;

  double moveFromX;
  double moveFromY;
  double moveToX;
  double moveToY;
  double moveElapsed;
  double moveDuration;
  bool moving;

  /// 开始一次格坐标移动。调用发生在输入/网络逻辑层，不在帧循环中分配对象。
  void beginMove(double targetX, double targetY, double duration) {
    moveFromX = x;
    moveFromY = y;
    moveToX = targetX;
    moveToY = targetY;
    moveElapsed = 0;
    moveDuration = duration;
    moving = true;
  }

  /// 移动插值只写入已有数值字段，不创建临时对象。
  void updateMovement(double dt) {
    if (!moving) return;
    moveElapsed += dt;
    final duration = moveDuration;
    if (duration <= 0 || moveElapsed >= duration) {
      x = moveToX;
      y = moveToY;
      moving = false;
      return;
    }
    final t = moveElapsed / duration;
    x = moveFromX + (moveToX - moveFromX) * t;
    y = moveFromY + (moveToY - moveFromY) * t;
  }

  void advanceAnimation(double dt, double frameDuration, int frameCount) {
    if (frameCount <= 1 || frameDuration <= 0) return;
    animationElapsed += dt;
    while (animationElapsed >= frameDuration) {
      animationElapsed -= frameDuration;
      animationFrame++;
      if (animationFrame >= frameCount) animationFrame = 0;
    }
  }
}

/// 世界状态容器。entities 列表在初始化/场景切换时创建，帧循环只修改字段。
class WorldData {
  WorldData({
    required this.map,
    List<EntityData>? entities,
  }) : entities = entities ?? <EntityData>[];

  final List<EntityData> entities;
  final MapData map;

  /// 状态版本号；移动、动画、相机或实体集合变化时递增。
  int revision = 0;
}
