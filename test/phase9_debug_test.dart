import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';

import 'package:ybmir2/debug/debug_overlay_panel.dart';
import 'package:ybmir2/debug/debug_switch.dart';
import 'package:ybmir2/debug/performance_stat_collector.dart';
import 'package:ybmir2/world/player_actor.dart';
import 'package:ybmir2/world/space_hash_grid.dart';

void main() {
  test('debug switch is explicit and panel only opens when enabled', () {
    final previous = DebugSwitch.instance.enableDebugPanel;
    DebugSwitch.instance.setEnabled(false);
    final grid = SpaceHashGrid();
    final collector = PerformanceStatCollector(
      spaceGrid: () => grid,
      sceneRenderer: () => null,
    );
    final player = PlayerActor(actorId: 1, worldPos: Vector2.zero(), isLocalPlayer: true);
    final panel = DebugOverlayPanel(
      collector: collector,
      playerProvider: () => player,
    );
    panel.open();
    expect(panel.visible, isFalse);
    DebugSwitch.instance.setEnabled(true);
    panel.open();
    expect(panel.visible, isTrue);
    DebugSwitch.instance.setEnabled(previous);
  });

  test('debug sliders only modify the local player instance', () {
    final previous = DebugSwitch.instance.enableDebugPanel;
    DebugSwitch.instance.setEnabled(true);
    final local = PlayerActor(actorId: 1, worldPos: Vector2.zero(), isLocalPlayer: true);
    final remote = PlayerActor(actorId: 2, worldPos: Vector2.zero());
    final grid = SpaceHashGrid();
    final collector = PerformanceStatCollector(
      spaceGrid: () => grid,
      sceneRenderer: () => null,
    );
    final panel = DebugOverlayPanel(
      collector: collector,
      playerProvider: () => local,
    );
    panel.layout(320, 640);
    panel.open();
    panel.pointerDown(Vector2(292, 214));
    panel.pointerUp();
    expect(local.moveSpeed, closeTo(240, 0.001));
    expect(remote.moveSpeed, 60);
    panel.pointerDown(Vector2(292, 258));
    panel.pointerUp();
    expect(local.attackSpeed, closeTo(3.0, 0.001));
    expect(remote.attackSpeed, 0.8);
    DebugSwitch.instance.setEnabled(previous);
  });

  test('collector reports actor and low frequency counts', () {
    final grid = SpaceHashGrid();
    final actor = PlayerActor(
      actorId: 10,
      worldPos: Vector2(1000, 0),
    );
    grid.insertActor(actor);
    actor.lowFreqUpdate = true;
    final collector = PerformanceStatCollector(
      spaceGrid: () => grid,
      sceneRenderer: () => null,
    );
    collector.sample(logicTickMs: 3, renderMs: 4);
    expect(collector.snapshot.actorCount, 1);
    expect(collector.snapshot.lowFrequencyActorCount, 1);
    expect(collector.snapshot.logicTickMs, 3);
  });
}
