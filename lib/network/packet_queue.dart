import 'dart:collection';

import 'game_packet.dart';
import 'packet_priority.dart';

/// Bounded FIFO queues with strict high -> normal -> low consumption order.
class PacketQueue {
  PacketQueue({this.maxLength = 2048}) {
    if (maxLength <= 0) {
      throw ArgumentError.value(maxLength, 'maxLength');
    }
  }

  final int maxLength;
  final Queue<GamePacket> _high = Queue<GamePacket>();
  final Queue<GamePacket> _normal = Queue<GamePacket>();
  final Queue<GamePacket> _low = Queue<GamePacket>();

  int get length => _high.length + _normal.length + _low.length;
  bool get isEmpty => length == 0;

  /// Returns false only when the incoming packet must be rejected.
  /// Overflow first evicts the oldest low-priority packet. If none exists,
  /// normal is evicted for a high-priority arrival; the queue never grows.
  bool enqueue(GamePacket packet) {
    if (length >= maxLength) {
      if (_low.isNotEmpty) {
        _low.removeFirst();
      } else if (packet.priority == PacketPriority.high &&
          _normal.isNotEmpty) {
        _normal.removeFirst();
      } else {
        return false;
      }
    }
    switch (packet.priority) {
      case PacketPriority.high:
        _high.addLast(packet);
        break;
      case PacketPriority.normal:
        _normal.addLast(packet);
        break;
      case PacketPriority.low:
        _low.addLast(packet);
        break;
    }
    return true;
  }

  GamePacket? takeNext() {
    if (_high.isNotEmpty) return _high.removeFirst();
    if (_normal.isNotEmpty) return _normal.removeFirst();
    if (_low.isNotEmpty) return _low.removeFirst();
    return null;
  }

  void clear() {
    _high.clear();
    _normal.clear();
    _low.clear();
  }
}
