import 'package:flutter/services.dart';

typedef HostEventHandler = void Function(String event);

class NativeBridge {
  NativeBridge._();

  static const MethodChannel _channel = MethodChannel('ybmir2/native');
  static HostEventHandler? onHostEvent;
  static bool _initialized = false;

  static Future<void> initialize({HostEventHandler? onEvent}) async {
    onHostEvent = onEvent;
    if (_initialized) return;
    _channel.setMethodCallHandler((call) async {
      if (call.method == 'hostLifecycle') {
        final args = call.arguments;
        final state = args is Map ? args['state']?.toString() ?? 'unknown' : 'unknown';
        onHostEvent?.call('Android lifecycle: $state');
        return true;
      }
      return null;
    });
    _initialized = true;
  }

  static Future<Map<Object?, Object?>?> ping() async {
    final result = await _channel.invokeMapMethod<Object?, Object?>('hostPing');
    return result;
  }

  static Future<void> writeLog(String line) async {
    try {
      await _channel.invokeMethod<bool>('writeLog', {'line': line});
    } on PlatformException {
      // Native logging is diagnostic only; Dart logging remains authoritative.
    }
  }
}
