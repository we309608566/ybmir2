import 'package:vector_math/vector_math_64.dart';

import 'hot_zone.dart';

enum TouchLayer { modalMask, uiButton, gameWorld }

/// Highest layer wins. A hit never falls through to a lower layer.
class TouchHierarchy {
  final List<HotZone> _modalZones = <HotZone>[];
  final List<HotZone> _buttonZones = <HotZone>[];
  final List<HotZone> _worldZones = <HotZone>[];

  List<HotZone> _zones(TouchLayer layer) {
    switch (layer) {
      case TouchLayer.modalMask: return _modalZones;
      case TouchLayer.uiButton: return _buttonZones;
      case TouchLayer.gameWorld: return _worldZones;
    }
  }

  void add(HotZone zone, TouchLayer layer) => _zones(layer).add(zone);
  void remove(HotZone zone, TouchLayer layer) => _zones(layer).remove(zone);
  void clearLayer(TouchLayer layer) => _zones(layer).clear();

  /// Returns true if any UI layer captures the point. Modal masks and buttons
  /// are UI; the world layer is only a reserved hit target in this phase.
  bool hitTest(Vector2 touchPos) => hitTestUiZone(touchPos) != null;

  HotZone? hitTestUiZone(Vector2 touchPos) {
    for (final zone in _modalZones) {
      if (zone.contains(touchPos)) return zone;
    }
    for (final zone in _buttonZones) {
      if (zone.contains(touchPos)) return zone;
    }
    return null;
  }

  HotZone? hitTestZone(Vector2 touchPos) {
    for (final zone in _modalZones) {
      if (zone.contains(touchPos)) return zone;
    }
    for (final zone in _buttonZones) {
      if (zone.contains(touchPos)) return zone;
    }
    for (final zone in _worldZones) {
      if (zone.contains(touchPos)) return zone;
    }
    return null;
  }

  bool isUiZone(HotZone? zone) =>
      zone != null && (_modalZones.contains(zone) || _buttonZones.contains(zone));
}
