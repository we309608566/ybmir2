import '../core/map_parser.dart';

/// 动作编号：与网络协议动作映射层对接时可集中替换。
class GameAction {
  GameAction._();
  static const int idle = 0;
  static const int walk = 1;
  static const int run = 2;
  static const int attack = 3;
}

/// 纯数值实体状态；不持有 Flame Component、Canvas 或 ui.Image。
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

  /// 地图格坐标，允许小数；渲染时转换为 48x32 世界像素。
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

  /// 离散移动插值接口，供寻路/网络同步使用。
  void beginMove(double targetX, double targetY, double duration) {
    moveFromX = x;
    moveFromY = y;
    moveToX = targetX;
    moveToY = targetY;
    moveElapsed = 0;
    moveDuration = duration;
    moving = true;
  }

  /// 只更新已有数值字段；不在 update 中分配临时对象。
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

/// 地图数据统一类型名，复用解析器的列优先 Tile 存储。
typedef MapData = MapParser;

/// 世界状态容器。entities 在场景初始化阶段创建，帧循环只更新实体字段。
class WorldData {
  WorldData({required this.map, List<EntityData>? entities})
      : entities = entities ?? <EntityData>[];

  final List<EntityData> entities;
  final MapData map;
  int revision = 0;

  EntityData? get player {
    for (var i = 0; i < entities.length; i++) {
      if (entities[i].isPlayer) return entities[i];
    }
    return null;
  }
}
