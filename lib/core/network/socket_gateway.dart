import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

enum GatewayState { disconnected, connecting, connected, closing }

typedef GatewayBytesHandler = void Function(Uint8List bytes);
typedef GatewayStateHandler = void Function(GatewayState state);
typedef GatewayErrorHandler = void Function(Object error, StackTrace stackTrace);

/// Raw TCP transport only. Packet framing, byte order, message IDs and
/// 6-bit encoding belong to the separately verified Delphi protocol codec.
/// TODO_SOURCE_VERIFY: original gateway handshake and packet framing.
class SocketGateway {
  SocketGateway({
    this.onBytes,
    this.onStateChanged,
    this.onError,
  });

  final GatewayBytesHandler? onBytes;
  final GatewayStateHandler? onStateChanged;
  final GatewayErrorHandler? onError;

  Socket? _socket;
  StreamSubscription<Uint8List>? _subscription;
  GatewayState _state = GatewayState.disconnected;

  GatewayState get state => _state;
  bool get isConnected => _state == GatewayState.connected;

  void _setState(GatewayState next) {
    _state = next;
    onStateChanged?.call(next);
  }

  Future<void> connect(
    String host,
    int port, {
    Duration timeout = const Duration(seconds: 10),
  }) async {
    if (_state == GatewayState.connected ||
        _state == GatewayState.connecting) {
      throw StateError('Gateway is already connected or connecting.');
    }
    if (host.trim().isEmpty || port < 1 || port > 65535) {
      throw ArgumentError('Invalid gateway endpoint.');
    }

    _setState(GatewayState.connecting);
    try {
      final socket = await Socket.connect(host, port, timeout: timeout);
      _socket = socket;
      _subscription = socket.listen(
        (data) => onBytes?.call(Uint8List.fromList(data)),
        onError: (Object error, StackTrace stackTrace) {
          onError?.call(error, stackTrace);
          unawaited(disconnect());
        },
        onDone: () => unawaited(disconnect()),
        cancelOnError: true,
      );
      _setState(GatewayState.connected);
    } catch (error, stackTrace) {
      _setState(GatewayState.disconnected);
      onError?.call(error, stackTrace);
      rethrow;
    }
  }

  void send(Uint8List packet) {
    final socket = _socket;
    if (_state != GatewayState.connected || socket == null) {
      throw StateError('Gateway is not connected.');
    }
    socket.add(packet);
  }

  Future<void> disconnect() async {
    if (_state == GatewayState.disconnected) return;
    _setState(GatewayState.closing);
    final subscription = _subscription;
    final socket = _socket;
    _subscription = null;
    _socket = null;
    await subscription?.cancel();
    await socket?.close();
    _setState(GatewayState.disconnected);
  }
}
