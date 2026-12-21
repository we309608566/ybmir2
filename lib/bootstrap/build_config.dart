import 'package:flutter/foundation.dart';

import '../debug/debug_switch.dart';
import '../manager/game_logger.dart';

/// Centralized build-mode policy. Runtime switches never turn Release diagnostics on.
class BuildConfig {
  BuildConfig._();
  static final BuildConfig instance = BuildConfig._();

  bool get isDebug => kDebugMode;
  bool get isProfile => kProfileMode;
  bool get isRelease => kReleaseMode;

  bool get debugPanelEnabled => !kReleaseMode && DebugSwitch.instance.enableDebugPanel;
  bool get detailedLoggingEnabled => kDebugMode;
  bool get performanceSamplingEnabled => !kReleaseMode && DebugSwitch.instance.enableDebugPanel;
  bool get assertionsEnabled => kDebugMode;
  bool get aotExpected => kReleaseMode;

  void initialize() {
    DebugSwitch.instance.setEnabled(!kReleaseMode);
    GameLogger.instance.setDetailedLogging(detailedLoggingEnabled);
    GameLogger.instance.info(
      'BuildConfig mode=${kReleaseMode ? 'release' : kProfileMode ? 'profile' : 'debug'} '
      'debugPanel=$debugPanelEnabled performanceSampling=$performanceSamplingEnabled '
      'assertions=$assertionsEnabled aotExpected=$aotExpected',
    );
  }
}
