import 'dart:async';
import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flame/components.dart';
import 'package:flutter/foundation.dart';

import '../../core/hum_analyzer.dart';
import '../../core/texture_cache.dart';
import '../../core/wil_parser.dart';

/// 本地玩家驱动：主线程插值移动，并按有效 Hum.wil 帧区间循环动画。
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
    final index = HumAnalyzer.getFrameIndex(HumAction.idle, 0, 0);
    debugPrint('[ANIM] action=Idle dir=0 frame=0 -> wilIndex=$index');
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

  static const double _moveSpeed = 8.0;
  static const double _arrivalDistance = 2.5;
  static const double _walkFrameDuration = 0.10;
  static const double _idleFrameDuration = 0.20;

  bool get isMoving => _moving;
  int get direction => _direction;
  HumAction get action => _action;
  Vector2? get targetPosition => _targetPosition?.clone();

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

  /// 点击只设置目标；禁止在输入回调中直接改 position。
  void setTargetPosition(Vector2 targetPosition) {
    final target = targetPosition.clone();
    final dx = target.x - position.x;
    final dy = target.y - position.y;
    final distance = math.sqrt(dx * dx + dy * dy);

    if (distance <= _arrivalDistance) {
      _targetPosition = null;
      _moving = false;
      updateAnimation(HumAction.idle, _direction);
      return;
    }

    _targetPosition = target;
    _moving = true;
    updateAnimation(HumAction.walk, directionFromDelta(dx, dy));

    debugPrint('[MOVE] Target=(${target.x.toStringAsFixed(1)},'
        '${target.y.toStringAsFixed(1)}), Direction=$_direction, '
        'Distance=${distance.toStringAsFixed(1)}');
  }

  /// 保留旧调用名，行为仍然只是设置目标点。
  void moveTo(Vector2 targetPosition) => setTargetPosition(targetPosition);

  void updateAnimation(HumAction action, int direction) {
    final safeDirection = direction.clamp(0, 7).toInt();
    if (_action == action && _direction == safeDirection) return;

    _action = action;
    _direction = safeDirection;
    _frame = 0;
    _frameElapsed = 0;
    _requestCurrentFrame();
  }

  @override
  void update(double dt) {
    super.update(dt);

    // 本地玩家位置由 Flame 主线程每帧预测，不等待后台 Isolate 同步。
    _moveTowardTarget(dt);
    _advanceAnimation(dt);
    priority = _depthPriority(position.y);
  }

  void _moveTowardTarget(double dt) {
    final target = _targetPosition;
    if (!_moving || target == null) return;

    final delta = target - position;
    if (delta.length <= _arrivalDistance) {
      position = target.clone();
      _targetPosition = null;
      _moving = false;
      updateAnimation(HumAction.idle, _direction);
      return;
    }

    final factor = (_moveSpeed * dt).clamp(0.0, 1.0).toDouble();
    // vector_math 2.1.4 的 Vector2 没有静态 lerp；此表达式等价于
    // current + (target - current) * t，且只在 update(dt) 中执行。
    position = position + delta * factor;
  }

  void _advanceAnimation(double dt) {
    final frameDuration =
        _action == HumAction.idle ? _idleFrameDuration : _walkFrameDuration;

    _frameElapsed += dt;
    while (_frameElapsed >= frameDuration) {
      _frameElapsed -= frameDuration;

      // HumAnalyzer 只返回有效帧范围：Idle 0..3，Walk 0..5。
      // 每方向的空槽不会被推进或请求。
      final frameCount = _action == HumAction.idle
          ? HumAnalyzer.idleFrameCount
          : HumAnalyzer.walkFrameCount;
      _frame = (_frame + 1) % frameCount;
      _requestCurrentFrame();
    }
  }

  void _requestCurrentFrame() {
    final action = _action;
    final direction = _direction;
    final frame = _frame;
    final index = HumAnalyzer.getFrameIndex(action, direction, frame);
    if (index < 0 || index >= _hum.imageCount) {
      debugPrint('[ANIM][WARN] action=${action.name} dir=$direction '
          'frame=$frame -> wilIndex=$index out-of-range '
          '(imageCount=${_hum.imageCount})');
      return;
    }

    final token = ++_frameRequestToken;
    final key = _textureKey(_hum, index);
    unawaited(_loadAndApplyFrame(
      index, key, token, action, direction, frame,
    ));
  }

  Future<void> _loadAndApplyFrame(
    int index,
    String key,
    int token,
    HumAction action,
    int direction,
    int frame,
  ) async {
    try {
      final image = await TextureCache.instance.getOrLoad(
        key,
        () => _hum.decodeImage(index),
      );
      if (image == null || token != _frameRequestToken || isRemoving) return;

      TextureCache.instance.pin(key);
      sprite = Sprite(image);
      size.setValues(image.width.toDouble(), image.height.toDouble());

      final previousKey = _activeTextureKey;
      _activeTextureKey = key;
      if (previousKey != key) TextureCache.instance.unpin(previousKey);

      // 仅在素材帧真正应用到 Sprite 后打印，日志对应屏幕当前实际显示的帧。
      debugPrint('[ANIM] action=${action.name == 'walk' ? 'Walk' : 'Idle'} '
          'dir=$direction frame=$frame -> wilIndex=$index');
    } catch (error) {
      debugPrint('[ANIM][FRAME_ERROR] wilIndex=$index error=$error');
    }
  }

  // 与 TreeComponent 保持相同的脚底 Y 优先级规则。
  static int _depthPriority(double y) => -(y * 10).round();

  @override
  void onRemove() {
    _frameRequestToken++;
    TextureCache.instance.unpin(_activeTextureKey);
    super.onRemove();
  }
}
