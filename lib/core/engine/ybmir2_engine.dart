import '../render/renderer.dart';
import 'game_state.dart';
class YbMir2Engine {
  YbMir2Engine(this.state, this.renderer);
  final GameState state;
  final Renderer renderer;
  void initialize() { state.initialized = true; }
  void tick(double dt) { state.tick(dt); renderer.tick(dt); }
  void dispose() { renderer.dispose(); }
}
