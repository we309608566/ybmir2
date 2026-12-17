package com.mir2.android.engine;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class Mir2CombatWorldTest {
    @Test public void decodesPackedServerSubAbilityBytesWithoutSignExtension() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertFalse(world.player().subAbilityKnown);
        world.applyServerSubAbility(0x1fe, 0xABCD, 0x8765, 0xFEDC);
        Mir2CombatWorld.PlayerState state = world.player();
        assertTrue(state.subAbilityKnown);
        assertEquals(0xfe, state.antiMagic);
        assertEquals(0xcd, state.hitPoint);
        assertEquals(0xab, state.speedPoint);
        assertEquals(0x65, state.antiPoison);
        assertEquals(0x87, state.poisonRecover);
        assertEquals(0xdc, state.healthRecover);
        assertEquals(0xfe, state.spellRecover);
    }

    @Test public void tracksAuthoritativeServerCarryWeights() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertEquals(0, world.player().weight);
        assertEquals(0, world.player().wearWeight);
        assertEquals(0, world.player().handWeight);
        world.applyServerWeight(120, 45, 30);
        Mir2CombatWorld.PlayerState state = world.player();
        assertEquals(120, state.weight);
        assertEquals(45, state.wearWeight);
        assertEquals(30, state.handWeight);
    }

    @Test public void rejectsNegativeServerCarryWeights() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        try {
            world.applyServerWeight(10, -1, 0);
            fail("negative equipment weight must be rejected");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void tracksAuthoritativeServerGoldChanges() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertEquals(0, world.player().gold);
        assertEquals(0, world.updateServerGold(500));
        assertEquals(500, world.player().gold);
        assertEquals(500, world.updateServerGold(450));
        assertEquals(450, world.player().gold);
    }

    @Test public void exposesAuthoritativeStandardItemDefinitionsToBagActions() {
        byte[] raw = new byte[2 + 38 + 5];
        java.nio.ByteBuffer data = java.nio.ByteBuffer.wrap(raw)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        data.putShort(0, (short) 1);
        data.putShort(2, (short) 77);
        data.putShort(4, (short) 456);
        raw[6] = 2; // StdMode
        raw[39] = 5; // Name length at record offset 37
        byte[] name = "药水A".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        raw = java.util.Arrays.copyOf(raw, 2 + 38 + name.length);
        System.arraycopy(name, 0, raw, 40, name.length);
        raw[39] = (byte) name.length;

        Mir2SessionResponse event = new Mir2SessionResponse(
                Mir2ProtocolMessageIds.SM_STD_ITEMS, 0, 0, 0, 0,
                new String(raw, java.nio.charset.StandardCharsets.ISO_8859_1));
        java.util.Map<Integer, Mir2StandardItemDecoder.ItemDef> definitions =
                Mir2StandardItemDecoder.decode(event);
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        world.updateServerStandardItems(definitions);

        assertSame(definitions.get(77), world.serverItemDefinition(77));
        assertNull(world.serverItemDefinition(999));
        assertEquals("药水A", world.serverItemName(77));
    }
    @Test public void appliesPackedServerAbilityAndSubsequentHealthSpellUpdates() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        java.nio.ByteBuffer ability = java.nio.ByteBuffer.allocate(60)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        ability.putShort(0, (short) 12);
        ability.putShort(22, (short) 80);
        ability.putShort(24, (short) 140);
        ability.putShort(26, (short) 30);
        ability.putShort(28, (short) 70);
        ability.putInt(30, 123456);
        world.applyServerAbility(ability.array());

        Mir2CombatWorld.PlayerState stats = world.player();
        assertEquals(12, stats.level);
        assertEquals(80, stats.hp);
        assertEquals(140, stats.maxHp);
        assertEquals(30, stats.mp);
        assertEquals(70, stats.maxMp);
        assertEquals(123456, stats.experience);

        world.applyServerVitals(55, 25, 140);
        stats = world.player();
        assertEquals(55, stats.hp);
        assertEquals(140, stats.maxHp);
        assertEquals(25, stats.mp);
        assertEquals(70, stats.maxMp);
    }

    @Test public void appliesServerExperienceAndLevelUpAsAuthoritativeValues() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        world.applyServerExperience(12345);
        assertEquals(1, world.player().level);
        assertEquals(12345, world.player().experience);
        world.applyServerLevelUp(23456, 13);
        assertEquals(13, world.player().level);
        assertEquals(23456, world.player().experience);
    }

    @Test public void rejectsInvalidServerExperienceAndLevelUpValues() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        try {
            world.applyServerExperience(-1);
            fail("negative server experience must be rejected");
        } catch (IllegalArgumentException expected) { }
        try {
            world.applyServerLevelUp(100, 0);
            fail("zero server level must be rejected");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void appliesServerDamageAndDeathToPlayerHitPoints() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        world.applyServerHitPoints(37, 120);
        assertEquals(37, world.player().hp);
        assertEquals(120, world.player().maxHp);
        world.applyServerDeath();
        assertEquals(0, world.player().hp);
        assertEquals(120, world.player().maxHp);
    }

    @Test public void rejectsTruncatedOrInconsistentServerAbilityRecords() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        try {
            world.applyServerAbility(new byte[59]);
            fail("truncated SM_ABILITY must be rejected");
        } catch (IllegalArgumentException expected) { }
        java.nio.ByteBuffer invalid = java.nio.ByteBuffer.allocate(60)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        invalid.putShort(22, (short) 120);
        invalid.putShort(24, (short) 100);
        try {
            world.applyServerAbility(invalid.array());
            fail("HP above MaxHP must be rejected");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void appliesLiveServerMonsterMovementVitalsNamesAndRemoval() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        int feature = 18 | (27 << 16);
        assertTrue(world.upsertServerMonster(7001, 4, 3, 6, feature,
                Mir2MonsterSpriteResolver.Action.WALK));
        Mir2CombatWorld.Actor actor = world.monster(7001);
        assertNotNull(actor);
        assertEquals(4, actor.tileX);
        assertEquals(3, actor.tileY);
        assertEquals(6, actor.direction);
        assertEquals(18, actor.race);
        assertEquals(27, actor.appearance);
        assertFalse("server monster must not claim HP is known before a vitals packet",
                actor.hasServerVitals);
        assertTrue(world.updateServerMonsterVitals(7001, 17, 28));
        assertTrue("server monster HP becomes known after its vitals packet",
                world.monster(7001).hasServerVitals);
        assertTrue(world.renameServerMonster(7001, "稻草人"));
        assertTrue(world.updateServerMonsterAction(7001, 2,
                Mir2MonsterSpriteResolver.Action.STRUCK));
        actor = world.monster(7001);
        assertEquals("稻草人", actor.name);
        assertEquals(17, actor.hp);
        assertEquals(28, actor.maxHp);
        assertEquals(2, actor.direction);
        assertEquals(Mir2MonsterSpriteResolver.Action.STRUCK, actor.action);
        assertTrue(world.removeServerMonster(7001));
        assertNull(world.monster(7001));
    }

    @Test public void removesMonsterRenderWhenServerFeatureChangesToHumanRace() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertTrue(world.upsertServerMonster(9002, 3, 3, 4, 18 | (27 << 16),
                Mir2MonsterSpriteResolver.Action.STAND));
        assertTrue(world.updateServerMonsterFeature(9002, 0));
        assertNull(world.monster(9002));
    }

    @Test public void doesNotInsertHumanRaceIntoMonsterCollection() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertFalse(world.upsertServerMonster(9001, 3, 3, 4, 0,
                Mir2MonsterSpriteResolver.Action.STAND));
        assertNull(world.monster(9001));
    }

    @Test public void appliesLiveRemoteHumanAppearanceMovementAndIdentity() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        int feature = (4 << 24) | (1 << 16) | (2 << 8);
        assertTrue(world.upsertServerHuman(8100, 4, 3, 5, feature,
                Mir2PlayerController.Motion.WALK));
        Mir2CombatWorld.RemoteHuman human = world.remoteHuman(8100);
        assertNotNull(human);
        assertEquals(4, human.controller().tileX());
        assertEquals(3, human.controller().tileY());
        assertEquals(5, human.controller().direction());
        assertEquals(4 * Mir2PlayerController.HUMAN_FRAME_STRIDE + 64 + 5 * 8,
                human.controller().bodyFrameIndex());
        assertEquals(1904, human.controller().hairFrameIndex());
        assertTrue(human.controller().weaponFrameIndex() >= 0);
        assertTrue(world.renameServerHuman(8100, "远程玩家"));
        assertEquals("远程玩家", human.name());
        assertTrue(world.updateServerHumanVitals(8100, 40, 100));
        assertEquals(40, human.hp());
        assertEquals(100, human.maxHp());
        assertTrue(human.hasServerVitals());
        assertTrue(world.updateServerHumanFeature(8100, (5 << 24) | (2 << 16) | (3 << 8)));
        assertEquals(3, world.remoteHuman(8100).controller().tileY());
        assertEquals("远程玩家", world.remoteHuman(8100).name());
        assertEquals(40, world.remoteHuman(8100).hp());
        assertEquals(100, world.remoteHuman(8100).maxHp());
        assertTrue("appearance replacement must preserve the known server-vitals state",
                world.remoteHuman(8100).hasServerVitals());
        assertTrue(world.removeServerHuman(8100));
        assertNull(world.remoteHuman(8100));
    }

    @Test public void remoteHumanDeathAndSitActionsUseServerCoordinates() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertTrue(world.upsertServerHuman(8110, 2, 2, 4, 0,
                Mir2PlayerController.Motion.STAND));
        assertTrue(world.upsertServerHuman(8110, 6, 5, 3, 0,
                Mir2PlayerController.Motion.DIE));
        Mir2PlayerController controller = world.remoteHuman(8110).controller();
        assertEquals(6, controller.tileX());
        assertEquals(5, controller.tileY());
        assertEquals(3, controller.direction());
        assertEquals(Mir2PlayerController.Motion.DIE, controller.motion());
        assertTrue(world.upsertServerHuman(8110, 7, 5, 2, 0,
                Mir2PlayerController.Motion.SIT_DOWN));
        assertEquals(7, controller.tileX());
        assertEquals(2, controller.direction());
        assertEquals(Mir2PlayerController.Motion.SIT_DOWN, controller.motion());
    }

    @Test public void classifiesOnlyDelphiRaceFiftyAsNpcActor() {
        assertTrue(Mir2CombatWorld.isNpcRace(50));
        assertFalse(Mir2CombatWorld.isNpcRace(10));
        assertFalse(Mir2CombatWorld.isNpcRace(12));
        assertFalse(Mir2CombatWorld.isNpcRace(15));
        assertFalse(Mir2CombatWorld.isNpcRace(18));
    }

    @Test public void appliesLiveServerNpcAppearanceNameMovementAndRemoval() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertTrue(world.upsertServerNpc(8200, 3, 4, 6, 23));
        Mir2CombatWorld.Npc npc = world.npc(8200);
        assertNotNull(npc);
        assertEquals("NPC#8200", npc.name);
        assertEquals(3, npc.tileX);
        assertEquals(4, npc.tileY);
        assertEquals(6, npc.direction);
        assertEquals(23, npc.appearance);
        assertTrue(world.updateServerNpcVitals(8200, 15, 60));
        assertEquals(15, npc.hp());
        assertEquals(60, npc.maxHp());
        assertTrue(world.renameServerNpc(8200, "比奇守卫"));
        assertEquals("比奇守卫", world.npc(8200).name);
        assertTrue(world.upsertServerNpc(8200, 5, 6, 2, 24));
        assertTrue("NPC movement and appearance refresh must preserve known server vitals",
                world.npc(8200).hasServerVitals());
        assertEquals(5, world.npc(8200).tileX);
        assertEquals(6, world.npc(8200).tileY);
        assertEquals(2, world.npc(8200).direction);
        assertEquals(24, world.npc(8200).appearance);
        assertTrue(world.removeServerNpc(8200));
        assertNull(world.npc(8200));
    }

    @Test public void nonHumanActorFeatureDoesNotRemainInRemoteHumanCollection() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        assertTrue(world.upsertServerHuman(8101, 3, 3, 4, 0,
                Mir2PlayerController.Motion.STAND));
        assertFalse(world.upsertServerHuman(8101, 3, 3, 4, 18 | (27 << 16),
                Mir2PlayerController.Motion.STAND));
        assertNull(world.remoteHuman(8101));
    }

    @Test public void clearServerActorsPreservesGroundDropsAndPlayerState() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        world.spawnMonster("稻草人", 28, 3, 2, 25, 18, 27);
        world.upsertServerHuman(8102, 4, 3, 5, 0,
                Mir2PlayerController.Motion.STAND);
        world.addNpc(8103, "比奇守卫", 5, 3, "你好", java.util.Collections.emptyList());
        world.upsertServerGroundItem(8104, "金创药", 6, 3, 120);
        world.clearServerActors();
        assertTrue(world.monsters().isEmpty());
        assertTrue(world.remoteHumans().isEmpty());
        assertTrue(world.npcs().isEmpty());
        assertEquals(1, world.groundItems().size());
        assertEquals(2, world.player().tileX);
        assertEquals(2, world.player().tileY);
    }

    @Test public void preservesMonsterRaceAndAppearanceForOriginalSpriteResolution() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8);
        int id = world.spawnMonster("稻草人", 28, 3, 2, 25, 18, 27);
        Mir2CombatWorld.Actor monster = world.monster(id);
        assertEquals(18, monster.race);
        assertEquals(27, monster.appearance);
    }

    @Test public void monsterIdleHitAndDeathAnimationsAdvanceOnSceneClock() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 40);
        int id = world.spawnMonster("稻草人", 28, 3, 2, 25, 18, 27);
        int secondId = world.spawnMonster("稻草人", 28, 4, 2, 25, 18, 27);
        assertEquals(Mir2MonsterSpriteResolver.Action.STAND, world.monster(id).action);
        world.advanceAnimation(200);
        assertEquals(1, world.monster(id).animationFrame);
        assertEquals(1, world.monster(secondId).animationFrame);

        assertTrue(world.attack(id, Mir2CombatWorld.ATTACK_NORMAL));
        assertEquals(Mir2MonsterSpriteResolver.Action.STRUCK, world.monster(id).action);
        assertEquals(6, world.monster(id).direction);
        world.advanceAnimation(100);
        assertEquals(1, world.monster(id).animationFrame);
        world.advanceAnimation(100);
        assertEquals(Mir2MonsterSpriteResolver.Action.STAND, world.monster(id).action);

        assertTrue(world.attack(id, Mir2CombatWorld.ATTACK_HEAVY));
        assertEquals(Mir2MonsterSpriteResolver.Action.DIE, world.monster(id).action);
        world.advanceAnimation(1200);
        assertEquals(Mir2MonsterSpriteResolver.Action.DEATH, world.monster(id).action);
        world.advanceAnimation(900);
        assertEquals(9, world.monster(id).animationFrame);
    }

    @Test public void raceSpecificDeathAnimationStopsAtTheLastAvailableFrame() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 40);
        int ma19 = world.spawnMonster("鹿", 5, 3, 2, 10, 52, 0);
        assertTrue(world.attack(ma19, Mir2CombatWorld.ATTACK_HEAVY));
        world.advanceAnimation(1400);
        assertEquals(Mir2MonsterSpriteResolver.Action.DEATH, world.monster(ma19).action);
        world.advanceAnimation(140);
        assertEquals(0, world.monster(ma19).animationFrame);

        int ma20 = world.spawnMonster("怪物", 5, 2, 3, 10, 41, 0);
        assertTrue(world.attack(ma20, Mir2CombatWorld.ATTACK_HEAVY));
        world.advanceAnimation(1000);
        assertEquals(Mir2MonsterSpriteResolver.Action.DEATH, world.monster(ma20).action);
        world.advanceAnimation(1700);
        assertEquals(9, world.monster(ma20).animationFrame);
    }

    @Test public void normalAndHeavyAttacksDamageNearbyMonstersAndAwardExperienceOnce() {
        Mir2CombatWorld world = new Mir2CombatWorld(10, 10, 100, 40);
        int monster = world.spawnMonster("稻草人", 28, 11, 10, 25);
        assertTrue(world.attack(monster, Mir2CombatWorld.ATTACK_NORMAL));
        assertEquals(18, world.monster(monster).hp);
        assertTrue(world.attack(monster, Mir2CombatWorld.ATTACK_HEAVY));
        assertEquals(0, world.monster(monster).hp);
        assertFalse(world.monster(monster).alive);
        assertEquals(25, world.player().experience);
        assertFalse(world.attack(monster, Mir2CombatWorld.ATTACK_NORMAL));
        assertEquals(25, world.player().experience);
    }

    @Test public void monsterHitAndDeathAnimationsUseOriginalActionDurations() {
        Mir2CombatWorld world = new Mir2CombatWorld(5, 5, 100, 40);
        int first = world.spawnMonster("稻草人", 28, 6, 5, 25, 18, 27);
        int second = world.spawnMonster("稻草人", 28, 5, 6, 25, 18, 27);
        assertTrue(world.attack(first, Mir2CombatWorld.ATTACK_NORMAL));
        assertEquals(Mir2MonsterSpriteResolver.Action.STRUCK, world.monster(first).action);
        world.advanceAnimation(99);
        assertEquals(0, world.monster(first).animationFrame);
        world.advanceAnimation(1);
        assertEquals(1, world.monster(first).animationFrame);
        world.advanceAnimation(100);
        assertEquals(Mir2MonsterSpriteResolver.Action.STAND, world.monster(first).action);
        assertEquals(1, world.monster(second).animationFrame);

        assertTrue(world.attack(first, Mir2CombatWorld.ATTACK_HEAVY));
        assertEquals(Mir2MonsterSpriteResolver.Action.DIE, world.monster(first).action);
        world.advanceAnimation(119);
        assertEquals(0, world.monster(first).animationFrame);
        world.advanceAnimation(1);
        assertEquals(1, world.monster(first).animationFrame);
        world.advanceAnimation(1080);
        assertEquals(Mir2MonsterSpriteResolver.Action.DEATH, world.monster(first).action);
        assertEquals(0, world.monster(first).animationFrame);
        world.advanceAnimation(900);
        assertEquals(9, world.monster(first).animationFrame);
    }

    @Test public void attacksAndSkillsEnforceRangeManaAndCooldown() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 100, 20);
        int monster = world.spawnMonster("鹿", 100, 6, 0, 1);
        assertFalse(world.attack(monster, Mir2CombatWorld.ATTACK_NORMAL));
        assertFalse(world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, 100));
        world.movePlayer(1, 0);
        assertTrue(world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, 100));
        assertEquals(72, world.monster(monster).hp);
        assertEquals(12, world.player().mp);
        assertFalse(world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, 200));
        assertTrue(world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, 1300));
    }

    @Test public void healAndPoisonSkillsApplyTheirOwnEffects() {
        Mir2CombatWorld world = new Mir2CombatWorld(5, 5, 100, 50);
        int monster = world.spawnMonster("骷髅", 80, 6, 5, 10);
        assertTrue(world.attack(monster, Mir2CombatWorld.ATTACK_NORMAL));
        assertTrue(world.castSkill(Mir2CombatWorld.SKILL_POISON, monster, 1));
        assertTrue(world.monster(monster).poisoned);
        assertEquals(64, world.monster(monster).hp);
        world.applyServerVitals(40, 50);
        assertTrue(world.castSkill(Mir2CombatWorld.SKILL_HEAL, 0, 1));
        assertEquals(75, world.player().hp);
        assertEquals(40, world.player().mp);
    }

    @Test public void targetSelectionChoosesNearestLivingMonsterAndCanClear() {
        Mir2CombatWorld world = new Mir2CombatWorld(5, 5, 100, 20);
        int farther = world.spawnMonster("鹿", 20, 7, 5, 1);
        int nearer = world.spawnMonster("稻草人", 18, 6, 5, 1);
        assertEquals(nearer, world.selectMonsterAt(5, 5, 2));
        assertEquals(nearer, world.selectedMonsterId());
        assertTrue(world.attack(nearer, Mir2CombatWorld.ATTACK_HEAVY));
        assertFalse(world.monster(nearer).alive);
        assertEquals(0, world.selectedMonsterId());
        assertEquals(farther, world.selectMonsterAt(5, 5, 2));
        assertEquals(0, world.selectMonsterAt(5, 5, 0));
        assertNull(world.selectedMonster());
    }

    @Test public void pickupRequiresProximityAndMergesInventoryStacks() {
        Mir2CombatWorld world = new Mir2CombatWorld(3, 3, 100, 20);
        int far = world.dropItem("金币", 5, 8, 8);
        assertFalse(world.pickup(far));
        int first = world.dropItem("金币", 5, 3, 4);
        int second = world.dropItem("金币", 7, 4, 3);
        assertTrue(world.pickup(first));
        assertTrue(world.pickup(second));
        assertEquals(12, world.inventoryCount("金币"));
        assertEquals(1, world.groundItems().size());
        assertEquals(far, world.groundItems().get(0).id);
    }

    @Test public void npcConversationRequiresNearbyPositionAndReturnsDialogueOptions() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 100, 20);
        world.addNpc(1, "比奇城守卫", 4, 0, "欢迎来到比奇城。", Arrays.asList("城市介绍", "离开"));
        assertNull(world.talk(1));
        world.movePlayer(2, 0);
        Mir2CombatWorld.Npc npc = world.talk(1);
        assertNotNull(npc);
        assertEquals("欢迎来到比奇城。", npc.greeting);
        assertEquals(2, npc.options.size());
    }

    @Test public void savedWorldCompatibilityRequiresMatchingMapIdentityAndDimensions() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 50, 8, 8, "Biqi");
        assertTrue(world.matchesMap("biqi", 8, 8));
        assertFalse(world.matchesMap("Gong", 8, 8));
        assertFalse(world.matchesMap("Biqi", 7, 8));
        assertFalse(new Mir2CombatWorld(2, 2, 100, 50, 8, 8).matchesMap("Biqi", 8, 8));
    }

    @Test public void entitySnapshotsAreImmutableAndNpcSnapshotsAreExposed() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 100, 20);
        world.addNpc(7, "铁匠", 1, 0, "需要修理装备吗？", Arrays.asList("修理", "离开"));
        assertEquals(1, world.npcs().size());
        assertEquals("铁匠", world.npcs().get(0).name);
        try {
            world.npcs().clear();
            fail("NPC snapshot must be immutable");
        } catch (UnsupportedOperationException expected) { }
        int monster = world.spawnMonster("稻草人", 20, 0, 1, 1);
        try {
            world.monsters().clear();
            fail("Monster snapshot must be immutable");
        } catch (UnsupportedOperationException expected) { }
        int item = world.dropItem("金币", 1, 0, 1);
        try {
            world.groundItems().clear();
            fail("Ground item snapshot must be immutable");
        } catch (UnsupportedOperationException expected) { }
        assertNotNull(world.monster(monster));
        assertEquals(item, world.groundItems().get(0).id);
    }

    @Test public void npcAnimationClockHandlesHugeElapsedIntervalsWithoutOverflow() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(1, "特效守卫", 3, 2, 42, "你好", Collections.singletonList("离开"));
        Mir2CombatWorld.Npc npc = world.npcs().get(0);
        world.advanceAnimation(Long.MAX_VALUE);
        assertEquals((int) ((Long.MAX_VALUE / 100L) % 20L), npc.animationFrame());
        assertTrue(npc.animationFrame() >= 0 && npc.animationFrame() < 20);
    }

    @Test public void ma46NpcAnimationUsesTwentyFramesAtOneHundredMilliseconds() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(1, "特效守卫", 3, 2, 42, "你好", Collections.singletonList("离开"));
        Mir2CombatWorld.Npc npc = world.npcs().get(0);
        assertEquals(0, npc.animationFrame());
        world.advanceAnimation(99);
        assertEquals(0, npc.animationFrame());
        world.advanceAnimation(1);
        assertEquals(1, npc.animationFrame());
        world.advanceAnimation(1_900);
        assertEquals(0, npc.animationFrame());
    }

    @Test public void npcIdleAnimationAdvancesOnTheSharedWorldClock() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(1, "守卫", 3, 2, 1, "你好", Collections.singletonList("离开"));
        Mir2CombatWorld.Npc npc = world.npcs().get(0);
        assertEquals(0, npc.animationFrame());
        world.advanceAnimation(199);
        assertEquals(0, npc.animationFrame());
        world.advanceAnimation(1);
        assertEquals(1, npc.animationFrame());
        world.advanceAnimation(600);
        assertEquals(0, npc.animationFrame());
    }

    @Test public void npcFacingDirectionIsPreservedForOriginalSpriteSelection() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(1, "守卫", 3, 2, 1, 5, "你好", Collections.singletonList("离开"));
        Mir2CombatWorld.Npc npc = world.npcs().get(0);
        assertEquals(5, npc.direction);
        assertEquals(Mir2NpcSpriteResolver.resolve(1, 5, 0).frameIndex,
                Mir2NpcSpriteResolver.resolve(npc.appearance, npc.direction, npc.animationFrame()).frameIndex);
        try {
            world.addNpc(2, "错误方向", 3, 2, 1, 8, "你好", Collections.singletonList("离开"));
            fail("NPC direction must be in the eight-way range");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void npcFacingCanBeUpdatedWithoutRecreatingTheNpc() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(9, "守卫", 3, 2, 1, 1, "你好", Collections.singletonList("离开"));
        Mir2CombatWorld.Npc npc = world.npcs().get(0);

        assertTrue(world.setNpcDirection(9, 6));
        assertEquals(6, npc.direction);
        assertEquals(Mir2NpcSpriteResolver.resolve(1, 6, 0).frameIndex,
                Mir2NpcSpriteResolver.resolve(npc.appearance, npc.direction, npc.animationFrame()).frameIndex);
        assertFalse(world.setNpcDirection(99, 2));
        assertEquals(6, npc.direction);
        try {
            world.setNpcDirection(9, -1);
            fail("NPC direction must be in the eight-way range");
        } catch (IllegalArgumentException expected) { }
        assertEquals(6, npc.direction);
    }

    @Test public void preservesOriginalLooksAndAppearancesForWorldEntityRendering() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        int itemId = world.dropItem("疗伤药", 2, 2, 3, 417);
        world.addNpc(7, "比奇城守卫", 3, 2, 35, "欢迎来到比奇城。", Collections.singletonList("离开"));

        Mir2CombatWorld.GroundItem item = world.groundItems().get(0);
        Mir2CombatWorld.Npc npc = world.npcs().get(0);
        assertEquals(itemId, item.id);
        assertEquals(417, item.lookIndex);
        assertEquals(35, npc.appearance);
        assertTrue(world.dropItem("无外观物品", 1, 2, 2) > 0);
        assertEquals(-1, world.groundItems().get(1).lookIndex);
    }

    @Test public void rejectsInvalidEntitiesAndCapsWorldCollections() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 10, 0);
        try { world.spawnMonster("", 1, 0, 0, 0); fail(); }
        catch (IllegalArgumentException expected) { }
        try { world.dropItem("金币", 0, 0, 0); fail(); }
        catch (IllegalArgumentException expected) { }
        try { world.addNpc(0, "NPC", 0, 0, "", Collections.emptyList()); fail(); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void mapBoundedWorldRejectsEntitiesOutsideLoadedMap() {
        Mir2CombatWorld world = new Mir2CombatWorld(5, 5, 100, 30, 20, 12);
        assertTrue(world.spawnMonster("稻草人", 20, 19, 11, 1) > 0);
        assertTrue(world.dropItem("金币", 1, 0, 0) > 0);
        world.addNpc(1, "守卫", 19, 11, "你好", Collections.singletonList("离开"));
        for (Runnable invalid : Arrays.<Runnable>asList(
                () -> world.spawnMonster("越界怪", 10, 20, 1, 0),
                () -> world.dropItem("越界物品", 1, 1, 12),
                () -> world.addNpc(2, "越界NPC", 20, 2, "", Collections.emptyList()),
                () -> world.movePlayer(20, 5))) {
            try { invalid.run(); fail("expected map bounds rejection"); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void extremeCoordinatesCannotOverflowNearestEntityRangeChecks() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 100, 20);
        int monster = world.spawnMonster("远处怪物", 10, Integer.MAX_VALUE, Integer.MAX_VALUE, 0);
        int item = world.dropItem("远处金币", 1, Integer.MAX_VALUE, 0);
        world.addNpc(1, "远处NPC", 0, Integer.MAX_VALUE, "", Collections.emptyList());
        assertEquals(-1, world.nearestMonsterId(1));
        assertEquals(-1, world.nearestItemId(1));
        assertEquals(-1, world.nearestNpcId(1));
        assertFalse(world.attack(monster, Mir2CombatWorld.ATTACK_NORMAL));
        assertFalse(world.pickup(item));
        assertEquals(0, world.selectMonsterAt(0, 0, 1));
    }

    @Test public void eventHistoryRemainsBoundedAfterLongCombatSessions() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 100, 3000);
        int monster = world.spawnMonster("训练木桩", 100000, 1, 0, 0);
        for (int i = 0; i < 300; i++) {
            assertTrue(world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, i * 1200L));
        }
        assertEquals(256, world.eventLog().size());
        assertTrue(world.eventLog().get(0).startsWith("damage:"));
    }

    @Test public void serverNpcAppearanceAndMovementUpdatesPreserveIdentityAndVitals() {
        Mir2CombatWorld world = new Mir2CombatWorld(2, 2, 100, 20);
        world.addNpc(77, "比奇城守卫", 3, 2, 35, 4, "欢迎。", Collections.singletonList("离开"));
        assertTrue(world.updateServerNpcVitals(77, 23, 40));

        assertTrue(world.upsertServerNpc(77, 5, 6, 7, 42));
        Mir2CombatWorld.Npc npc = world.npc(77);
        assertNotNull(npc);
        assertEquals("比奇城守卫", npc.name);
        assertEquals(23, npc.hp());
        assertEquals(40, npc.maxHp());
        assertEquals(5, npc.tileX);
        assertEquals(6, npc.tileY);
        assertEquals(7, npc.direction);
        assertEquals(42, npc.appearance);

        assertTrue(world.updateServerNpcAppearance(77, 50 | (43 << 16)));
        assertEquals("比奇城守卫", npc.name);
        assertEquals(23, npc.hp());
        assertEquals(40, npc.maxHp());
        assertEquals(43, npc.appearance);
    }

    @Test public void rejectsNegativeTimeAndUnknownSkillOrAttack() {
        Mir2CombatWorld world = new Mir2CombatWorld(0, 0, 10, 20);
        int monster = world.spawnMonster("怪物", 10, 0, 0, 0);
        try { world.castSkill(Mir2CombatWorld.SKILL_FIREBALL, monster, -1); fail(); }
        catch (IllegalArgumentException expected) { }
        try { world.castSkill(999, monster, 0); fail(); }
        catch (IllegalArgumentException expected) { }
        try { world.attack(monster, 999); fail(); }
        catch (IllegalArgumentException expected) { }
    }
}
