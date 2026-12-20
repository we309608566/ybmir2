import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:isolate';
import 'dart:typed_data';

import 'game_packet.dart';

typedef PacketCallback = void Function(GamePacket packet);
typedef NetworkStateCallback = void Function(String state);
typedef NetworkWarningCallback = void Function(String message);
typedef ControlFrameCallback = void Function(String control);

/// Owns TCP, framing and wire decoding in a dedicated isolate. It never imports
/// or mutates Actor, World, Flame, or UI objects.
class NetIsolateWorker {
  NetIsolateWorker._(this._receivePort, this._isolate);

  final ReceivePort _receivePort;
  final Isolate _isolate;
  SendPort? _commandPort;
  PacketCallback? onPacket;
  NetworkStateCallback? onState;
  NetworkWarningCallback? onWarning;
  ControlFrameCallback? onControl;

  static Future<NetIsolateWorker> start({
    PacketCallback? onPacket,
    NetworkStateCallback? onState,
    NetworkWarningCallback? onWarning,
    ControlFrameCallback? onControl,
  }) async {
    final receivePort = ReceivePort();
    final ready = Completer<SendPort>();
    late final Isolate isolate;
    final worker = NetIsolateWorker._(receivePort, Isolate.current);
    worker.onPacket = onPacket;
    worker.onState = onState;
    worker.onWarning = onWarning;
    worker.onControl = onControl;
    receivePort.listen((dynamic message) {
      if (message is SendPort) {
        if (!ready.isCompleted) ready.complete(message);
        return;
      }
      if (message is! Map) return;
      final type = message['type'];
      try {
        if (type == 'packet') {
          worker.onPacket?.call(
            GamePacket.fromMessage(Map<Object?, Object?>.from(message)),
          );
        } else if (type == 'state') {
          worker.onState?.call(message['value'] as String? ?? 'unknown');
        } else if (type == 'warning') {
          worker.onWarning?.call(message['value'] as String? ?? 'network warning');
        } else if (type == 'control') {
          worker.onControl?.call(message['value'] as String? ?? '');
        }
      } catch (error) {
        worker.onWarning?.call('Network event dispatch failed: $error');
      }
    });
    isolate = await Isolate.spawn<SendPort>(_networkIsolateMain, receivePort.sendPort);
    final commandPort = await ready.future.timeout(const Duration(seconds: 5));
    worker._commandPort = commandPort;
    return NetIsolateWorker._attach(receivePort, isolate, worker);
  }

  NetIsolateWorker._attach(
    ReceivePort receivePort,
    Isolate isolate,
    NetIsolateWorker source,
  ) : this._(receivePort, isolate) {
    _commandPort = source._commandPort;
    onPacket = source.onPacket;
    onState = source.onState;
    onWarning = source.onWarning;
    onControl = source.onControl;
  }

  void connect(String host, int port, {bool autoReconnect = true}) {
    if (host.trim().isEmpty || port < 1 || port > 65535) {
      throw ArgumentError('A valid host and TCP port are required');
    }
    _commandPort?.send(<String, Object>{
      'command': 'connect',
      'host': host,
      'port': port,
      'autoReconnect': autoReconnect,
    });
  }

  /// [encodedPayload] is the legacy encoded message/raw command, without #..!.
  void sendProtocolText(String encodedPayload) {
    _commandPort?.send(<String, Object>{
      'command': 'send',
      'payload': encodedPayload,
    });
  }

  void disconnect() {
    _commandPort?.send(<String, Object>{'command': 'disconnect'});
  }

  void dispose() {
    _commandPort?.send(<String, Object>{'command': 'dispose'});
    _receivePort.close();
    _isolate.kill(priority: Isolate.immediate);
  }
}

