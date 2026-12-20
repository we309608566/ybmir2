import 'dart:developer' as developer;
import 'global_game_config.dart';

enum GameLogLevel { info, warning, error }

class GameLogger {
  GameLogger._();
  static void info(String message, {String tag = 'ybmir2'}) =>
      _write(GameLogLevel.info, message, tag: tag);
  static void warn(String message, {String tag = 'ybmir2'}) =>
      _write(GameLogLevel.warning, message, tag: tag);
  static void error(String message, {
    String tag = 'ybmir2',
    Object? exception,
    StackTrace? stackTrace,
  }) {
    _write(GameLogLevel.error, message, tag: tag,
        exception: exception, stackTrace: stackTrace);
  }

  static bool assertCondition(bool condition, String message, {
    String tag = 'assert',
    StackTrace? stackTrace,
  }) {
    if (!condition) {
      error(message, tag: tag, stackTrace: stackTrace ?? StackTrace.current);
    }
    return condition;
  }

  static void _write(GameLogLevel level, String message, {
    required String tag,
    Object? exception,
    StackTrace? stackTrace,
  }) {
    if (!GlobalGameConfig.instance.enableDebugLog &&
        level == GameLogLevel.info) return;
    final prefix = '[${level.name.toUpperCase()}][$tag]';
    final details = exception == null ? '' : ' exception=$exception';
    developer.log(
      '$prefix $message$details',
      name: 'ybmir2',
      level: switch (level) {
        GameLogLevel.info => 800,
        GameLogLevel.warning => 900,
        GameLogLevel.error => 1000,
      },
      error: exception,
      stackTrace: stackTrace,
    );
  }
}
