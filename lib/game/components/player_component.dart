import 'dart:async';
import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:flutter/foundation.dart';

import '../../core/hum_analyzer.dart';
import '../../core/texture_cache.dart';
import '../../core/wil_parser.dart';

/// 使用 Hum.wil 实物帧的玩家控制器：Idle <-> Walk、平滑移动、方向动画。
class PlayerComponent extends SpriteComponent {
  PlayerComponent({
    required WilParser hum,
    required ui.Image image,
    required Vector2 position,
  })  : _hum = hum,
        _activeTextureKey = _textureKey(hum, 0),
        super(
          sprite: Sprite(image),
          position: position,
          size: Vector2(image.width.toDouble(), image.height.toDouble()),
          anchor: Anchor.bottomCenter,
          priority: _depthPriority(position.y),
        ) {
    TextureCache.instance.pin(_activeTextureKey);
  }

  final WilParser _hum;
  String _activeTextureKey;
  Vector2? _targetPosition;
  HumAction _action = HumAction.idle;
  int _direction = 0;
  int _frame = 0;
  double _frameElapsed = 0;
  int _frameRequestToken = 0;
  bool _moving = false;

  bool get isMoving => _moving;
  int get direction => _direction;
  HumAction get action => _action;

  static String _textureKey(WilParser parser, int index) =>
      '${parser.path.split('/').last}#$index';

  /// Flutter 屏幕坐标：X 向右、Y 向下。
  /// 0下、1左下、2左、3左上、4上、5右上、6右、7右下。
  static int directionFromDelta(double dx, double dy) {
    if (dx.abs() < 0.001 && dy.abs() < 0.001) return 0;
    final angle = math.atan2(dy, dx);
    final sector = ((angle / (math.pi / 4)).round() % 8 + 8) % 8;
    return (sector + 6) % 8;
  }

  /// 显式切换动作/方向；只有状态变化时才重置动画帧。
  void updateAnimation(HumAction action, int direction) {
    final safeDirection = direction.clamp(0, 7).toInt();
    if (_action == action && _direction == safeDirection) return;
    _action = action;
    _direction = safeDirection;
    _frame = 0;
    _frameElapsed = 0;
    _requestCurrentFrame();
  }

  /// 设置移动目标并立即转向目标方向；实际位移在 update 中平滑完成。
  void moveTo(Vector2 targetPosition) {
    final target = targetPosition.clone();
    final dx = target.x - position.x;
    final dy = target.y - position.y;
    final distance = math.sqrt(dx * dx + dy * dy);
    if (distance < 2.0) {
      _targetPosition = null;
      _moving = false;
      updateAnimation(HumAction.idle, _direction);
      return;
    }

    _targetPosition = target;
    _moving = true;
    _direction = directionFromDelta(dx, dy);
    updateAnimation(HumAction.walk, _direction);
    debugPrint('[MOVE] Target=(${target.x.toStringAsFixed(1)},'
        '${target.y.toStringAsFixed(1)}), Direction=$_direction, '
        'Distance=${distance.toStringAsFixed(1)}');
  }

  @override
  void update(double dt) {
    super.update(dt);
    _moveTowardTarget(dt);
    _advanceAnimation(dt);
    priority = _depthPriority(position.y);
  }

  void _moveTowardTarget(double dt) {
    final target = _targetPosition;
    if (!_moving || target == null) return;

    final dx = target.x - position.x;
    final dy = target.y - position.y;
    final distance = math.sqrt(dx * dx + dy * dy);
    if (distance <= 2.5) {
      position.setFrom(target);
      _targetPosition = null;
      _moving = false;
      updateAnimation(HumAction.idle, _direction);
      return;
    }

    // 指数式 Lerp，避免瞬移；大 dt 时限制单帧最大插值比例。
    final factor = (dt * 8.0).clamp(0.0, 1.0).toDouble();
    position.x += dx * factor;
    position.y += dy * factor;
  }

  void _advanceAnimation(double dt) {
    final frameDuration = _action == HumAction.idle ? 0.20 : 0.09;
    _frameElapsed += dt;
    if (_frameElapsed < frameDuration) return;

    _frameElapsed %= frameDuration;
    final frameCount = _action == HumAction.idle
        ? HumAnalyzer.idleFrameCount
        : HumAnalyzer.walkFrameCount;
    _frame = (_frame + 1) % frameCount;
    _requestCurrentFrame();
  }

  void _requestCurrentFrame() {
    final index = HumAnalyzer.getFrameIndex(_action, _direction, _frame);
    if (index < 0 || index >= _hum.imageCount) {
      debugPrint('[PLAYER][WARN] Hum.wil[$index] 越界，imageCount=${_hum.imageCount}');
      return;
    }

    final token = ++_frameRequestToken;
    final key = _textureKey(_hum, index);
    unawaited(TextureCache.instance
        .getOrLoad(key, () => _hum.decodeImage(index))
        .then((image) {
      if (image == null || token != _frameRequestToken) return;

      TextureCache.instance.pin(key);
      sprite = Sprite(image);
      size.setValues(image.width.toDouble(), image.height.toDouble());

      final previousKey = _activeTextureKey;
      _activeTextureKey = key;
      if (previousKey != key) TextureCache.instance.unpin(previousKey);
    }).catchError((Object error) {
      debugPrint('[PLAYER][FRAME_ERROR] index=$index error=$error');
    }));
  }

  // 项目验收约定：较大 Y 的角色位于树后，较小 Y 的角色位于树前。
  // 因此按负 Y 排序：大 Y 先画，小 Y 后画。
  static int _depthPriority(double y) => -(y * 10).round();

  @override
  void onRemove() {
    _frameRequestToken++;
    TextureCache.instance.unpin(_activeTextureKey);
    super.onRemove();
  }
}
