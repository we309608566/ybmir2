import '../../../common/models.dart';

class GameEntity {
  GameEntity({
    required this.id,
    required this.type,
    required this.position,
    required this.hp,
    required this.mp,
    this.action = 0,
    this.direction = 0,
  });

  final int id;
  final String type;
  Vector2 position;
  int hp;
  int mp;
  int action;
  int direction;
}
