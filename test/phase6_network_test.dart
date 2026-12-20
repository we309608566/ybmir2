import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';

import 'package:ybmir2/network/game_packet.dart';
import 'package:ybmir2/network/packet_priority.dart';
import 'package:ybmir2/network/packet_queue.dart';
import 'package:ybmir2/network/position_interpolator.dart';

GamePacket packet(int id, PacketPriority priority) => GamePacket(
      packetId: id,
      payload: Uint8List(0),
      receiveTime: DateTime.utc(2026),
      priority: priority,
    );

void main() {
  group('MIR2 legacy codec', () {
    test('6Bit bytes round-trip and DefaultMessage uses little endian', () {
      final raw = Uint8List.fromList(
        List<int>.generate(12, (index) => (index * 17) & 0xff),
      );
      expect(Mir2LegacyCodec.decode6Bit(Mir2LegacyCodec.encode6Bit(raw)), raw);

      final encoded = Mir2LegacyCodec.encodeDefaultMessage(
        packetId: 2001,
        recog: 0x12345678,
        param: 9,
        tag: 8,
        series: 7,
      );
      final decoded = Mir2LegacyCodec.decodeMessage(
        encoded,
        DateTime.utc(2026),
      );
      expect(decoded.packetId, 2001);
      expect(decoded.recog, 0x12345678);
      expect(decoded.param, 9);
      expect(decoded.tag, 8);
      expect(decoded.series, 7);
      expect(decoded.priority, PacketPriority.high);
      expect(decoded.variant, Mir2ProtocolVariant.legacy6Bit);
      expect(Mir2LegacyCodec.detectVariant(encoded), Mir2ProtocolVariant.legacy6Bit);
      expect(Mir2LegacyCodec.detectVariant('not-a-MIR2-frame'), isNull);
    });

    test('frame wrapper uses #sequence...! without changing payload', () {
      expect(Mir2LegacyCodec.frame('abc', sequence: 3), '#3abc!');
    });
  });

  group('PacketQueue', () {
    test('consumes high before normal before low, preserving FIFO', () {
      final queue = PacketQueue(maxLength: 8);
      queue
        ..enqueue(packet(1, PacketPriority.low))
        ..enqueue(packet(2, PacketPriority.normal))
        ..enqueue(packet(3, PacketPriority.high))
        ..enqueue(packet(4, PacketPriority.high));
      expect(queue.takeNext()?.packetId, 3);
      expect(queue.takeNext()?.packetId, 4);
      expect(queue.takeNext()?.packetId, 2);
      expect(queue.takeNext()?.packetId, 1);
    });

    test('bounded overflow evicts oldest low-priority packet', () {
      final queue = PacketQueue(maxLength: 2);
      queue
        ..enqueue(packet(10, PacketPriority.low))
        ..enqueue(packet(11, PacketPriority.low));
      expect(queue.enqueue(packet(12, PacketPriority.high)), isTrue);
      expect(queue.length, 2);
      expect(queue.takeNext()?.packetId, 12);
      expect(queue.takeNext()?.packetId, 11);
    });

    test('does not exceed capacity when no low packet can be evicted', () {
      final queue = PacketQueue(maxLength: 1);
      queue.enqueue(packet(20, PacketPriority.high));
      expect(queue.enqueue(packet(21, PacketPriority.normal)), isFalse);
      expect(queue.length, 1);
      expect(queue.takeNext()?.packetId, 20);
    });
  });

  group('PositionInterpolator', () {
    test('interpolates between the two most recent timestamped samples', () {
      final interpolator = PositionInterpolator();
      final start = DateTime.utc(2026, 1, 1);
      interpolator
        ..addSnapshot(Vector2(0, 0), start)
        ..addSnapshot(Vector2(10, 20), start.add(
          const Duration(milliseconds: 100),
        ));
      final output = Vector2.zero();
      final fallback = interpolator.sampleInto(
        renderTime: start.add(const Duration(milliseconds: 50)),
        output: output,
      );
      expect(fallback, isFalse);
      expect(output.x, closeTo(5, 0.001));
      expect(output.y, closeTo(10, 0.001));
    });

    test('stale snapshots fall back to latest authoritative position', () {
      final interpolator = PositionInterpolator(
        maxSnapshotAge: const Duration(milliseconds: 200),
      );
      final time = DateTime.utc(2026, 1, 1);
      interpolator.addSnapshot(Vector2(8, 9), time);
      final output = Vector2.zero();
      final fallback = interpolator.sampleInto(
        renderTime: time.add(const Duration(seconds: 1)),
        output: output,
      );
      expect(fallback, isTrue);
      expect(output.x, 8);
      expect(output.y, 9);
    });

    test('large snapshot gaps switch to direct authoritative position', () {
      final interpolator = PositionInterpolator();
      final start = DateTime.utc(2026, 1, 1);
      interpolator
        ..addSnapshot(Vector2(1, 2), start)
        ..addSnapshot(Vector2(30, 40), start.add(const Duration(seconds: 2)));
      final output = Vector2.zero();
      final fallback = interpolator.sampleInto(
        renderTime: start.add(const Duration(seconds: 2, milliseconds: 20)),
        output: output,
      );
      expect(fallback, isTrue);
      expect(output.x, 30);
      expect(output.y, 40);
    });

    test('out-of-order snapshots are rejected', () {
      final interpolator = PositionInterpolator();
      final time = DateTime.utc(2026, 1, 1);
      interpolator
        ..addSnapshot(Vector2(1, 1), time)
        ..addSnapshot(Vector2(2, 2), time.add(const Duration(milliseconds: 50)))
        ..addSnapshot(Vector2(99, 99), time);
      expect(interpolator.rejectedOutOfOrder, 1);
    });
  });
}
