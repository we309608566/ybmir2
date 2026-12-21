import 'dart:typed_data';
import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';
import 'package:ybmir2/map/map_collision_checker.dart';
import 'package:ybmir2/map/map_data_loader.dart';
import 'package:ybmir2/combat/attack_timeline.dart';
import 'package:ybmir2/world/actor.dart';

class _TestActor extends Actor { _TestActor() : super(actorId: 1, worldPos: Vector2.zero()); }

void main() {
  test('Delphi MAP header and column-major cells parse to row-major O(1) tables', () {
    final bytes = Uint8List(52 + 4 * 12);
    final d = ByteData.sublistView(bytes);
    d.setUint16(0, 2, Endian.little); d.setUint16(2, 2, Endian.little);
    bytes[4] = 4; bytes.setRange(5, 9, 'Test'.codeUnits);
    d.setUint16(52 + (1 * 2 + 0) * 12, 0x8000, Endian.little);
    bytes[52 + (0 * 2 + 1) * 12 + 6] = 0x81;
    final map = MapDataLoader.parseBytesForTesting(bytes)!;
    expect(map.title, 'Test'); expect(map.width, 2);
    expect(map.tiles[1].blocked, isTrue); expect(map.tiles[2].hasDoor, isTrue);
    expect(map.canWalkCell(1, 0), isFalse); expect(map.canWalkCell(0, 1), isFalse);
  });

  test('known 14 and 20 byte MAP cell variants are recognized', () {
    final map14 = Uint8List(52 + 4 * 14);
    final d14 = ByteData.sublistView(map14);
    d14.setUint16(0, 2, Endian.little); d14.setUint16(2, 2, Endian.little);
    expect(MapDataLoader.parseBytesForTesting(map14)!.cellStride, 14);
    final map20 = Uint8List(52 + 4 * 20);
    final d20 = ByteData.sublistView(map20);
    d20.setUint16(0, 2, Endian.little); d20.setUint16(2, 2, Endian.little);
    expect(MapDataLoader.parseBytesForTesting(map20)!.cellStride, 20);
  });

  test('unknown MAP cell-size variant is rejected', () {
    final bytes = Uint8List(52 + 4 * 13);
    final data = ByteData.sublistView(bytes);
    data.setUint16(0, 2, Endian.little); data.setUint16(2, 2, Endian.little);
    expect(MapDataLoader.parseBytesForTesting(bytes), isNull);
  });

  test('64px collision checker uses direct cell lookup and rejects out of bounds', () {
    final bytes = Uint8List(52 + 4 * 12);
    final d = ByteData.sublistView(bytes);
    d.setUint16(0, 2, Endian.little); d.setUint16(2, 2, Endian.little);
    d.setUint16(52 + (1 * 2) * 12, 0x8000, Endian.little);
    final map = MapDataLoader.parseBytesForTesting(bytes)!;
    final checker = MapCollisionChecker(mapData: map);
    expect(checker.canWalkAt(Vector2(10, 10)), isTrue);
    expect(checker.canWalkAt(Vector2(70, 10)), isFalse);
    expect(checker.canWalkAt(Vector2(-1, 0)), isFalse);
  });

  test('Delphi attack timings and same-actor interruption', () {
    final actor = _TestActor();
    final frames = <int>[];
    final timeline = AttackTimeline(onFrame: (_, frame) => frames.add(frame));
    expect(timeline.start(actor, AttackActionKind.normal), isTrue);
    timeline.tick(0.085); expect(frames.last, 201);
    expect(timeline.start(actor, AttackActionKind.strong, interruptExisting: true), isTrue);
    expect(timeline.generation, 2); expect(frames.last, 328);
    expect(AttackTimeline.timings[AttackActionKind.strong]!.totalSeconds, closeTo(0.56, 0.0001));
    timeline.cancel(); expect(actor.state.isAttack, isFalse);
  });

  test('impact/effect callbacks fire only when explicitly configured', () {
    final actor = _TestActor(); var impact = 0, effect = 0;
    final timeline = AttackTimeline(
      config: const AttackTimelineConfig(impactFrameIndex: 2, effectFrameIndex: 3),
      onImpact: (_) => impact++, onEffectTrigger: (_) => effect++,
    );
    expect(timeline.start(actor, AttackActionKind.normal), isTrue);
    timeline.tick(0.26); expect(impact, 1); expect(effect, 1);
  });
}
