import 'dart:typed_data';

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

  static Future<Uint8List> encodeWindowsAnsi(
    String text, {
    required String codePage,
  }) async {
    final bytes = await _channel.invokeMethod<Uint8List>(
      'encodeWindowsAnsi',
      {'text': text, 'codePage': codePage},
    );
    if (bytes == null) {
      throw PlatformException(
        code: 'ANSI_CODEC_EMPTY',
        message: 'Native ANSI encoder returned no bytes.',
      );
    }
    return bytes;
  }

  static Future<String> decodeWindowsAnsi(
    Uint8List bytes, {
    required String codePage,
  }) async {
    final decoded = await _channel.invokeMethod<String>(
      'decodeWindowsAnsi',
      {'bytes': bytes, 'codePage': codePage},
    );
    if (decoded == null) {
      throw PlatformException(
        code: 'ANSI_CODEC_EMPTY',
        message: 'Native ANSI decoder returned no text.',
      );
    }
    return decoded;
  }

  static Future<void> writeLog(String line) async {
    try {
      await _channel.invokeMethod<bool>('writeLog', {'line': line});
    } on PlatformException {
      // Native logging is diagnostic only; Dart logging remains authoritative.
    }
  }
}
