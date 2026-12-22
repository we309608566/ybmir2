import 'dart:io';
import 'dart:typed_data';
import 'packet_codec.dart';
class GateClient {
  Socket? _socket;
  final List<int> _pending = [];
  final Map<int, void Function(Uint8List)> _router = {};
  void initializePlaceholder() {}
  void setupMessageRouter(Map<int, void Function(Uint8List)> handlers) => _router.addAll(handlers);
  Future<void> connect(String host, int port) async { _socket = await Socket.connect(host, port); _socket!.listen(_onSocketData, onDone: _onClosed, onError: _onError); }
  void _onSocketData(Uint8List data) { _pending.addAll(data); if (_pending.length >= PacketCodec.bodyOffset) { final packet = Uint8List.fromList(_pending); final id = PacketCodec.msgIdOf(packet); if (id != null) _router[id]?.call(PacketCodec.bodyOf(packet)); _pending.clear(); } }
  void send(int messageId, Uint8List body) => _socket?.add(PacketCodec.encode(messageId, body));
  void tick() {}
  void _onClosed() { _socket = null; }
  void _onError(Object error) { _socket = null; }
  Future<void> dispose() async { await _socket?.close(); _socket = null; _pending.clear(); }
}