void _networkIsolateMain(SendPort mainPort) {
  final commands = ReceivePort();
  mainPort.send(commands.sendPort);
  Socket? socket;
  String host = '';
  int port = 0;
  bool autoReconnect = true;
  bool disposed = false;
  bool connecting = false;
  int retryAttempt = 0;
  int sendSequence = 1;
  final input = <int>[];
  Timer? reconnectTimer;

  void emitState(String state) =>
      mainPort.send(<String, Object>{'type': 'state', 'value': state});
  void warn(String message) =>
      mainPort.send(<String, Object>{'type': 'warning', 'value': message});

  void scheduleReconnect() {
    if (disposed || !autoReconnect || reconnectTimer != null) return;
    final seconds = (1 << retryAttempt.clamp(0, 5)).clamp(1, 30);
    retryAttempt = (retryAttempt + 1).clamp(0, 5);
    emitState('disconnected');
    reconnectTimer = Timer(Duration(seconds: seconds), () {
      reconnectTimer = null;
      _connect();
    });
  }

  Future<void> _connect() async {
    if (disposed || connecting || socket != null || host.isEmpty || port == 0) return;
    connecting = true;
    emitState('connecting');
    try {
      final connected = await Socket.connect(
        host,
        port,
        timeout: const Duration(seconds: 10),
      );
      if (disposed) {
        connected.destroy();
        return;
      }
      socket = connected;
      retryAttempt = 0;
      input.clear();
      emitState('connected');
      connected.listen(
        _consume,
        onError: (Object error, StackTrace stack) {
          warn('TCP receive error: $error');
          _dropSocket();
        },
        onDone: _dropSocket,
        cancelOnError: true,
      );
    } catch (error) {
      warn('TCP connect failed: $error');
      scheduleReconnect();
    } finally {
      connecting = false;
    }
  }

  void sendText(String payload) {
    final current = socket;
    if (current == null) {
      warn('Send rejected: socket is not connected');
      return;
    }
    try {
      current.write(Mir2LegacyCodec.frame(payload, sequence: sendSequence));
      sendSequence++;
      if (sendSequence > 9) sendSequence = 1;
    } catch (error) {
      warn('TCP send failed: $error');
      _dropSocket();
    }
  }

  void _dropSocket() {
    final old = socket;
    socket = null;
    input.clear();
    old?.destroy();
    if (!disposed) scheduleReconnect();
  }

  void _consume(List<int> bytes) {
    for (final byte in bytes) {
      if (byte == 0x2a) {
        socket?.add(const <int>[0x2a]);
      } else {
        input.add(byte);
      }
    }
    if (input.length > 64 * 1024) {
      warn('Protocol receive buffer exceeded 64 KiB; dropping connection');
      _dropSocket();
      return;
    }

    while (input.isNotEmpty) {
      final start = input.indexOf(0x23); // '#'
      if (start < 0) {
        if (input.length > 1) input.removeRange(0, input.length - 1);
        return;
      }
      if (start > 0) input.removeRange(0, start);
      final end = input.indexOf(0x21, 1); // '!'
      if (end < 0) return;
      final frameBytes = input.sublist(1, end);
      input.removeRange(0, end + 1);
      if (frameBytes.isEmpty) continue;

      final frameText = String.fromCharCodes(frameBytes);
      if (frameText.startsWith('+')) {
        mainPort.send(<String, Object>{
          'type': 'control',
          'value': frameText,
        });
        continue;
      }

      try {
        final packet = Mir2LegacyCodec.decodeMessage(
          frameText,
          DateTime.now(),
        );
        mainPort.send(<String, Object>{
          'type': 'packet',
          ...packet.toMessage(),
        });
      } on FormatException catch (error) {
        warn('Unrecognized or malformed MIR2 protocol frame; not decoded: $error');
      } catch (error) {
        warn('Packet decode warning; connection kept alive: $error');
      }
    }
  }

  commands.listen((dynamic command) {
    if (command is! Map) return;
    switch (command['command']) {
      case 'connect':
        host = command['host'] as String;
        port = command['port'] as int;
        autoReconnect = command['autoReconnect'] as bool? ?? true;
        disposed = false;
        reconnectTimer?.cancel();
        reconnectTimer = null;
        _connect();
      case 'send':
        sendText(command['payload'] as String);
      case 'disconnect':
        autoReconnect = false;
        reconnectTimer?.cancel();
        reconnectTimer = null;
        _dropSocket();
        emitState('disconnected');
      case 'dispose':
        disposed = true;
        autoReconnect = false;
        reconnectTimer?.cancel();
        socket?.destroy();
        socket = null;
        commands.close();
    }
  });
}
