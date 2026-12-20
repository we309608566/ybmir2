import 'package:vector_math/vector_math_64.dart';

/// A screen-space UI region that can capture a pointer.
abstract interface class HotZone {
  bool contains(Vector2 pos);
}
