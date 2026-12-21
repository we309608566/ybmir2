class RoleInfo {
  const RoleInfo({required this.name, required this.job, required this.level, required this.hp, required this.mp});
  final String name;
  final int job;
  final int level;
  final int hp;
  final int mp;

  Map<String, Object?> toJson() => {'name': name, 'job': job, 'level': level, 'hp': hp, 'mp': mp};
}

class Vector2 {
  const Vector2(this.x, this.y);
  final double x;
  final double y;
}
