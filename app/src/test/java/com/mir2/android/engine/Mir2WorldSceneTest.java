package com.mir2.android.engine;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.Assert.*;

public class Mir2WorldSceneTest {
    private static void writeLibrary(Path data, String name, int count, int... frames) throws Exception {
        long[] offsets = new long[count];
        int size = 64;
        for (int frame : frames) {
            offsets[frame] = size;
            size += 19;
        }
        byte[] wzl = new byte[size];
        ByteBuffer image = ByteBuffer.wrap(wzl).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(44, count);
        for (int frame : frames) {
            image.position((int) offsets[frame]);
            image.put((byte) 6).put((byte) 0).putShort((short) 0);
            image.putShort((short) 1).putShort((short) 1);
            image.putShort((short) 0).putShort((short) 0);
            image.putInt(3).put(new byte[]{3, 2, 1});
        }
        Files.write(data.resolve(name + ".wzl"), wzl);
        ByteBuffer index = ByteBuffer.allocate(48 + count * 4).order(ByteOrder.LITTLE_ENDIAN);
        index.position(44);
        index.putInt(count);
        for (long offset : offsets) index.putInt((int) offset);
        Files.write(data.resolve(name + ".wzx"), index.array());
    }

    private static Mir2ResourcePaths resources() throws Exception {
        Path root = Files.createTempDirectory("mir2-world-scene");
        Path data = Files.createDirectories(root.resolve("data"));
        Path map = Files.createDirectories(root.resolve("map"));
        Files.createDirectories(root.resolve("wav"));
        writeLibrary(data, "Tiles", 1, 0);
        writeLibrary(data, "SmTiles", 1, 0);
        writeLibrary(data, "Objects", 1, 0);
        writeLibrary(data, "Hum", 600, 32, 96, 160, 232, 296);
        int[] npcFrames = new int[24];
        for (int i = 0; i < 4; i++) npcFrames[i] = 60 + i;
        for (int i = 0; i < 20; i++) npcFrames[4 + i] = 2580 + i;
        writeLibrary(data, "Npc", 5000, npcFrames);
        writeLibrary(data, "DnItems", 128, 42);
        int[] magicFrames = new int[21];
        magicFrames[0] = 170;
        for (int i = 0; i < 10; i++) magicFrames[i + 1] = 1390 + i;
        for (int i = 0; i < 6; i++) magicFrames[i + 11] = 1630 + i;
        writeLibrary(data, "Magic", 1640, magicFrames);
        writeLibrary(data, "WMon6", 421, 420);
        writeLibrary(data, "WEffect", 69, 64, 65, 66, 67, 68);
        writeLibrary(data, "WMon7", 1350, 1349);
        writeLibrary(data, "Mon21", 202, 201);
        writeLibrary(data, "Mon22", 207, 206);
        ByteBuffer mapData = ByteBuffer.allocate(52 + 4 * 4 * 12).order(ByteOrder.LITTLE_ENDIAN);
        mapData.putShort((short) 4).putShort((short) 4);
        byte[] title = "Biqi".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        mapData.put((byte) title.length).put(title);
        mapData.position(52);
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                mapData.putShort((short) 1).putShort((short) 0).putShort((short) 0);
                mapData.put(new byte[6]);
            }
        }
        Files.write(map.resolve("city.map"), mapData.array());
        return new Mir2ResourcePaths(root.toFile());
    }

    private static Mir2ResourcePaths resourcesWithDoor() throws Exception {
        Mir2ResourcePaths paths = resources();
        Path mapPath = paths.map().toPath().resolve("city.map");
        byte[] map = Files.readAllBytes(mapPath);
        int cellIndex = 3 * 4 + 2;
        map[52 + cellIndex * 12 + 6] = (byte) 0x81;
        Files.write(mapPath, map);
        return paths;
    }

    private static final class CountingRenderTarget implements SceneRenderer.RenderTarget {
        int frameDraws;
        int circleDraws;
        int additiveFrameDraws;
        int fillRectDraws;
        private final SceneRenderer.DrawSurface surface = new SceneRenderer.DrawSurface() {
            @Override public void fillRect(float l, float t, float r, float b, int c) { fillRectDraws++; }
            @Override public void strokeRect(float l, float t, float r, float b, int c, float w) { }
            @Override public void line(float x1, float y1, float x2, float y2, int c, float w) { }
            @Override public void text(String value, float x, float y, float size, int color) { }
            @Override public void circle(float x, float y, float radius, int color, float stroke) { circleDraws++; }
            @Override public void drawFrame(WzlWzxLibrary.Frame frame, float x, float y) { frameDraws++; }
            @Override public void drawFrameScaled(WzlWzxLibrary.Frame frame, float x, float y,
                                                  float scaleX, float scaleY) { frameDraws++; }
            @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame frame, float x, float y,
                                                          float scaleX, float scaleY) {
                frameDraws++;
                additiveFrameDraws++;
            }
        };
        @Override public void beginPass(SceneRenderer.Pass pass) { }
        @Override public void applyCamera(CameraSystem camera) { }
        @Override public void clearCamera() { }
        @Override public SceneRenderer.DrawSurface drawSurface() { return surface; }
        @Override public void endFrame() { }
    }

    @Test public void rendersOriginalNpcAndGroundItemFramesWhenServerLooksArePresent() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            Mir2CombatWorld combat = world.combatWorld();
            combat.addNpc(7, "比奇城守卫", 1, 1, 1, "欢迎来到比奇城。",
                    java.util.Collections.singletonList("离开"));
            combat.addNpc(8, "MA46特效NPC", 1, 2, 42, "欢迎。",
                    java.util.Collections.singletonList("离开"));
            assertTrue(world.updateNpcFacing(7, 6));
            assertEquals(6, combat.npcs().get(0).direction);
            assertFalse(world.updateNpcFacing(999, 3));
            boolean invalidDirectionRejected = false;
            try {
                world.updateNpcFacing(7, 8);
            } catch (IllegalArgumentException expected) {
                invalidDirectionRejected = true;
            }
            assertTrue(invalidDirectionRejected);
            assertEquals("invalid updates must not mutate scene entity facing",
                    6, combat.npcs().get(0).direction);
            combat.dropItem("疗伤药", 1, 1, 2, 42);
            combat.advanceAnimation(200);

            CountingRenderTarget withEntities = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), withEntities);
            // One normal NPC body, one MA46 additive effect-only actor, and one ground item.
            assertEquals(baseline.frameDraws + 3, withEntities.frameDraws);
            assertEquals(1, withEntities.additiveFrameDraws);
            assertEquals("NPC appearances including MA46 and ground drops should use original sprites, not diagnostic circles",
                    baseline.circleDraws, withEntities.circleDraws);
        }
    }

    @Test public void rendersRemoteHumanHealthBarAfterServerVitalsArrive() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            assertTrue(world.upsertServerHuman(8100, 2, 2, 4, 0,
                    Mir2PlayerController.Motion.STAND));
            assertTrue(world.updateServerHumanVitals(8100, 40, 100));

            CountingRenderTarget withRemoteHuman = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), withRemoteHuman);
            assertEquals("remote player HP bar should draw background and current HP fill",
                    baseline.fillRectDraws + 2, withRemoteHuman.fillRectDraws);

            assertTrue("a legitimate 1/1 server HP value must not be mistaken for unknown vitals",
                    world.updateServerHumanVitals(8100, 1, 1));
            CountingRenderTarget oneHitPoint = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), oneHitPoint);
            assertEquals("1/1 remote player HP bar should remain visible",
                    baseline.fillRectDraws + 2, oneHitPoint.fillRectDraws);
        }
    }

    @Test public void rendersNpcHealthBarAfterServerVitalsArrive() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            world.combatWorld().addNpc(7, "比奇城守卫", 1, 1, 1, "欢迎。",
                    java.util.Collections.singletonList("离开"));
            assertTrue(world.updateServerNpcVitals(7, 40, 100));

            CountingRenderTarget withVitals = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), withVitals);
            assertEquals("NPC HP background and current-health fill should be drawn",
                    baseline.fillRectDraws + 2, withVitals.fillRectDraws);

            assertTrue("a legitimate 1/1 server HP value must not be mistaken for unknown vitals",
                    world.updateServerNpcVitals(7, 1, 1));
            CountingRenderTarget oneHitPoint = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), oneHitPoint);
            assertEquals("1/1 NPC HP bar should remain visible",
                    baseline.fillRectDraws + 2, oneHitPoint.fillRectDraws);
        }
    }

    @Test public void rendersServerMonsterHealthBarOnlyAfterVitalsArrive() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            assertTrue(world.upsertServerMonster(7001, 2, 2, 4, 18 | (27 << 16),
                    Mir2MonsterSpriteResolver.Action.STAND));
            CountingRenderTarget beforeVitals = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), beforeVitals);
            assertEquals("unknown server monster HP must not draw a fabricated health bar",
                    baseline.fillRectDraws, beforeVitals.fillRectDraws);

            assertTrue(world.updateServerMonsterVitals(7001, 40, 100));
            CountingRenderTarget afterVitals = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), afterVitals);
            assertEquals("authoritative server monster HP draws background and current HP fill",
                    baseline.fillRectDraws + 2, afterVitals.fillRectDraws);
        }
    }

    @Test public void appliesServerConfirmedLocalPlayerAttackStruckAndDeathActions()
            throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            world.applyServerPlayerAttack(Mir2ProtocolMessageIds.SM_HIT, 2);
            assertEquals(Mir2PlayerController.Motion.ATTACK, world.playerMotion());
            assertEquals(2, world.playerDirection());

            world.applyServerPlayerAttack(Mir2ProtocolMessageIds.SM_HEAVY_HIT, 3);
            assertEquals(Mir2PlayerController.Motion.HEAVY_HIT, world.playerMotion());
            world.applyServerPlayerAttack(Mir2ProtocolMessageIds.SM_BIG_HIT, 4);
            assertEquals(Mir2PlayerController.Motion.BIG_HIT, world.playerMotion());

            world.applyServerPlayerStruck(45, 100);
            assertEquals(Mir2PlayerController.Motion.STRUCK, world.playerMotion());
            assertEquals(45, world.combatWorld().player().hp);

            world.applyServerPlayerDeath();
            assertEquals(Mir2PlayerController.Motion.DIE, world.playerMotion());
            assertEquals(0, world.combatWorld().player().hp);

            world.applyServerPlayerAlive(80, 100);
            assertEquals(Mir2PlayerController.Motion.STAND, world.playerMotion());
            assertEquals(80, world.combatWorld().player().hp);
        }
    }

    @Test public void rendersAndRemovesSourceMappedServerMapEvents() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            assertTrue(world.showServerMapEvent(5001, 1, 1, 1, 0)); // ET_DIGOUTZOMBI / WMon6
            assertTrue(world.showServerMapEvent(5002, 1, 2, 3, 3)); // ET_PILESTONES / WEffect
            assertTrue(world.showServerMapEvent(5003, 2, 1, 4, 0)); // ET_HOLYCURTAIN / Magic
            assertTrue(world.showServerMapEvent(5004, 2, 2, 5, 0)); // ET_FIRE / Magic
            assertTrue(world.showServerMapEvent(5005, 3, 2, 6, 0)); // ET_SCULPEICE / WMon7
            assertFalse("duplicate server event IDs must not create duplicate effects",
                    world.showServerMapEvent(5001, 1, 1, 1, 0));
            assertEquals(5, world.serverMapEventCount());

            CountingRenderTarget shown = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), shown);
            assertEquals(baseline.frameDraws + 5, shown.frameDraws);
            assertEquals(2, shown.additiveFrameDraws);

            world.advanceAnimation(200);
            CountingRenderTarget animated = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), animated);
            assertEquals(baseline.frameDraws + 5, animated.frameDraws);

            assertTrue(world.hideServerMapEvent(5003));
            assertFalse(world.hideServerMapEvent(5003));
            assertEquals(4, world.serverMapEventCount());
            world.clearServerActors();
            assertEquals(0, world.serverMapEventCount());
        }
    }

    @Test public void keepsBoundedServerMagicFireEventsAndClearsFailedCaster() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            for (int id = 1; id <= 65; id++) {
                Mir2SessionResponse message = new Mir2SessionResponse(
                        Mir2ProtocolMessageIds.SM_MAGIC_FIRE, id, 2, 3, 0x0605, "");
                world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(message));
            }
            java.util.List<Mir2MagicFireEventDecoder.Event> pending =
                    world.drainServerMagicFireEvents();
            assertEquals(64, pending.size());
            assertEquals(2, pending.get(0).casterId);
            assertEquals(65, pending.get(63).casterId);

            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            700, 1, 1, 0x0101, "")));
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            701, 1, 2, 0x0101, "")));
            world.clearServerMagicFireEventsForCaster(700);
            pending = world.drainServerMagicFireEvents();
            assertEquals(1, pending.size());
            assertEquals(701, pending.get(0).casterId);

            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            700, 1, 2, 0x0101, "")));
            world.advanceAnimation(16);
            assertEquals(1, world.activeMagicEffectCount());
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            701, 1, 1, 0x0101, "")));
            world.advanceAnimation(16);
            assertEquals(2, world.activeMagicEffectCount());
            world.clearServerMagicFireEventsForCaster(700);
            assertEquals(1, world.activeMagicEffectCount());
            world.advanceAnimation(1000);
            assertEquals(0, world.activeMagicEffectCount());
        }
    }

    @Test public void clearServerActorsAlsoClearsQueuedAndActiveMagicEffects() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            1, 1, 2, 0x0102, "")));
            world.advanceAnimation(16);
            assertEquals(1, world.activeMagicEffectCount());
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            2, 1, 2, 0x0102, "")));
            world.clearServerActors();
            assertEquals(0, world.activeMagicEffectCount());
            assertTrue(world.drainServerMagicFireEvents().isEmpty());
        }
    }

    @Test public void rendersServerMagicFireFrameFromExternalMagicWzl() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            byte[] targetX = new byte[] { 1, 0, 0, 0 };
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            1, 1, 1, 0x0102,
                            new String(targetX, java.nio.charset.StandardCharsets.ISO_8859_1))));
            world.advanceAnimation(16);

            CountingRenderTarget withMagic = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), withMagic);
            assertEquals("SM_MAGICFIRE explosion must draw Magic.wzl frame 170",
                    baseline.frameDraws + 1, withMagic.frameDraws);

            world.advanceAnimation(500);
            CountingRenderTarget expired = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), expired);
            assertEquals(baseline.frameDraws, expired.frameDraws);
        }
    }

    @Test public void rendersDedicatedDelphiMt13FramesFromExternalMon21AndMon22Archives()
            throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);
            byte[] targetId = new byte[] { 1, 0, 0, 0 };
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            1, 1, 1, (31 << 8) | 13,
                            new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1))));
            world.enqueueServerMagicFire(Mir2MagicFireEventDecoder.decode(
                    new Mir2SessionResponse(Mir2ProtocolMessageIds.SM_MAGIC_FIRE,
                            2, 1, 1, (36 << 8) | 13,
                            new String(targetId, java.nio.charset.StandardCharsets.ISO_8859_1))));
            world.advanceAnimation(16);
            CountingRenderTarget rendered = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), rendered);
            assertEquals("mt13 should use the dedicated Mon21 and Mon22 archive frames",
                    baseline.frameDraws + 2, rendered.frameDraws);
        }
    }

    @Test public void appliesRunGateGroundItemShowUpdateAndHideByServerObjectId() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            world.upsertServerGroundItem(45001, "地面疗伤药", 1, 1, 42);
            CountingRenderTarget shown = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), shown);
            assertEquals(baseline.frameDraws + 1, shown.frameDraws);
            assertEquals(1, world.combatWorld().groundItems().size());
            assertEquals(45001, world.combatWorld().groundItems().get(0).id);

            world.upsertServerGroundItem(45001, "更新后的疗伤药", 2, 1, 42);
            assertEquals("a repeated server ID updates rather than duplicates the ground item",
                    1, world.combatWorld().groundItems().size());
            assertEquals("更新后的疗伤药", world.combatWorld().groundItems().get(0).name);
            assertEquals(2, world.combatWorld().groundItems().get(0).tileX);

            assertTrue(world.removeServerGroundItem(45001));
            assertFalse(world.removeServerGroundItem(45001));
            assertTrue(world.combatWorld().groundItems().isEmpty());
        }
    }

    @Test public void opensBiqiAndBuildsMapPlusOriginalHumanSpriteCommands() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            assertEquals(4, world.mapWidth());
            assertEquals(4, world.mapHeight());
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertTrue(world.buildCommands().size() >= 5);
        }
    }

    @Test public void playerSortBaselineMatchesBottomEdgeOfItsMapCell() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            float expectedBaseline = world.playerTileY() * Mir2MapScene.CELL_HEIGHT
                    + Mir2MapScene.CELL_HEIGHT;
            long playerObjectCommands = world.buildCommands().stream()
                    .filter(command -> command.pass() == SceneRenderer.Pass.OBJECT
                            && Math.abs(command.worldY() - expectedBaseline) < 0.01f)
                    .count();
            assertEquals(1L, playerObjectCommands);
        }
    }

    @Test public void skipsOptionalHairWhenServerFrameIndexIsOutsideLibrary() throws Exception {
        Mir2ResourcePaths paths = resources();
        writeLibrary(paths.data().toPath(), "Hair", 1, 0);
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openMap(paths, "Biqi", character, 4, 128,
                -1, -1, 4, 0, 5, 0, 0)) {
            assertTrue(world.buildCommands().stream()
                    .anyMatch(command -> command.pass() == SceneRenderer.Pass.OBJECT));
        }
    }

    @Test public void rejectsPartialServerSpawnCoordinatesInsteadOfGuessingMissingAxis() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try {
            Mir2WorldScene.openBiqi(resources(), character, 4, 128, 1, -1, 4);
            fail("partial server spawn must not be combined with a local fallback coordinate");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("both be supplied"));
        }
    }

    @Test public void rejectsServerSpawnOutsideMapBoundsInsteadOfFallingBackToCenter() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try {
            Mir2WorldScene.openBiqi(resources(), character, 4, 128, 4, 2, 4);
            fail("out-of-range server spawn must not silently become a local center spawn");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage().contains("outside map bounds"));
        }
    }

    @Test public void usesServerReturnedSpawnTileAndDirection() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128, 1, 2, 6)) {
            assertEquals(1, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(6, world.playerDirection());
        }
    }

    @Test public void joystickVectorRemainsFiniteAndClampedForVeryLargeFiniteInputs() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            world.setJoystickVector(Float.MAX_VALUE, Float.MAX_VALUE);
            float x = world.joystickOffsetX();
            float y = world.joystickOffsetY();
            assertTrue(Float.isFinite(x));
            assertTrue(Float.isFinite(y));
            assertEquals(40f, (float) Math.hypot(x, y), 0.001f);
            world.setJoystickVector(Float.NaN, 10f);
            assertEquals(0f, world.joystickOffsetX(), 0f);
            assertEquals(0f, world.joystickOffsetY(), 0f);
        }
    }

    @Test public void joystickMovementUsesCMAndAppliesServerSMCoordinates() throws Exception {
        Mir2ResourcePaths paths = resources();
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld(paths));
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(paths, hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            assertTrue(world.move(2, session));
            assertEquals(3, world.playerTileX());
            assertEquals(2, world.playerTileY());
            world.toggleRunMode();
            assertTrue(world.move(0, session));
            assertEquals(3, world.playerTileX());
            assertEquals(0, world.playerTileY());
            assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_3011 x=3 y=2 dir=2 -> SM_11")));
            assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_3013 x=3 y=0 dir=0 -> SM_13")));
            assertTrue(session.protocolTrace().stream().anyMatch(line -> line.equals("+GOOD")));
        }
    }

    @Test public void runGateMovementFrameSequenceWrapsFromNineToOne() throws Exception {
        Mir2ResourcePaths paths = resources();
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld(paths));
        try (Mir2WorldScene world = Mir2WorldScene.openMap(paths, session.worldMapName(), hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            for (int i = 0; i < 8; i++) assertTrue(world.move((i & 1) == 0 ? 0 : 4, session));
            assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("#9 CM_3011")));
            assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("#1 CM_3011")));
        }
    }

    @Test public void attackButtonActionSendsCMHitAndRunsOriginalAnimation() throws Exception {
        Mir2ResourcePaths paths = resources();
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld(paths));
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(paths, hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            assertTrue(world.attack(Mir2LocalProtocolServer.CM_HIT, 4, session));
            assertEquals(Mir2PlayerController.Motion.ATTACK, world.playerMotion());
            assertEquals(232, world.playerBodyFrameIndex());
            assertTrue(session.protocolTrace().stream()
                    .anyMatch(line -> line.contains("CM_3014 x=") && line.contains("dir=4 -> SM_14")));
            assertFalse(world.attack(Mir2LocalProtocolServer.CM_HIT, 4, session));
            world.advanceAnimation(85L * 6L);
            assertEquals(Mir2PlayerController.Motion.STAND, world.playerMotion());
            assertTrue(world.attack(Mir2LocalProtocolServer.CM_HEAVY_HIT, 4, session));
            assertEquals(Mir2PlayerController.Motion.HEAVY_HIT, world.playerMotion());
        }
    }

    @Test public void basicAttackFacesTheSelectedLivingMonsterInTheOriginalEightWayDirection() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128, 2, 2, 4)) {
            int target = world.combatWorld().spawnMonster("目标", 28,
                    world.playerTileX() + 1, world.playerTileY(), 10);
            assertEquals(target, world.combatWorld().selectMonsterAt(
                    world.playerTileX(), world.playerTileY(), 1));
            assertEquals(2, world.attackDirection());
        }
        // Use a fresh world for the opposite direction so target selection cannot
        // be affected by another living actor retained in the combat-world table.
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128, 2, 2, 4)) {
            int westernTarget = world.combatWorld().spawnMonster("西侧目标", 28,
                    world.playerTileX() - 1, world.playerTileY(), 10);
            assertEquals(westernTarget, world.combatWorld().selectMonsterAt(
                    world.playerTileX() - 1, world.playerTileY(), 0));
            assertEquals(6, world.attackDirection());
        }
    }

    @Test public void initializesCombatPlayerFacingFromServerSpawnDirection() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128, 2, 2, 2)) {
            assertEquals(2, world.playerDirection());
            assertEquals(2, world.combatWorld().player().direction);
        }
    }

    @Test public void savedCombatWorldRestoresVitalsMonstersAndInventoryAfterSceneRecreation() throws Exception {
        Mir2ResourcePaths paths = resources();
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld(paths));

        Mir2CombatWorld saved;
        int monsterId;
        try (Mir2WorldScene first = Mir2WorldScene.openBiqi(paths, hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            first.seedLocalMockScenario();
            assertTrue(first.move(0));
            assertEquals(2, first.playerTileX());
            assertEquals(1, first.playerTileY());
            saved = first.combatWorld();
            Mir2CombatWorld.Actor monster = saved.monsters().get(0);
            monsterId = monster.id;
            assertEquals(monsterId, saved.selectMonsterAt(monster.tileX, monster.tileY, 0));
            assertTrue(saved.attack(monsterId, Mir2CombatWorld.ATTACK_NORMAL));
            saved.applyServerVitals(77, 22);
            int itemId = saved.dropItem("药水", 1, first.playerTileX(), first.playerTileY());
            assertTrue(saved.pickup(itemId));
            assertEquals(1, saved.inventoryCount("药水"));
        }

        try (Mir2WorldScene restored = Mir2WorldScene.openBiqi(paths, hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            restored.restoreCombatWorld(saved);
            assertEquals(2, restored.playerTileX());
            assertEquals(1, restored.playerTileY());
            assertEquals(0, restored.playerDirection());
            assertEquals(77, restored.combatWorld().player().hp);
            assertEquals(22, restored.combatWorld().player().mp);
            assertEquals(18, restored.combatWorld().monster(monsterId).hp);
            assertEquals(monsterId, restored.combatWorld().selectedMonsterId());
            assertEquals(1, restored.combatWorld().inventoryCount("药水"));
        }
    }

    @Test public void mapTapSelectsNearbyMockMonsterAndAttackDamagesIt() throws Exception {
        Mir2ResourcePaths paths = resources();
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld(paths));
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(paths, hero, 4, 128,
                session.worldSpawnX(), session.worldSpawnY(), session.worldDirection())) {
            int monsterId = world.combatWorld().spawnMonster("稻草人", 28, 3, 2, 25);
            int selected = world.selectMonsterAtWorld(3 * 48f + 24f, 2 * 32f + 16f, 1);
            assertEquals(monsterId, selected);
            assertEquals(monsterId, world.combatWorld().selectedMonsterId());
            assertTrue(world.buildCommands().stream().anyMatch(command ->
                    command.pass() == SceneRenderer.Pass.OVERLAY));
            assertTrue(world.attack(Mir2LocalProtocolServer.CM_HIT, 4, session));
            assertEquals(18, world.combatWorld().monster(monsterId).hp);
            assertNotNull(world.combatWorld().selectedMonster());
        }
    }

    @Test public void serverMoveFailRestoresAuthoritativePlayerTileAndFacing() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            assertTrue(world.move(2));
            assertEquals(3, world.playerTileX());
            world.applyServerMoveFail(2, 2, 4);
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(4, world.playerDirection());
            assertEquals(Mir2PlayerController.Motion.STAND, world.playerMotion());
        }
    }

    @Test public void movementAcknowledgementUsesRunModeCapturedWhenRequestWasSent() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        final Mir2WorldScene[] sceneRef = new Mir2WorldScene[1];
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                assertEquals(2, direction);
                assertFalse(run);
                sceneRef[0].toggleRunMode();
                return new Mir2SessionResponse(Mir2LocalProtocolServer.SM_WALK,
                        1, 3, 2, direction, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            sceneRef[0] = world;
            assertTrue(world.move(2, backend));
            assertTrue(world.isRunMode());
            assertEquals(3, world.playerTileX());
            assertEquals(2, world.playerTileY());
        }
    }

    @Test public void worldMovementCanUseAnInjectedSessionBackend() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                assertEquals(2, direction);
                assertFalse(run);
                assertNotNull(collision);
                return new Mir2SessionResponse(Mir2LocalProtocolServer.SM_WALK,
                        1, 3, 2, direction, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            assertTrue(world.move(2, backend));
            assertEquals(3, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(168f, world.camera().centerWorldX(), 0.01f);
            assertEquals(1, world.consumeFootstepSoundIndex());
            assertEquals(-1, world.consumeFootstepSoundIndex());
        }
    }

    @Test public void injectedBackendNullMoveResponseFailsWithoutAdvancingPlayerOrCamera() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                return null;
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            float beforeX = world.camera().centerWorldX();
            float beforeY = world.camera().centerWorldY();
            try {
                world.move(2, backend);
                fail("null movement response must be rejected");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("returned no response"));
            }
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(beforeX, world.camera().centerWorldX(), 0.001f);
            assertEquals(beforeY, world.camera().centerWorldY(), 0.001f);
        }
    }

    @Test public void injectedBackendMoveFailureDoesNotAdvancePlayerOrCamera() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                return new Mir2SessionResponse(Mir2LocalProtocolServer.SM_MOVE_FAIL,
                        1, 99, 99, direction, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            float beforeX = world.camera().centerWorldX();
            float beforeY = world.camera().centerWorldY();
            assertFalse(world.move(2, backend));
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(beforeX, world.camera().centerWorldX(), 0.001f);
            assertEquals(beforeY, world.camera().centerWorldY(), 0.001f);
        }
    }

    @Test public void rejectsGateMovementAcknowledgementForDifferentDirection() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                assertEquals(2, direction);
                return new Mir2SessionResponse(Mir2LocalProtocolServer.SM_WALK,
                        1, 2, 3, 4, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            float beforeX = world.camera().centerWorldX();
            float beforeY = world.camera().centerWorldY();
            try {
                world.move(2, backend);
                fail("gate acknowledgement for another direction must be rejected");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("direction does not match request"));
            }
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(beforeX, world.camera().centerWorldX(), 0.001f);
            assertEquals(beforeY, world.camera().centerWorldY(), 0.001f);
        }
    }

    @Test public void rejectsOutOfBoundsAuthoritativeMovementCoordinates() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) { return null; }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) { return null; }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 0; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) { return null; }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() { return new Mir2SessionResponse[0]; }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                return new Mir2SessionResponse(Mir2LocalProtocolServer.SM_WALK,
                        1, 999, 999, direction, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
        };
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            float beforeX = world.camera().centerWorldX();
            float beforeY = world.camera().centerWorldY();
            try {
                world.move(2, backend);
                fail("out-of-bounds gate coordinates must be rejected");
            } catch (java.io.IOException expected) {
                assertTrue(expected.getMessage().contains("does not match a walkable gate path"));
            }
            assertEquals(2, world.playerTileX());
            assertEquals(2, world.playerTileY());
            assertEquals(beforeX, world.camera().centerWorldX(), 0.001f);
            assertEquals(beforeY, world.camera().centerWorldY(), 0.001f);
        }
    }

    @Test public void seededMockWorldUsesOriginalStrawmanAndBaseNpcFramesWhenAvailable() throws Exception {
        Mir2ResourcePaths paths = resources();
        writeLibrary(paths.data().toPath(), "Mon3", 2561, 2560);
        writeLibrary(paths.data().toPath(), "Npc", 1, 0);
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(paths, character, 4, 128)) {
            SceneRenderer renderer = new SceneRenderer();
            CountingRenderTarget baseline = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), baseline);

            world.seedLocalMockScenario();
            CountingRenderTarget withEntities = new CountingRenderTarget();
            renderer.render(world.buildCommands(), world.camera(), withEntities);
            assertEquals("the strawman and mock guard should use original WZL frames",
                    baseline.frameDraws + 2, withEntities.frameDraws);
        }
    }

    @Test public void localMockScenarioSeedsOnlyWalkableEntitiesAndIsIdempotent() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            world.seedLocalMockScenario();
            int monsters = world.combatWorld().monsters().size();
            int items = world.combatWorld().groundItems().size();
            int npcs = world.combatWorld().npcs().size();
            assertTrue(monsters > 0);
            assertTrue(items > 0);
            assertTrue(npcs > 0);
            assertEquals(18, world.combatWorld().monsters().get(0).race);
            assertEquals(27, world.combatWorld().monsters().get(0).appearance);
            assertEquals(52, world.combatWorld().monsters().get(1).race);
            assertEquals(0, world.combatWorld().monsters().get(1).appearance);
            for (Mir2CombatWorld.Actor monster : world.combatWorld().monsters()) {
                assertTrue(world.mapWidth() > monster.tileX);
                assertTrue(world.mapHeight() > monster.tileY);
            }
            world.seedLocalMockScenario();
            assertEquals(monsters, world.combatWorld().monsters().size());
            assertEquals(items, world.combatWorld().groundItems().size());
            assertEquals(npcs, world.combatWorld().npcs().size());
        }
    }

    @Test public void seededMockWorldSupportsTargetedAttackSkillPickupAndNpcDialogue() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            assertTrue(world.combatWorld().monsters().isEmpty());
            world.seedLocalMockScenario();
            Mir2CombatWorld.Actor target = world.combatWorld().monsters().get(0);
            float targetX = target.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
            float targetY = target.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
            assertEquals(target.id, world.selectMonsterAtWorld(targetX, targetY, 1));
            assertTrue(world.attackSelectedMonster(Mir2LocalProtocolServer.CM_HIT));
            assertEquals(target.hp - 10, world.combatWorld().monster(target.id).hp);
            assertTrue(world.castMockSkill(Mir2CombatWorld.SKILL_FIREBALL, target.id, 100));
            assertEquals(Math.max(0, target.hp - 38), world.combatWorld().monster(target.id).hp);

            Mir2CombatWorld.GroundItem item = world.combatWorld().groundItems().get(0);
            assertTrue(world.pickupGroundItem(item.id));
            assertEquals(item.count, world.combatWorld().inventoryCount(item.name));
            Mir2CombatWorld.Npc npc = world.combatWorld().npcs().get(0);
            assertNotNull(world.talkToNpc(npc.id));
        }
    }

    @Test public void rendersOriginalStrawmanAndDeerSpritesFromMonLibrariesWhenVerifiedFramesExist() throws Exception {
        Mir2ResourcePaths paths = resources();
        writeLibrary(paths.data().toPath(), "Mon3", 2561, 2560);
        writeLibrary(paths.data().toPath(), "Mon1", 41, 40);
        try (Mir2AssetStore store = new Mir2AssetStore(paths, 4, 8)) {
            WzlWzxLibrary.Frame strawman = store.readFrame("Mon3.wzl", 2560);
            assertNotNull("Mon3 WZL strawman frame 2560 must be readable", strawman);
            assertEquals(2560, strawman.index);
            WzlWzxLibrary.Frame deer = store.readFrame("Mon1.wzl", 40);
            assertNotNull("Mon1 WZL MA19 deer frame 40 must be readable", deer);
            assertEquals(40, deer.index);
        }
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(paths, character, 4, 128)) {
            world.seedLocalMockScenario();
            java.util.List<Integer> drawnFrames = new java.util.ArrayList<>();
            SceneRenderer.DrawSurface surface = new SceneRenderer.DrawSurface() {
                @Override public void fillRect(float l,float t,float r,float b,int color) { }
                @Override public void strokeRect(float l,float t,float r,float b,int color,float width) { }
                @Override public void line(float x1,float y1,float x2,float y2,int color,float width) { }
                @Override public void text(String value,float x,float y,float size,int color) { }
                @Override public void circle(float x,float y,float radius,int color,float width) { }
                @Override public void drawFrame(WzlWzxLibrary.Frame frame,float x,float y) {
                    drawnFrames.add(frame.index);
                }
                @Override public void drawFrameScaled(WzlWzxLibrary.Frame frame,float x,float y,float sx,float sy) {
                    drawnFrames.add(frame.index);
                }
                @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame frame,float x,float y,float sx,float sy) {
                    drawnFrames.add(frame.index);
                }
            };
            SceneRenderer.RenderTarget target = new SceneRenderer.RenderTarget() {
                @Override public void beginPass(SceneRenderer.Pass pass) { }
                @Override public void applyCamera(CameraSystem camera) { }
                @Override public void clearCamera() { }
                @Override public SceneRenderer.DrawSurface drawSurface() { return surface; }
                @Override public void endFrame() { }
            };
            new SceneRenderer().render(world.buildCommands(), world.camera(), target);
            assertTrue("verified Mon3 strawman frame must be rendered; actual frames=" + drawnFrames,
                    drawnFrames.contains(2560));
            assertTrue("verified Mon1 MA19 deer frame must be rendered; actual frames=" + drawnFrames,
                    drawnFrames.contains(40));
        }
    }

    @Test public void nearestDoorUsesServerDoorIdAndIgnoresOpenOrLockedDoors() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resourcesWithDoor(), character, 4, 128)) {
            int x = world.playerTileX() + 1;
            int y = world.playerTileY();
            world.updateServerDoor(1, x, y, false, false);
            Mir2WorldScene.DoorState nearest = world.nearestServerDoor(1);
            assertNotNull(nearest);
            assertEquals(1, nearest.id);
            assertEquals(x, nearest.tileX);
            world.noteDoorOpenRequest(nearest);
            world.markPendingDoorLocked();
            assertNull(world.nearestServerDoor(1));
            world.updateServerDoor(1, x, y, true, false);
            assertNull(world.nearestServerDoor(1));
            world.updateServerDoor(1, x, y, false, false);
            assertNotNull(world.nearestServerDoor(1));
        }
    }

    @Test public void ignoresServerDoorStateWhenDoorIdDoesNotMatchMapCell() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resourcesWithDoor(), character, 4, 128)) {
            int x = world.playerTileX() + 1;
            int y = world.playerTileY();
            world.updateServerDoor(99, x, y, false, false);
            Mir2WorldScene.DoorState nearest = world.nearestServerDoor(1);
            assertNotNull(nearest);
            assertEquals("MAP door-group ID remains authoritative", 1, nearest.id);
            assertEquals(x, nearest.tileX);
            assertEquals(y, nearest.tileY);
        }
    }

    @Test public void successfulDoorReplyClearsPendingLockAttribution() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resourcesWithDoor(), character, 4, 128)) {
            int x = world.playerTileX() + 1;
            int y = world.playerTileY();
            world.updateServerDoor(1, x, y, false, false);
            Mir2WorldScene.DoorState door = world.nearestServerDoor(1);
            assertNotNull(door);
            world.noteDoorOpenRequest(door);
            world.updateServerDoor(x, y, true);
            world.updateServerDoor(x, y, false);
            world.markPendingDoorLocked();
            assertNotNull("a late lock packet must not relock a door after its open reply cleared the request",
                    world.nearestServerDoor(1));
        }
    }

    @Test public void walkRunAndCameraFollowUseMapCollision() throws Exception {
        Mir2MockLoginSession.CharacterInfo character = new Mir2MockLoginSession.CharacterInfo(
                "mock-1", "Hero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        try (Mir2WorldScene world = Mir2WorldScene.openBiqi(resources(), character, 4, 128)) {
            assertTrue(world.move(2));
            assertEquals(3, world.playerTileX());
            assertEquals(3, world.combatWorld().player().tileX);
            assertEquals(168f, world.camera().centerWorldX(), 0.01f);
            int monster = world.combatWorld().spawnMonster("稻草人", 18, 2, 2, 5);
            assertTrue(world.combatWorld().attack(monster, Mir2CombatWorld.ATTACK_HEAVY));
            assertEquals(0, world.combatWorld().monster(monster).hp);
            assertEquals(5, world.combatWorld().player().experience);
            world.toggleRunMode();
            assertTrue(world.isRunMode());
            assertFalse(world.move(2));
            assertEquals(3, world.playerTileX());
        }
    }
}
