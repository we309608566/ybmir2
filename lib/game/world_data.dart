import '../core/map_parser.dart';

/// 地图数据类型别名：保留 MapParser 的列优先 Tile 存储与边界检查。
typedef MapData = MapParser;

/// 纯数据实体。该类不持有 Canvas、Component、Image 等渲染对象。
///
/// x/y 为地图格坐标（可带小数用于移动插值），z 为排序层级。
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

  /// 在 update 中推进插值；不创建临时对象或集合。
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

/// 世界状态容器。entities 在初始化阶段创建，游戏循环中只修改其字段。
class WorldData {
  WorldData({
    required this.map,
    List<EntityData>? entities,
  }) : entities = entities ?? <EntityData>[];

  final List<EntityData> entities;
  final MapData map;
}
