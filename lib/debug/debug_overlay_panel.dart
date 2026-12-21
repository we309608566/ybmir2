import 'dart:ui' as ui;

import 'package:vector_math/vector_math_64.dart' as vm;

import '../input/hot_zone.dart';
import '../manager/game_logger.dart';
import '../resource/resource_manager.dart';
import '../world/player_actor.dart';
import 'debug_switch.dart';
import 'performance_stat_collector.dart';

/// Screen-space diagnostic HUD. It is never submitted to SceneRenderer.
class DebugOverlayPanel implements HotZone {
  DebugOverlayPanel({
    required this.collector,
    required this.playerProvider,
    ResourceManager? resources,
    this.onClose,
  }) : _resources = resources ?? ResourceManager.instance;

  final PerformanceStatCollector collector;
  final PlayerActor? Function() playerProvider;
  final ResourceManager _resources;
  final void Function()? onClose;
  final vm.Vector2 topLeft = vm.Vector2.zero();
  double width = 300;
  double height = 260;
  bool visible = false;
  bool _dragMove = false;
  bool _dragAttack = false;
  double _moveSlider = 60;
  double _attackSlider = 0.8;

  @override
  bool contains(vm.Vector2 pos) =>
      visible && pos.x >= topLeft.x && pos.x <= topLeft.x + width &&
      pos.y >= topLeft.y && pos.y <= topLeft.y + height;

  void layout(double screenWidth, double screenHeight) {
    width = (screenWidth - 24).clamp(260, 360).toDouble();
    height = 260;
    topLeft.setValues(12, 56);
  }

  void open() {
    if (!DebugSwitch.instance.enableDebugPanel) return;
    visible = true;
    final player = playerProvider();
    if (player != null) {
      _moveSlider = player.moveSpeed.clamp(0, 240).toDouble();
      _attackSlider = player.attackSpeed.clamp(0.1, 3).toDouble();
    }
  }

  void close() {
    visible = false;
    _dragMove = false;
    _dragAttack = false;
    onClose?.call();
  }

  void pointerDown(vm.Vector2 point) {
    if (!contains(point)) return;
    final localY = point.y - topLeft.y;
    if (localY >= 150 && localY < 182) {
      _dragMove = true;
      _updateMove(point.x);
    } else if (localY >= 194 && localY < 226) {
      _dragAttack = true;
      _updateAttack(point.x);
    } else if (localY >= 228) {
      final localX = point.x - topLeft.x;
      if (localX > width - 76) close();
      else if (localX > width - 166) {
        GameLogger.instance.warn('GC 提示：Flutter 未提供稳定的强制 GC API');
      } else {
        final removed = _resources.evictUnreferencedTemporaryFrames();
        GameLogger.instance.info('Debug LRU cleanup removed $removed unreferenced frames');
      }
    }
  }

  void pointerMove(vm.Vector2 point) {
    if (_dragMove) _updateMove(point.x);
    if (_dragAttack) _updateAttack(point.x);
  }

  void pointerUp() {
    _dragMove = false;
    _dragAttack = false;
  }

  void togglePerformance() {
    if (!DebugSwitch.instance.enableDebugPanel) return;
    visible = !visible;
  }

  void _updateMove(double x) {
    final value = (((x - topLeft.x - 92) / (width - 116)).clamp(0, 1) * 240).toDouble();
    _moveSlider = value;
    playerProvider()?.setMovementSpeeds(moveSpeed: value);
  }

  void _updateAttack(double x) {
    final value = (0.1 + ((x - topLeft.x - 92) / (width - 116)).clamp(0, 1) * 2.9).toDouble();
    _attackSlider = value;
    playerProvider()?.setMovementSpeeds(attackSpeed: value);
  }

  void render(ui.Canvas canvas) {
    if (!visible || !DebugSwitch.instance.enableDebugPanel) return;
    final rect = ui.Rect.fromLTWH(topLeft.x, topLeft.y, width, height);
    canvas.drawRRect(ui.RRect.fromRectAndRadius(rect, const ui.Radius.circular(8)),
      ui.Paint()..color = const ui.Color(0xE820242A));
    final s = collector.snapshot;
    final lines = <String>[
      'ybmir2 DEBUG',
      'Tick ${s.logicTickMs.toStringAsFixed(2)} ms   Render ${s.renderMs.toStringAsFixed(2)} ms',
      'Actor ${s.actorCount}   LowFreq ${s.lowFrequencyActorCount}',
      'Visible ${s.renderEntityCount}   Batch ${s.batchCount}',
      'LRU ${s.tempLruCount}   Resident ${s.residentFrameCount}',
      'WilFrame refs ${s.totalFrameReferences}',
      s.gcHint,
      '移动速度 ${_moveSlider.toStringAsFixed(1)}',
      '攻击间隔 ${_attackSlider.toStringAsFixed(2)} s',
    ];
    final paragraphStyle = ui.ParagraphStyle(
      fontSize: 12, maxLines: 1, ellipsis: '…',
      textDirection: ui.TextDirection.ltr,
    );
    for (var i = 0; i < lines.length; i++) {
      final builder = ui.ParagraphBuilder(paragraphStyle)
        ..pushStyle(ui.TextStyle(color: const ui.Color(0xFFF1F3F5)))
        ..addText(lines[i]);
      final paragraph = builder.build()..layout(ui.ParagraphConstraints(width: width - 20));
      canvas.drawParagraph(paragraph, ui.Offset(topLeft.x + 10, topLeft.y + 8 + i * 19));
    }
    _drawSlider(canvas, topLeft.y + 158, _moveSlider / 240);
    _drawSlider(canvas, topLeft.y + 202, (_attackSlider - 0.1) / 2.9);
    canvas.drawRect(ui.Rect.fromLTWH(topLeft.x + 8, topLeft.y + 230, width - 16, 22),
      ui.Paint()..color = const ui.Color(0xFF454C55));
    final footer = ui.ParagraphBuilder(paragraphStyle)
      ..pushStyle(ui.TextStyle(color: const ui.Color(0xFFF1F3F5), fontSize: 10))
      ..addText('清理LRU       GC提示       关闭');
    final footerParagraph = footer.build()..layout(ui.ParagraphConstraints(width: width - 20));
    canvas.drawParagraph(footerParagraph, ui.Offset(topLeft.x + 12, topLeft.y + 234));
  }

  void _drawSlider(ui.Canvas canvas, double y, double value) {
    final left = topLeft.x + 92;
    final right = topLeft.x + width - 16;
    final paint = ui.Paint()..color = const ui.Color(0xFF9AA6B2)..strokeWidth = 4;
    canvas.drawLine(ui.Offset(left, y), ui.Offset(right, y), paint);
    canvas.drawCircle(ui.Offset(left + (right - left) * value, y), 7,
      ui.Paint()..color = const ui.Color(0xFFE0B45A));
  }
}
