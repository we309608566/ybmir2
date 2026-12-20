import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';

import 'package:ybmir2/input/attack_button.dart';
import 'package:ybmir2/input/hot_zone.dart';
import 'package:ybmir2/input/game_input_manager.dart';
import 'package:ybmir2/input/touch_hierarchy.dart';
import 'package:ybmir2/input/virtual_joystick.dart';
import 'package:ybmir2/world/actor_state.dart';
import 'package:ybmir2/world/player_actor.dart';

class _Zone implements HotZone {
  _Zone(this.left, this.right);
  final double left;
  final double right;
  @override
  bool contains(Vector2 pos) => pos.x >= left && pos.x <= right;
}

void main() {
  group('TouchHierarchy', () {
    test('modal and button layers take priority over world', () {
      final hierarchy = TouchHierarchy();
      final world = _Zone(0, 100);
      final button = _Zone(20, 80);
      final modal = _Zone(40, 60);
      hierarchy
        ..add(world, TouchLayer.gameWorld)
        ..add(button, TouchLayer.uiButton)
        ..add(modal, TouchLayer.modalMask);
      expect(hierarchy.hitTestZone(Vector2(50, 0)), same(modal));
      expect(hierarchy.hitTestZone(Vector2(30, 0)), same(button));
      expect(hierarchy.hitTestZone(Vector2(10, 0)), same(world));
      expect(hierarchy.hitTest(Vector2(10, 0)), isFalse);
      expect(hierarchy.hitTest(Vector2(30, 0)), isTrue);
    });
  });

  group('VirtualJoystick', () {
    test('clamps to radius, outputs normalized direction and stops on release', () {
      final joystick = VirtualJoystick(radius: 50);
      joystick.layout(400, 300);
      final player = PlayerActor(actorId: 1, worldPos: Vector2.zero());
      joystick.pointerDown(Vector2(joystick.baseCenter.x + 100, joystick.baseCenter.y));
      joystick.consumeInput(player);
      expect(joystick.output.x, closeTo(1, 0.0001));
      expect(joystick.output.y, 0);
      expect(player.dir.index, 6);
      expect(player.state.isWalk, isTrue);
      joystick.pointerUp();
      joystick.consumeInput(player);
      expect(joystick.output.length, 0);
      expect(player.state.isWalk, isFalse);
    });
  });

  group('AttackButton and input tick', () {
    test('attack overlaps walk, cooldown rejects repeated press, attack expires', () {
      final manager = GameInputManager.instance;
      final player = PlayerActor(actorId: 2, worldPos: Vector2.zero(), attackSpeed: 0.5);
      manager.attach(player);
      manager.layout(800, 400);
      player.state.isWalk = true;
      manager.onTapDown(manager.attackButton.center);
      manager.tick();
      expect(player.state.isAttack, isTrue);
      expect(player.state.isWalk, isTrue);
      expect(player.attackCooldownTimer, 0.5);

      manager.onTapUp();
      manager.onTapDown(manager.attackButton.center);
      manager.tick();
      expect(player.attackCooldownTimer, 0.5);

      player.tick(0.5);
      expect(player.state.isAttack, isFalse);
      expect(player.canAttack(), isTrue);
      manager.onTapUp();
      manager.attach(PlayerActor(actorId: 3, worldPos: Vector2.zero()));
    });
  });
}
