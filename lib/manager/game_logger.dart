import 'dart:developer' as developer;

typedef LocalLogWriter = Future<void> Function(String line);

class GameLogger {
  GameLogger._();
  static final GameLogger instance = GameLogger._();
  LocalLogWriter? _localWriter;
  bool _detailedLogging = true;

  void setLocalLogWriter(LocalLogWriter? writer) => _localWriter = writer;
  void setDetailedLogging(bool enabled) => _detailedLogging = enabled;

  void info(String message) {
    if (_detailedLogging) _write('INFO', message);
  }

  void warn(String message) => _write('WARN', message);

  void error(String message, [Object? error, StackTrace? stackTrace]) =>
      _write('ERROR', error == null ? message : '$message | $error', stackTrace);

  bool assertCondition(bool condition, String message,
      {Object? error, StackTrace? stackTrace}) {
    if (condition) return true;
    final trace = stackTrace ?? StackTrace.current;
    _write('ASSERT',
        '$message | ${error?.toString() ?? 'assertion failed'}\n$trace', trace);
    return false;
  }

  void _write(String level, String message, [StackTrace? stackTrace]) {
    final line = '[ybmir2][$level] $message';
    developer.log(line, name: 'ybmir2', stackTrace: stackTrace);
    final writer = _localWriter;
    if (writer != null) {
      writer(line).catchError((Object e, StackTrace st) {
        developer.log('Local log writer failed: $e',
            name: 'ybmir2', stackTrace: st);
      });
    }
  }
}
