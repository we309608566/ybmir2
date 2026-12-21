import 'dart:async';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';

import 'app.dart';
import 'debug/build_config.dart';
import 'manager/game_logger.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  BuildConfig.instance.initialize();

  FlutterError.onError = (FlutterErrorDetails details) {
    FlutterError.presentError(details);
    GameLogger.instance.error(
      'Flutter framework exception',
      details.exception,
      details.stack,
    );
  };

  ui.PlatformDispatcher.instance.onError = (Object error, StackTrace stack) {
    GameLogger.instance.error('Uncaught platform exception', error, stack);
    return true;
  };

  runZonedGuarded(
    () => runApp(const YbMir2App()),
    (Object error, StackTrace stack) {
      GameLogger.instance.error('Uncaught asynchronous application exception',
          error, stack);
    },
  );
}
