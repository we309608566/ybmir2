import 'dart:async';
import 'dart:collection';
import '../manager/game_logger.dart';
import '../network/game_packet.dart';
import 'lua_bridge.dart';

class ScriptEvent {
  const ScriptEvent({
    required this.scriptName,
    required this.functionName,
    required this.serverProtocolVersion,
    this.arguments = const <Object?>[],
  });
  final String scriptName;
  final String functionName;
  final int serverProtocolVersion;
  final List<Object?> arguments;
}

/// The exact script-event packet ID/layout is server-variant-specific.
/// Supply a decoder based on verified Delphi/server source; no packet ID is guessed.
typedef ScriptEventPacketDecoder = ScriptEvent? Function(GamePacket packet);

class ScriptEventDispatcher {
  ScriptEventDispatcher({
    LuaBridge? bridge,
    GameLogger? logger,
    this.maxEventsPerTick = 16,
    this.callbackTimeout = const Duration(milliseconds: 50),
  })  : _bridge = bridge ?? LuaBridge.instance,
        _logger = logger ?? GameLogger.instance;

  final LuaBridge _bridge;
  final GameLogger _logger;
  final Queue<ScriptEvent> _queue = Queue<ScriptEvent>();
  final int maxEventsPerTick;
  final Duration callbackTimeout;
  ScriptEventPacketDecoder? packetDecoder;

  int get pendingCount => _queue.length;

  void enqueueFromServer(GamePacket packet) {
    final decoder = packetDecoder;
    if (decoder == null) return;
    try {
      final event = decoder(packet);
      if (event == null) return;
      if (_queue.length >= 256) {
        _logger.warn('Script event queue full; server event dropped');
        return;
      }
      _queue.addLast(event);
    } catch (error, stackTrace) {
      _logger.error('Server script event decode failed', error, stackTrace);
    }
  }

  /// Invoked by the fixed 20TPS game tick. Never waits for Lua execution.
  void tick() {
    var count = 0;
    while (_queue.isNotEmpty && count < maxEventsPerTick) {
      final event = _queue.removeFirst();
      count++;
      _dispatch(event);
    }
  }

  Future<void> _dispatch(ScriptEvent event) async {
    final stopwatch = Stopwatch()..start();
    var ok = false;
    try {
      final loaded = await _bridge.runScript(event.scriptName).timeout(callbackTimeout);
      if (!loaded) {
        _logger.error('Client Lua script could not be loaded: ' + event.scriptName);
        return;
      }
      if (event.serverProtocolVersion != _bridge.loadedProtocolVersion) {
        _logger.warn(
          'Lua protocol mismatch: server=' +
              event.serverProtocolVersion.toString() +
              ', client=' +
              _bridge.loadedProtocolVersion.toString() +
              '; callback rejected',
        );
        return;
      }
      ok = await _bridge.callScriptFunc(
        event.scriptName,
        event.functionName,
        arguments: event.arguments,
      ).timeout(callbackTimeout);
    } on TimeoutException {
      _logger.warn('Lua callback timeout: ' + event.scriptName + '.' + event.functionName);
    } catch (error, stackTrace) {
      _logger.error('Lua callback dispatch failed', error, stackTrace);
    } finally {
      stopwatch.stop();
    }
    if (!ok || stopwatch.elapsed > callbackTimeout) {
      _logger.warn(
        'Lua callback ' + event.scriptName + '.' + event.functionName +
        ' failed or exceeded ' + callbackTimeout.inMilliseconds.toString() + 'ms',
      );
    }
  }

  void clear() => _queue.clear();
}
