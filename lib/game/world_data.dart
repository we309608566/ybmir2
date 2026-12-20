import '../core/map_parser.dart';

/// 动作编号：与网络协议动作映射层对接时可集中替换。
class GameAction {
  GameAction._();

  static const int idle = 0;
  static const int walk = 1;
  static const int run = 2;
  static const int attack = 3;
}

/// 纯数据实体。严禁继承 Flame Component，渲染器只读取这些字段。
///
/// x/y 为地图格坐标；spriteIndex 为 WIL 资源索引。
/// 所有高频更新均只写入现有数值字段，不创建替代实体或临时向量。
class EntityData {
  EntityData({
    required this.x,
    required this.y,
    this.z = 0,
    this.spriteIndex = 0,
    this.action = GameAction.idle,
    this.direction = 0,
    this.hp = 0,
    this.maxHp = 0,
    this.isPlayer = false,
    this.isNpc = false,
    this.npcId = 0,
  });

  double x;
  double y;
  int z;
  int spriteIndex;
  int action;
  int direction;
  int hp;
  int maxHp;
  bool isPlayer;
  bool isNpc;
  int npcId;

  int animationFrame = 0;
  double animationElapsed = 0;
  double actionElapsed = 0;

  double moveFromX = 0;
  double moveFromY = 0;
  double moveToX = 0;
  double moveToY = 0;
  double moveElapsed = 0;
  double moveDuration = 0;
  bool moving = false;

  void beginMove(double targetX, double targetY, double duration) {
    moveFromX = x;
    moveFromY = y;
    moveToX = targetX;
    moveToY = targetY;
    moveElapsed = 0;
    moveDuration = duration;
    moving = true;
  }

  /// 只更新本对象字段，不创建 Offset、Vector2 或新 EntityData。
  void updateMovement(double dt) {
    if (!moving) return;

    moveElapsed += dt;
    if (moveDuration <= 0 || moveElapsed >= moveDuration) {
      x = moveToX;
      y = moveToY;
      moving = false;
      return;
    }

    final t = moveElapsed / moveDuration;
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

/// 世界状态容器。地图格子使用 MapData 的 TypedData SoA；实体列表只存实体数据。
class WorldData {
  WorldData({required this.map, List<EntityData>? entities})
      : entities = entities ?? <EntityData>[];

  final MapData map;
  final List<EntityData> entities;
  int revision = 0;

  EntityData? get player {
    for (var i = 0; i < entities.length; i++) {
      final entity = entities[i];
      if (entity.isPlayer) return entity;
    }
    return null;
  }
}
