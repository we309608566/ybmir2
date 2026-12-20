import 'package:flame/events.dart';
import 'package:flame/game.dart' hide Vector2;
import 'package:vector_math/vector_math_64.dart';

import '../input/game_input_manager.dart';
import '../render/scene_renderer.dart';
import '../script/script_event_dispatcher.dart';

/// Flame game host with a fixed-screen HUD and a 20 TPS input/gameplay step.
class YbMir2Game extends FlameGame with TapCallbacks, DragCallbacks {
  YbMir2Game({
    required this.sceneRenderer,
    GameInputManager? inputManager,
    this.scriptEventDispatcher,
  }) : inputManager = inputManager ?? GameInputManager.instance;

  final SceneRenderer sceneRenderer;
  final GameInputManager inputManager;
  final ScriptEventDispatcher? scriptEventDispatcher;
  late final InputHud _inputHud;
  double _logicAccumulator = 0;
  static const double _logicStepSeconds = 1.0 / 20.0;
  final Vector2 _eventPosition = Vector2.zero();

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    await world.add(sceneRenderer);
    _inputHud = InputHud(inputManager);
    camera.viewport.add(_inputHud);
  }

  @override
  void update(double dt) {
    super.update(dt);
    _logicAccumulator += dt;
    while (_logicAccumulator >= _logicStepSeconds) {
      inputManager.tick();
      scriptEventDispatcher?.tick();
      inputManager.player?.tick(_logicStepSeconds);
      _logicAccumulator -= _logicStepSeconds;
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
