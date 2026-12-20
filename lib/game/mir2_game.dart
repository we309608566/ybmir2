import 'package:flame/game.dart';

import '../render/scene_renderer.dart';

/// Flame game host. CameraComponent, viewport, lifecycle and world transforms
/// remain owned by Flame; rendering is delegated to SceneRenderer.
class YbMir2Game extends FlameGame {
  YbMir2Game({required this.sceneRenderer});

  final SceneRenderer sceneRenderer;

  @override
  Future<void> onLoad() async {
    await super.onLoad();
    await world.add(sceneRenderer);
  }
}
