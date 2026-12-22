class GameState {
  bool initialized = false;
  double elapsedSeconds = 0;
  void tick(double dt) { if (dt > 0) elapsedSeconds += dt; }
}
