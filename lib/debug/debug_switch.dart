import 'package:flutter/foundation.dart';

/// Global opt-in for diagnostics. Release builds never sample unless explicitly enabled.
class DebugSwitch {
  DebugSwitch._();
  static final DebugSwitch instance = DebugSwitch._();

  bool _enabled = !kReleaseMode;
  bool get enableDebugPanel => _enabled;

  void setEnabled(bool value) {
    _enabled = value && !kReleaseMode;
  }
}
