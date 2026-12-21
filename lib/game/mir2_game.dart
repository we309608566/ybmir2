import 'package:flame/events.dart';
import 'package:flame/game.dart' hide Vector2;
import 'package:vector_math/vector_math_64.dart';

import '../input/game_input_manager.dart';
import '../render/scene_renderer.dart';
import '../world/space_hash_grid.dart';
import '../debug/debug_switch.dart';
import '../debug/performance_stat_collector.dart';
import '../debug/debug_overlay_panel.dart';
import '../debug/stat_log_dumper.dart';
import '../manager/game_logger.dart';

/// Flame game host with a fixed-screen HUD and a 20 TPS input/gameplay step.
class YbMir2Game extends FlameGame with TapCallbacks, DragCallbacks {
  YbMir2Game({
    required this.sceneRenderer,
    GameInputManager? inputManager,
    this.spaceGrid,
  }) : inputManager = inputManager ?? GameInputManager.instance;

  final SceneRenderer sceneRenderer;
  final GameInputManager inputManager;
  final SpaceHashGrid? spaceGrid;
  PerformanceStatCollector? _statCollector;
  final StatLogDumper statLogDumper = StatLogDumper();
  late final InputHud _inputHud;
  double _logicAccumulator = 0;
  static const double _logicStepSeconds = 1.0 / 20.0;
  final Vector2 _eventPosition = Vector2.zero();

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    await world.add(sceneRenderer);
    final effects = sceneRenderer.effectManager;
    if (effects != null) await world.add(effects);
    if (DebugSwitch.instance.enableDebugPanel) {
      _statCollector = PerformanceStatCollector(
        spaceGrid: () => spaceGrid,
        sceneRenderer: () => sceneRenderer,
      );
      inputManager.attachDebugPanel(DebugOverlayPanel(
        collector: _statCollector!,
        playerProvider: () => inputManager.player,
      ));
    }
    _inputHud = InputHud(inputManager);
    camera.viewport.add(_inputHud);
  }

  @override
  void update(double dt) {
    try {
      super.update(dt);
      _logicAccumulator += dt;
      while (_logicAccumulator >= _logicStepSeconds) {
        final watch = DebugSwitch.instance.enableDebugPanel && _statCollector != null
            ? (Stopwatch()..start())
            : null;
        try {
          inputManager.tick();
          inputManager.player?.tick(_logicStepSeconds);
        } catch (error, stackTrace) {
          GameLogger.instance.error('Gameplay tick failed; this tick was skipped', error, stackTrace);
        } finally {
          watch?.stop();
          _logicAccumulator -= _logicStepSeconds;
        }
        if (watch != null) {
          _statCollector!.sample(
            logicTickMs: watch.elapsedMicroseconds / 1000.0,
            renderMs: sceneRenderer.lastRenderMs,
          );
          statLogDumper.tick(_logicStepSeconds, _statCollector!.snapshot);
        }
      }
    } catch (error, stackTrace) {
      GameLogger.instance.error('Flame update failed; waiting for next frame', error, stackTrace);
    }
  }

  @override
  void onTapDown(TapDownEvent event) {
    _eventPosition.setValues(event.canvasPosition.x, event.canvasPosition.y);
    inputManager.onTapDown(_eventPosition);
  }

  @override
  void onTapUp(TapUpEvent event) {
    inputManager.onTapUp();
  }

  @override
  void onTapCancel(TapCancelEvent event) {
    inputManager.onTapUp();
  }

  @override
  void onDragUpdate(DragUpdateEvent event) {
    _eventPosition.setValues(event.canvasEndPosition.x, event.canvasEndPosition.y);
    inputManager.onTapMove(_eventPosition);
  }

  @override
  void onDragEnd(DragEndEvent event) {
    super.onDragEnd(event);
    inputManager.onTapUp();
  }
}
