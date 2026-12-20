import 'package:flutter_test/flutter_test.dart';
import 'package:vector_math/vector_math_64.dart';

import 'package:ybmir2/world/actor.dart';
import 'package:ybmir2/world/actor_state.dart';
import 'package:ybmir2/world/player_actor.dart';
import 'package:ybmir2/world/space_hash_grid.dart';

class _TestActor extends Actor {
  _TestActor(int id, Vector2 position) : super(actorId: id, worldPos: position);
}

void main() {
  group('ActorState', () {
    test('states overlap and animation priority is deterministic', () {
      final state = ActorState();
      state.setActive(ActorStatus.walk, true, duration: 2);
      state.setActive(ActorStatus.hurt, true, duration: 1);
      state.setActive(ActorStatus.attack, true, duration: 0.5);
      expect(state.isWalk, isTrue);
      expect(state.isHurt, isTrue);
      expect(state.isAttack, isTrue);
      expect(state.animationPriority, ActorStatus.attack);
      state.tick(0.6);
      expect(state.isAttack, isFalse);
      expect(state.attackTimer, 0);
      expect(state.hurtTimer, closeTo(0.4, 0.0001));
      expect(state.animationPriority, ActorStatus.hurt);
    });
  });

  group('Actor', () {
    test('maps all eight compass vectors to fixed legacy order', () {
      final actor = _TestActor(1, Vector2.zero());
      final vectors = <Vector2>[
        Vector2(0, 1), Vector2(-1, 1), Vector2(-1, 0), Vector2(-1, -1),
        Vector2(0, -1), Vector2(1, -1), Vector2(1, 0), Vector2(1, 1),
      ];
      for (var i = 0; i < vectors.length; i++) {
        actor.setDirectionByVector(vectors[i]);
        expect(actor.dir, Dir8.values[i]);
      }
    });

    test('cooldown uses seconds and dead actors cannot attack', () {
      final actor = _TestActor(2, Vector2.zero());
      expect(actor.canAttack(), isTrue);
      actor.startAttackCooldown();
      expect(actor.canAttack(), isFalse);
      actor.tick(0.8);
      expect(actor.canAttack(), isTrue);
      actor.state.isDead = true;
      expect(actor.canAttack(), isFalse);
    });

    test('player movement speeds are instance scoped', () {
      final a = PlayerActor(actorId: 1, worldPos: Vector2.zero());
      final b = PlayerActor(actorId: 2, worldPos: Vector2.zero());
      a.setMovementSpeeds(moveSpeed: 120, attackSpeed: 0.4);
      expect(a.moveSpeed, 120);
      expect(b.moveSpeed, 60);
      expect(a.attackSpeed, 0.4);
      expect(b.attackSpeed, 0.8);
    });
  });

  group('SpaceHashGrid', () {
    test('inserts, moves, removes and filters by circular radius', () {
      final grid = SpaceHashGrid();
      final near = _TestActor(1, Vector2(10, 10));
      final far = _TestActor(2, Vector2(900, 900));
      grid.insertActor(near);
      grid.insertActor(far);
      expect(grid.getNearby(Vector2(0, 0), 20), contains(near));
      expect(grid.getNearby(Vector2(0, 0), 20), isNot(contains(far)));
      near.worldPos.setValues(300, 300);
      grid.updateActorPosition(near);
      expect(grid.getNearby(Vector2(0, 0), 20), isNot(contains(near)));
      grid.removeActor(far);
      expect(grid.actorCount, 1);
      grid.clear();
      expect(grid.actorCount, 0);
    });

    test('marks actors beyond 800px for low-frequency updates', () {
      final grid = SpaceHashGrid();
      final near = _TestActor(1, Vector2(100, 100));
      final distant = _TestActor(2, Vector2(850, 100));
      grid.insertActor(near);
      grid.insertActor(distant);
      grid.getNearby(Vector2(0, 100), 900);
      expect(near.lowFreqUpdate, isFalse);
      expect(distant.lowFreqUpdate, isTrue);
    });
  });
}
