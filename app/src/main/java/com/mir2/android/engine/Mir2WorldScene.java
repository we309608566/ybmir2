package com.mir2.android.engine;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.HashMap;
import java.util.Map;


/** BiQi world scene joining the original MAP renderer, human sprites and local movement. */
public final class Mir2WorldScene implements Closeable {
    private final Mir2WorldMapRuntime mapRuntime;
    private final Mir2MapFile collisionMapFile;
    private final Mir2MapCollision collision;
    private final Mir2PlayerController player;
    private final String mapName;
    private Mir2CombatWorld combatWorld;
    private final CameraSystem camera;
    private final Mir2MagicEffectManager magicEffects = new Mir2MagicEffectManager();
    private final Mir2MapEventManager mapEvents = new Mir2MapEventManager();
    private final Deque<Mir2MagicFireEventDecoder.Event> pendingServerMagicFire = new ArrayDeque<>();
    private final Map<Long, DoorState> serverDoors = new HashMap<>();
    private long pendingDoorKey = Long.MIN_VALUE;

    public static final class DoorState {
        public final int id;
        public final int tileX;
        public final int tileY;
        public final boolean open;
        public final boolean locked;
        private DoorState(int id, int tileX, int tileY, boolean open, boolean locked) {
            this.id = id; this.tileX = tileX; this.tileY = tileY;
            this.open = open; this.locked = locked;
        }
    }
    private boolean runMode;
    private int lastFootstepSoundIndex = -1;
    private boolean nextFootstepLeft = true;
    private float joystickOffsetX;
    private float joystickOffsetY;
    private boolean closed;

    private Mir2WorldScene(Mir2WorldMapRuntime mapRuntime, Mir2MapFile collisionMapFile,
                           Mir2PlayerController player, String mapName) {
        this.mapRuntime = mapRuntime;
        this.collisionMapFile = collisionMapFile;
        this.collision = new Mir2MapCollision(collisionMapFile);
        this.player = player;
        this.mapName = mapName.trim();
        this.combatWorld = new Mir2CombatWorld(player.tileX(), player.tileY(), 100, 50,
                mapRuntime.mapWidth(), mapRuntime.mapHeight(), this.mapName);
        this.combatWorld.movePlayer(player.tileX(), player.tileY(), player.direction());
        this.camera = new CameraSystem(player.worldX(), player.worldY());
    }

    public static Mir2WorldScene openBiqi(Mir2ResourcePaths paths, Mir2MockLoginSession.CharacterInfo character,
                                          int maxOpenLibraries, int maxCachedFrames) throws IOException {
        return openBiqi(paths, character, maxOpenLibraries, maxCachedFrames, -1, -1, 4);
    }

    public static Mir2WorldScene openBiqi(Mir2ResourcePaths paths, Mir2MockLoginSession.CharacterInfo character,
                                          int maxOpenLibraries, int maxCachedFrames,
                                          int serverSpawnX, int serverSpawnY, int serverDirection) throws IOException {
        return openMap(paths, "Biqi", character, maxOpenLibraries, maxCachedFrames,
                serverSpawnX, serverSpawnY, serverDirection);
    }

    public static Mir2WorldScene openMap(Mir2ResourcePaths paths, String serverMapName,
                                         Mir2MockLoginSession.CharacterInfo character,
                                         int maxOpenLibraries, int maxCachedFrames,
                                         int serverSpawnX, int serverSpawnY, int serverDirection) throws IOException {
        return openMap(paths, serverMapName, character, maxOpenLibraries, maxCachedFrames,
                serverSpawnX, serverSpawnY, serverDirection, 0, 0, 0, character.gender.ordinal());
    }

    public static Mir2WorldScene openMap(Mir2ResourcePaths paths, String serverMapName,
                                         Mir2MockLoginSession.CharacterInfo character,
                                         int maxOpenLibraries, int maxCachedFrames,
                                         int serverSpawnX, int serverSpawnY, int serverDirection,
                                         int serverDress, int serverHair, int serverWeapon) throws IOException {
        return openMap(paths, serverMapName, character, maxOpenLibraries, maxCachedFrames,
                serverSpawnX, serverSpawnY, serverDirection, serverDress, serverHair,
                serverWeapon, character.gender.ordinal());
    }

    public static Mir2WorldScene openMap(Mir2ResourcePaths paths, String serverMapName,
                                         Mir2MockLoginSession.CharacterInfo character,
                                         int maxOpenLibraries, int maxCachedFrames,
                                         int serverSpawnX, int serverSpawnY, int serverDirection,
                                         int serverDress, int serverHair, int serverWeapon, int serverGender) throws IOException {
        if (paths == null || character == null || serverMapName == null || serverMapName.trim().isEmpty()) {
            throw new IllegalArgumentException("paths, server map name and character are required");
        }
        if (serverDirection < 0 || serverDirection > 7 || serverGender < 0 || serverGender > 1
                || serverDress < 0 || serverHair < 0 || serverWeapon < 0) {
            throw new IllegalArgumentException("invalid SM_LOGON direction or appearance");
        }
        // SM_LOGON coordinates are a pair: accepting only X or only Y would
        // silently combine server state with a locally guessed spawn tile.
        if ((serverSpawnX == -1) != (serverSpawnY == -1)
                || serverSpawnX < -1 || serverSpawnY < -1) {
            throw new IllegalArgumentException("server spawn coordinates must both be supplied or both be omitted");
        }
        Mir2MapCatalog.Entry biqi = new Mir2MapCatalog(paths).findByServerMapName(serverMapName);
        Mir2WorldMapRuntime runtime = Mir2WorldMapRuntime.open(paths, biqi.file,
                new Mir2OriginalMapFrameResolver(), maxOpenLibraries, maxCachedFrames);
        Mir2MapFile collisionFile = null;
        try {
            collisionFile = Mir2MapFile.open(biqi.file);
            if (serverSpawnX >= 0
                    && (serverSpawnX >= biqi.width || serverSpawnY >= biqi.height)) {
                throw new IOException("server-provided spawn tile is outside map bounds: "
                        + serverSpawnX + "," + serverSpawnY + " ("
                        + biqi.width + "x" + biqi.height + ")");
            }
            int spawnX = serverSpawnX >= 0
                    ? serverSpawnX : Math.min(Math.max(1, biqi.width / 2), biqi.width - 1);
            int spawnY = serverSpawnY >= 0
                    ? serverSpawnY : Math.min(Math.max(1, biqi.height / 2), biqi.height - 1);
            Mir2MapCollision collision = new Mir2MapCollision(collisionFile);
            if (!collision.canWalkAt(spawnX * 48f + 24f, spawnY * 32f + 16f)) {
                if (serverSpawnX >= 0 && serverSpawnY >= 0) {
                    throw new IOException("server-provided spawn tile is blocked: " + spawnX + "," + spawnY);
                }
                int[] safe = findWalkable(collision, biqi.width, biqi.height);
                if (safe == null) throw new IOException("BiQi map has no walkable spawn tile");
                spawnX = safe[0];
                spawnY = safe[1];
            }
            if (serverDress < 0 || serverHair < 0 || serverWeapon < 0
                    || serverGender < 0 || serverGender > 1) {
                throw new IOException("invalid server character appearance");
            }
            Mir2PlayerController player = new Mir2PlayerController(
                    spawnX, spawnY, serverDirection, serverDress, serverWeapon, serverHair, serverGender);
            return new Mir2WorldScene(runtime, collisionFile, player, serverMapName);
        } catch (Throwable error) {
            if (collisionFile != null) {
                try { collisionFile.close(); } catch (IOException ignored) { }
            }
            try { runtime.close(); } catch (IOException ignored) { }
            if (error instanceof IOException) throw (IOException) error;
            if (error instanceof RuntimeException) throw (RuntimeException) error;
            throw new IOException("Unable to initialize BiQi world scene", error);
        }
    }

    /** Chooses the local mock server's spawn from the actual external MAP collision data. */
    public static int[] findWalkableSpawn(Mir2ResourcePaths paths, String serverMapName) throws IOException {
        if (paths == null || serverMapName == null || serverMapName.trim().isEmpty()) {
            throw new IllegalArgumentException("resource paths and server map name are required");
        }
        Mir2MapCatalog.Entry entry = new Mir2MapCatalog(paths).findByServerMapName(serverMapName);
        try (Mir2MapFile map = Mir2MapFile.open(entry.file)) {
            int[] spawn = findWalkable(new Mir2MapCollision(map), entry.width, entry.height);
            if (spawn == null) throw new IOException("server cannot find a walkable spawn in map " + serverMapName);
            return spawn;
        }
    }

    private static int[] findWalkable(Mir2MapCollision collision, int width, int height) throws IOException {
        int centerX = width / 2;
        int centerY = height / 2;
        int maxRadius = Math.max(width, height);
        for (int radius = 0; radius < maxRadius; radius++) {
            for (int x = Math.max(0, centerX - radius); x <= Math.min(width - 1, centerX + radius); x++) {
                for (int y = Math.max(0, centerY - radius); y <= Math.min(height - 1, centerY + radius); y++) {
                    if (Math.max(Math.abs(x - centerX), Math.abs(y - centerY)) != radius) continue;
                    if (collision.canWalkAt(x * 48f + 24f, y * 32f + 16f)) return new int[]{x, y};
                }
            }
        }
        return null;
    }

    public synchronized List<SceneRenderer.DrawCommand> buildCommands() throws IOException {
        ensureOpen();
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>(mapRuntime.visibleCommands(camera));
        final float playerX = player.worldX();
        final float playerY = player.worldY();
        // Match the bottom edge of the player's map cell. playerY is the cell center,
        // while map-object commands sort at cellTop + CELL_HEIGHT.
        final float sortY = playerY + Mir2MapScene.CELL_HEIGHT / 2f;
        WzlWzxLibrary.Frame body = mapRuntime.readFrame("Hum.wzl", player.bodyFrameIndex());
        commands.add(frameCommand(body, playerX, playerY, sortY));

        int hairIndex = player.hairFrameIndex();
        if (hairIndex >= 0) {
            try {
                WzlWzxLibrary.Frame hair = mapRuntime.readFrame("Hair.wzl", hairIndex);
                if (hair != null) commands.add(frameCommand(hair, playerX, playerY, sortY));
            } catch (IOException | IndexOutOfBoundsException optionalHairMissing) {
                // Hair is an optional visual layer; body frame remains authoritative.
            }
        }
        int weaponIndex = player.weaponFrameIndex();
        if (weaponIndex >= 0) {
            try {
                WzlWzxLibrary.Frame weapon = mapRuntime.readFrame("Weapon.wzl", weaponIndex);
                if (weapon != null) commands.add(frameCommand(weapon, playerX, playerY, sortY));
            } catch (IOException | IndexOutOfBoundsException optionalWeaponMissing) {
                // Weapon is optional for the default mock character.
            }
        }
        for (Mir2CombatWorld.RemoteHuman remote : combatWorld.remoteHumans()) {
            Mir2PlayerController controller = remote.controller();
            float remoteX = controller.worldX();
            float remoteY = controller.worldY();
            float remoteSortY = remoteY + Mir2MapScene.CELL_HEIGHT / 2f;
            try {
                WzlWzxLibrary.Frame remoteBody = mapRuntime.readFrame(
                        "Hum.wzl", controller.bodyFrameIndex());
                if (remoteBody != null) {
                    commands.add(frameCommand(remoteBody, remoteX, remoteY, remoteSortY));
                }
            } catch (IOException | IndexOutOfBoundsException missingRemoteBody) {
                // Preserve other actors if this archive lacks the selected human frame.
            }
            int remoteHairIndex = controller.hairFrameIndex();
            if (remoteHairIndex >= 0) {
                try {
                    WzlWzxLibrary.Frame remoteHair = mapRuntime.readFrame("Hair.wzl", remoteHairIndex);
                    if (remoteHair != null) commands.add(frameCommand(remoteHair, remoteX, remoteY, remoteSortY));
                } catch (IOException | IndexOutOfBoundsException missingRemoteHair) { }
            }
            int remoteWeaponIndex = controller.weaponFrameIndex();
            if (remoteWeaponIndex >= 0) {
                try {
                    WzlWzxLibrary.Frame remoteWeapon = mapRuntime.readFrame("Weapon.wzl", remoteWeaponIndex);
                    if (remoteWeapon != null) commands.add(frameCommand(remoteWeapon, remoteX, remoteY, remoteSortY));
                } catch (IOException | IndexOutOfBoundsException missingRemoteWeapon) { }
            }
            commands.add(new SceneRenderer.DrawCommand() {
                @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                @Override public float worldY() { return remoteSortY; }
                @Override public void draw(SceneRenderer.RenderContext context) {
                    context.surface().text(remote.name(), remoteX + 12, remoteY - 24, 10, 0xffe0f2f1);
                }
            });
            if (remote.hasServerVitals()) {
                commands.add(remoteHumanHealthCommand(remote, remoteSortY));
            }
        }
        for (Mir2CombatWorld.Actor monster : combatWorld.monsters()) {
            Mir2MonsterSpriteResolver.FrameRef sprite = Mir2MonsterSpriteResolver.resolve(
                    monster.race, monster.appearance, monster.direction, monster.action, monster.animationFrame);
            WzlWzxLibrary.Frame monsterFrame = null;
            if (sprite != null) {
                try {
                    monsterFrame = mapRuntime.readFrame(sprite.libraryPath, sprite.frameIndex);
                } catch (IOException | IndexOutOfBoundsException missingOriginalMonsterFrame) {
                    // Keep the explicit local marker when this resource set lacks the verified sprite.
                }
            }
            if (monsterFrame != null) {
                float x = monster.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                float y = monster.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                commands.add(frameCommand(monsterFrame, x, y,
                        monster.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT));
                if (monster.hasServerVitals) commands.add(monsterHealthCommand(monster));
            } else {
                commands.add(entityCommand(monster.name, monster.tileX, monster.tileY, 0xffd32f2f,
                        monster.hp, monster.hasServerVitals ? monster.maxHp : 0, monster.alive));
            }
        }
        for (Mir2CombatWorld.GroundItem item : combatWorld.groundItems()) {
            WzlWzxLibrary.Frame itemFrame = null;
            Mir2GroundItemSpriteResolver.FrameRef itemSprite =
                    Mir2GroundItemSpriteResolver.resolve(item.lookIndex);
            if (itemSprite != null) {
                try {
                    itemFrame = mapRuntime.readFrame(itemSprite.libraryPath, itemSprite.frameIndex);
                } catch (IOException | IndexOutOfBoundsException missingOriginalItemFrame) {
                    // Keep the local marker when this resource set lacks the requested item look.
                }
            }
            if (itemFrame != null) {
                float x = item.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                float y = item.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                commands.add(frameCommand(itemFrame, x, y,
                        item.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT));
            } else {
                commands.add(new SceneRenderer.DrawCommand() {
                    @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                    @Override public float worldY() { return item.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT; }
                    @Override public void draw(SceneRenderer.RenderContext context) {
                        float x = item.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                        float y = item.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                        SceneRenderer.DrawSurface surface = context.surface();
                        surface.fillRect(x - 5, y - 5, x + 5, y + 5, 0xffffd54f);
                        surface.strokeRect(x - 5, y - 5, x + 5, y + 5, 0xff5d4037, 1);
                        surface.text(item.name + (item.count > 1 ? " x" + item.count : ""),
                                x + 8, y - 4, 10, 0xfffff59d);
                    }
                });
            }
        }
        for (Mir2CombatWorld.Npc npc : combatWorld.npcs()) {
            WzlWzxLibrary.Frame npcFrame = null;
            Mir2NpcSpriteResolver.FrameRef npcSprite = Mir2NpcSpriteResolver.resolve(npc.appearance, npc.direction, npc.animationFrame());
            if (npcSprite != null) {
                try {
                    npcFrame = mapRuntime.readFrame(npcSprite.libraryPath, npcSprite.frameIndex);
                } catch (IOException | IndexOutOfBoundsException missingOriginalNpcFrame) {
                    // Keep the local marker when this resource set lacks the requested NPC appearance.
                }
            }
            if (npcFrame != null) {
                final WzlWzxLibrary.Frame resolvedNpcFrame = npcFrame;
                float x = npc.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                float y = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                final float npcSortY = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT;
                if (npcSprite.additive) {
                    // Delphi TNpcActor.GetNPCBodyImage returns nil for appearances
                    // 42..47; these are effect-only actors, not a body plus overlay.
                    final float drawX = x + npcSprite.anchorOffsetX;
                    final float drawY = y + npcSprite.anchorOffsetY;
                    commands.add(new SceneRenderer.DrawCommand() {
                        @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                        @Override public float worldY() { return npcSortY; }
                        @Override public void draw(SceneRenderer.RenderContext context) {
                            context.surface().drawFrameAdditiveScaled(resolvedNpcFrame, drawX, drawY, 1f, 1f);
                        }
                    });
                } else {
                    commands.add(frameCommand(resolvedNpcFrame, x, y, npcSortY));
                }
            } else {
                commands.add(new SceneRenderer.DrawCommand() {
                    @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
                    @Override public float worldY() { return npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT; }
                    @Override public void draw(SceneRenderer.RenderContext context) {
                        float x = npc.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                        float y = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                        SceneRenderer.DrawSurface surface = context.surface();
                        surface.circle(x, y, 9, 0xff42a5f5, 2);
                        surface.text(npc.name, x + 12, y - 8, 11, 0xff90caf9);
                    }
                });
            }
            if (npc.hasServerVitals()) {
                commands.add(npcHealthCommand(npc));
            }
        }
        final Mir2CombatWorld.Actor selectedMonster = combatWorld.selectedMonster();
        commands.add(new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                if (selectedMonster == null) return;
                SceneRenderer.DrawSurface surface = context.surface();
                surface.fillRect(190, 12, 430, 52, 0xbb202020);
                surface.strokeRect(190, 12, 430, 52, 0xffc6a15b, 1);
                surface.text(selectedMonster.name + "  " + selectedMonster.hp + "/" + selectedMonster.maxHp,
                        202, 34, 13, 0xffffffff);
                surface.fillRect(202, 40, 418, 47, 0xff4b2525);
                float ratio = selectedMonster.maxHp <= 0 ? 0f
                        : Math.max(0f, Math.min(1f, selectedMonster.hp / (float) selectedMonster.maxHp));
                surface.fillRect(202, 40, 202 + 216 * ratio, 47, 0xffb23b32);
            }
        });
        commands.add(new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                SceneRenderer.DrawSurface surface = context.surface();
                // Mobile-only input overlay; it does not replace any original game artwork.
                surface.circle(78, 390, 54, 0x99505050, 3);
                surface.line(78, 342, 78, 438, 0x99eceff1, 1);
                surface.line(30, 390, 126, 390, 0x99eceff1, 1);
                surface.circle(78 + joystickOffsetX, 390 + joystickOffsetY,
                        18, 0xccb0bec5, 2);
                surface.fillRect(538, 110, 630, 172, 0xdd455a64);
                surface.strokeRect(538, 110, 630, 172, 0xffeceff1, 2);
                surface.text("背包", 565, 148, 16, 0xffffffff);
                surface.fillRect(538, 180, 630, 242, 0xdd455a64);
                surface.strokeRect(538, 180, 630, 242, 0xffeceff1, 2);
                surface.text("交互", 565, 218, 16, 0xffffffff);
                surface.fillRect(538, 250, 630, 312, 0xdd455a64);
                surface.strokeRect(538, 250, 630, 312, 0xffeceff1, 2);
                surface.text("技能", 565, 288, 16, 0xffffffff);
                surface.fillRect(538, 320, 630, 382, 0xdd8d6e63);
                surface.strokeRect(538, 320, 630, 382, 0xffeceff1, 2);
                surface.text("攻击", 565, 358, 16, 0xffffffff);
                surface.fillRect(538, 400, 630, 462, runMode ? 0xdd8d6e63 : 0xdd37474f);
                surface.strokeRect(538, 400, 630, 462, 0xffeceff1, 2);
                surface.text(runMode ? "跑步" : "行走", 565, 438, 16, 0xffffffff);
                Mir2CombatWorld.PlayerState status = combatWorld.player();
                surface.text("HP " + status.hp + "/" + status.maxHp + "  MP " + status.mp + "/" + status.maxMp
                        + "  Lv." + status.level, 12, 24, 13, 0xffffffff);
                surface.text("经验 " + status.experience + "  金币 " + status.gold,
                        12, 43, 11, 0xffffe082);
                surface.text("负重 " + status.weight + "  装备 " + status.wearWeight
                        + "  手持 " + status.handWeight, 12, 60, 10, 0xffd7e5f5);
                if (status.subAbilityKnown) {
                    surface.text("抗魔 " + status.antiMagic + "  体力 " + status.hitPoint
                            + "  攻速 " + status.speedPoint + "  抗毒 " + status.antiPoison
                            + "  毒恢 " + status.poisonRecover + "  HP恢 " + status.healthRecover
                            + "  MP恢 " + status.spellRecover, 12, 75, 9, 0xffc5d8e8);
                }

            }
        });
        magicEffects.appendDrawCommands(commands, mapRuntime);
        mapEvents.appendDrawCommands(commands, mapRuntime);
        return commands;
    }

    private SceneRenderer.DrawCommand npcHealthCommand(Mir2CombatWorld.Npc npc) {
        final float x = npc.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
        final float y = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
        final int hp = npc.hp();
        final int maxHp = Math.max(1, npc.maxHp());
        final float sortY = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT;
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() { return sortY; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                float ratio = Math.max(0f, Math.min(1f, hp / (float) maxHp));
                SceneRenderer.DrawSurface surface = context.surface();
                surface.fillRect(x - 12, y - 22, x + 12, y - 19, 0xff5d2020);
                if (ratio > 0f) {
                    surface.fillRect(x - 12, y - 22, x - 12 + 24f * ratio, y - 19, 0xff66bb6a);
                }
            }
        };
    }

    private SceneRenderer.DrawCommand remoteHumanHealthCommand(
            Mir2CombatWorld.RemoteHuman human, float sortY) {
        final float x = human.controller().worldX();
        final float y = human.controller().worldY();
        final int hp = human.hp();
        final int maxHp = Math.max(1, human.maxHp());
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() { return sortY; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                float ratio = Math.max(0f, Math.min(1f, hp / (float) maxHp));
                SceneRenderer.DrawSurface surface = context.surface();
                surface.fillRect(x - 12, y - 22, x + 12, y - 19, 0xff5d2020);
                if (ratio > 0f) {
                    surface.fillRect(x - 12, y - 22, x - 12 + 24f * ratio, y - 19, 0xff66bb6a);
                }
            }
        };
    }

    private SceneRenderer.DrawCommand monsterHealthCommand(Mir2CombatWorld.Actor monster) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() {
                return monster.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT;
            }
            @Override public void draw(SceneRenderer.RenderContext context) {
                float x = monster.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                float y = monster.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                float width = 24f * monster.hp / (float) Math.max(1, monster.maxHp);
                SceneRenderer.DrawSurface surface = context.surface();
                surface.fillRect(x - 12, y - 22, x + 12, y - 19, 0xff5d2020);
                if (monster.alive && width > 0) {
                    surface.fillRect(x - 12, y - 22, x - 12 + width, y - 19, 0xffef5350);
                }
            }
        };
    }

    private static SceneRenderer.DrawCommand entityCommand(String name, int tileX, int tileY,
                                                              int color, int hp, int maxHp, boolean alive) {
        final float x = tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
        final float y = tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() { return tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                SceneRenderer.DrawSurface surface = context.surface();
                surface.circle(x, y, 9, alive ? color : 0xff616161, 2);
                surface.text(name, x + 12, y - 9, 11, 0xffffeeee);
                if (maxHp > 0 && alive) {
                    float width = 30f;
                    surface.fillRect(x - width / 2, y - 19, x + width / 2, y - 15, 0xff3e2723);
                    surface.fillRect(x - width / 2, y - 19,
                            x - width / 2 + width * Math.max(0, Math.min(1, hp / (float) maxHp)),
                            y - 15, 0xff66bb6a);
                }
            }
        };
    }

    private static SceneRenderer.DrawCommand frameCommand(WzlWzxLibrary.Frame frame,
                                                           float x, float y, float sortY) {
        if (frame == null) throw new IllegalArgumentException("player frame is missing");
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() { return sortY; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                context.surface().drawFrame(frame, x, y);
            }
        };
    }

    /** Uses the injected gate backend's SM_WALK/SM_RUN response as the authoritative position. */
    public boolean move(int direction, Mir2SessionBackend backend) throws IOException {
        final boolean requestedRunMode;
        final int targetX;
        final int targetY;
        final Mir2MapCollision currentCollision;
        synchronized (this) {
            ensureOpen();
            if (backend == null) throw new IllegalArgumentException("session backend is required");
            requestedRunMode = runMode;
            targetX = player.nextTileX(direction, requestedRunMode);
            targetY = player.nextTileY(direction, requestedRunMode);
            currentCollision = collision;
        }
        // Network I/O must not hold the scene monitor: rendering, camera updates,
        // and touch handling continue while RunGate confirms this movement step.
        Mir2SessionResponse response = backend.move(
                direction, requestedRunMode, targetX, targetY, currentCollision);
        synchronized (this) {
            ensureOpen();
            return applyMovementResponse(response, direction, requestedRunMode);
        }
    }

    /** Compatibility entry point for the default local mock session. */
    public boolean move(int direction, Mir2MockLoginSession session) throws IOException {
        final boolean requestedRunMode;
        final int originX;
        final int originY;
        final int targetX;
        final int targetY;
        final Mir2MapCollision currentCollision;
        synchronized (this) {
            ensureOpen();
            if (session == null) throw new IllegalArgumentException("mock session is required");
            requestedRunMode = runMode;
            originX = player.tileX();
            originY = player.tileY();
            targetX = player.nextTileX(direction, requestedRunMode);
            targetY = player.nextTileY(direction, requestedRunMode);
            currentCollision = collision;
        }
        if (session.hasRemoteWorldEventStream()) {
            int steps = requestedRunMode ? 2 : 1;
            int stepX = (targetX - originX) / steps;
            int stepY = (targetY - originY) / steps;
            for (int step = 1; step <= steps; step++) {
                int tileX = originX + stepX * step;
                int tileY = originY + stepY * step;
                float worldX = tileX * (float) Mir2MapScene.CELL_WIDTH
                        + Mir2MapScene.CELL_WIDTH / 2f;
                float worldY = tileY * (float) Mir2MapScene.CELL_HEIGHT
                        + Mir2MapScene.CELL_HEIGHT / 2f;
                if (currentCollision.canWalkAt(worldX, worldY)) continue;
                int doorId = mapRuntime.doorGroupIdAt(tileX, tileY);
                if (doorId > 0 && !mapRuntime.isDoorOpenAt(tileX, tileY)) {
                    noteDoorOpenRequest(new DoorState(doorId, tileX, tileY, false, false));
                    session.openDoor(doorId, tileX, tileY);
                    synchronized (this) {
                        if (!closed) {
                            player.turn(direction);
                            combatWorld.movePlayer(player.tileX(), player.tileY(), player.direction());
                        }
                    }
                    return false;
                }
                break;
            }
        }
        Mir2SessionResponse response = session.move(
                direction, requestedRunMode, targetX, targetY, currentCollision);
        synchronized (this) {
            ensureOpen();
            return applyMovementResponse(response, direction, requestedRunMode);
        }
    }

    /** Faces the player toward the selected living target before a basic attack. */
    public synchronized int attackDirection() {
        Mir2CombatWorld.Actor target = combatWorld.selectedMonster();
        if (target == null || !target.alive) {
            int nearest = combatWorld.nearestMonsterId(1);
            for (Mir2CombatWorld.Actor candidate : combatWorld.monsters()) {
                if (candidate.id == nearest) { target = candidate; break; }
            }
        }
        return target == null ? player.direction()
                : Mir2PlayerController.directionToward(player.tileX(), player.tileY(),
                        target.tileX, target.tileY, player.direction());
    }

    /** Sends a basic attack without holding the scene monitor during gate I/O. */
    public boolean attack(int messageId, int direction, Mir2MockLoginSession session) throws IOException {
        final boolean applyMockDamage;
        final int tileX;
        final int tileY;
        synchronized (this) {
            ensureOpen();
            if (session == null) throw new IllegalArgumentException("session is required");
            if (player.motion() != Mir2PlayerController.Motion.STAND) return false;
            applyMockDamage = !session.hasRemoteWorldEventStream();
            tileX = player.tileX();
            tileY = player.tileY();
        }
        Mir2SessionResponse response = session.attack(messageId, tileX, tileY, direction);
        synchronized (this) {
            ensureOpen();
            return applyAttackResponse(response, messageId, direction, applyMockDamage);
        }
    }

    /** Backend-oriented attack entry point; network waits never block scene rendering. */
    public boolean attack(int messageId, int direction, Mir2SessionBackend backend) throws IOException {
        final boolean applyMockDamage;
        final int tileX;
        final int tileY;
        synchronized (this) {
            ensureOpen();
            if (backend == null) throw new IllegalArgumentException("session backend is required");
            if (player.motion() != Mir2PlayerController.Motion.STAND) return false;
            applyMockDamage = backend instanceof Mir2LocalSessionBackend;
            tileX = player.tileX();
            tileY = player.tileY();
        }
        Mir2SessionResponse response = backend.attack(messageId, tileX, tileY, direction);
        synchronized (this) {
            ensureOpen();
            return applyAttackResponse(response, messageId, direction, applyMockDamage);
        }
    }

    private boolean applyAttackResponse(Mir2SessionResponse response, int messageId, int direction,
                                        boolean applyMockDamage) throws IOException {
        if (direction < 0 || direction > 7) throw new IllegalArgumentException("direction must be 0..7");
        if (player.motion() != Mir2PlayerController.Motion.STAND) return false;
        int expected;
        if (messageId == Mir2LocalProtocolServer.CM_HIT) {
            expected = Mir2LocalProtocolServer.SM_HIT;
        } else if (messageId == Mir2LocalProtocolServer.CM_HEAVY_HIT) {
            expected = Mir2LocalProtocolServer.SM_HEAVY_HIT;
        } else {
            throw new IllegalArgumentException("unsupported attack message: " + messageId);
        }
        if (response == null) return false;
        if (response.ident != expected || response.series != direction) {
            throw new IOException("attack acknowledgement does not match requested action");
        }
        player.beginAttack(messageId, direction);
        if (applyMockDamage) {
            int targetId = combatWorld.selectedMonsterId();
            if (targetId <= 0) targetId = combatWorld.nearestMonsterId(1);
            if (targetId > 0) {
                int attackType = messageId == Mir2LocalProtocolServer.CM_HEAVY_HIT
                        ? Mir2CombatWorld.ATTACK_HEAVY : Mir2CombatWorld.ATTACK_NORMAL;
                combatWorld.attack(targetId, attackType);
            }
        }
        return true;
    }

    private boolean applyMovementResponse(Mir2SessionResponse response, int requestedDirection,
                                          boolean requestedRunMode) throws IOException {
        if (response == null) throw new IOException("movement backend returned no response");
        int expected = requestedRunMode ? Mir2LocalProtocolServer.SM_RUN : Mir2LocalProtocolServer.SM_WALK;
        if (response.ident == Mir2LocalProtocolServer.SM_MOVE_FAIL) {
            player.stop();
            return false;
        }
        if (response.ident != expected) throw new IOException("unexpected movement response: " + response.ident);
        if (requestedDirection < 0 || requestedDirection > 7 || response.series != requestedDirection) {
            throw new IOException("movement response direction does not match request: requested="
                    + requestedDirection + " acknowledged=" + response.series);
        }
        // Reject malformed acknowledgements and blocked intermediate run cells
        // before changing either the player or the camera.
        if (!player.isValidServerPosition(response.param, response.tag, response.series,
                requestedRunMode, collision)) {
            throw new IOException("movement response does not match a walkable gate path: "
                    + player.tileX() + "," + player.tileY() + " -> "
                    + response.param + "," + response.tag + " direction=" + response.series);
        }
        Mir2MapFile.MapCell stepCell = collisionMapFile.readCell(response.param, response.tag);
        lastFootstepSoundIndex = Mir2FootstepSoundSelector.soundIndex(
                Mir2FootstepSoundSelector.baseIndex(stepCell), requestedRunMode, nextFootstepLeft);
        nextFootstepLeft = !nextFootstepLeft;
        player.applyServerPosition(response.param, response.tag, response.series, requestedRunMode);
        combatWorld.movePlayer(player.tileX(), player.tileY(), player.direction());
        camera.setCenter(player.worldX(), player.worldY());
        return true;
    }

    /** Local-only movement helper retained for deterministic controller tests. */
    public synchronized boolean move(int direction) throws IOException {
        ensureOpen();
        boolean moved = player.move(direction, runMode, collision);
        if (moved) {
            combatWorld.movePlayer(player.tileX(), player.tileY(), player.direction());
            camera.setCenter(player.worldX(), player.worldY());
        }
        return moved;
    }

    /**
     * Seeds a deterministic, explicitly local-only BiQi test encounter using walkable MAP cells.
     * It is opt-in so offline scene tests and future live-server scenes remain empty by default.
     */
    public synchronized void seedLocalMockScenario() throws IOException {
        ensureOpen();
        if (!combatWorld.monsters().isEmpty() || !combatWorld.groundItems().isEmpty()
                || !combatWorld.npcs().isEmpty()) return;
        List<int[]> nearby = new ArrayList<>();
        int originX = player.tileX();
        int originY = player.tileY();
        int maxRadius = Math.min(8, Math.max(mapRuntime.mapWidth(), mapRuntime.mapHeight()));
        for (int radius = 1; radius <= maxRadius && nearby.size() < 4; radius++) {
            for (int x = Math.max(0, originX - radius);
                 x <= Math.min(mapRuntime.mapWidth() - 1, originX + radius) && nearby.size() < 4; x++) {
                for (int y = Math.max(0, originY - radius);
                     y <= Math.min(mapRuntime.mapHeight() - 1, originY + radius) && nearby.size() < 4; y++) {
                    if (Math.max(Math.abs(x - originX), Math.abs(y - originY)) != radius) continue;
                    if (!collision.canWalkAt(x * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f,
                            y * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f)) continue;
                    nearby.add(new int[]{x, y});
                }
            }
        }
        if (!nearby.isEmpty()) {
            int[] first = nearby.get(0);
            // Original MA14 race / appearance 27 maps to Mon3 frame range 2520+.
            combatWorld.spawnMonster("稻草人", 28, first[0], first[1], 25, 18, 27);
            combatWorld.dropItem("金创药", 1, first[0], first[1]);
        }
        if (nearby.size() > 1) {
            int[] second = nearby.get(1);
            // MA19 race 52 / appearance 0 resolves to the original Mon1 deer set.
            combatWorld.spawnMonster("鹿", 45, second[0], second[1], 15, 52, 0);
        }
        if (nearby.size() > 2) {
            int[] npc = nearby.get(2);
            // The local mock uses the original Npc.wzl base appearance until a server supplies a specific look index.
            combatWorld.addNpc(1, "比奇城卫兵", npc[0], npc[1], 0,
                    "欢迎来到比奇城。", java.util.Arrays.asList("城市介绍", "离开"));
        }
    }

    /**
     * Applies a server-authoritative NPC facing update to the live scene.
     * Packet decoding stays in the session/event adapter; this method only mutates
     * an existing scene entity and deliberately does not invent wire identifiers.
     */
    public synchronized boolean updateNpcFacing(int npcId, int direction) throws IOException {
        ensureOpen();
        return combatWorld.setNpcDirection(npcId, direction);
    }

    /** Applies the 60-byte server SM_ABILITY player-stat record. */
    public synchronized void applyServerAbility(byte[] body) throws IOException {
        ensureOpen();
        combatWorld.applyServerAbility(body);
    }

    public synchronized boolean showServerMapEvent(int id, int tileX, int tileY,
                                                        int type, int parameter) throws IOException {
        ensureOpen();
        if (tileX >= mapRuntime.mapWidth() || tileY >= mapRuntime.mapHeight()) return false;
        return mapEvents.show(id, tileX, tileY, type, parameter);
    }

    public synchronized boolean hideServerMapEvent(int id) throws IOException {
        ensureOpen();
        return mapEvents.hide(id);
    }

    public synchronized int serverMapEventCount() {
        return mapEvents.size();
    }

    /** Queues decoded SM_MAGICFIRE records for the scene's effect renderer. */
    public synchronized void enqueueServerMagicFire(Mir2MagicFireEventDecoder.Event event)
            throws IOException {
        ensureOpen();
        if (event == null) throw new IllegalArgumentException("magic-fire event is required");
        if (pendingServerMagicFire.size() >= 64) pendingServerMagicFire.removeFirst();
        pendingServerMagicFire.addLast(event);
    }

    /** Transfers pending magic-fire events to the renderer without blocking the network receiver. */
    public synchronized List<Mir2MagicFireEventDecoder.Event> drainServerMagicFireEvents()
            throws IOException {
        ensureOpen();
        List<Mir2MagicFireEventDecoder.Event> events =
                new ArrayList<>(pendingServerMagicFire);
        pendingServerMagicFire.clear();
        return events;
    }

    public synchronized void clearServerMagicFireEventsForCaster(int casterId) throws IOException {
        ensureOpen();
        if (casterId <= 0) {
            pendingServerMagicFire.clear();
            magicEffects.clear();
            return;
        }
        Iterator<Mir2MagicFireEventDecoder.Event> iterator = pendingServerMagicFire.iterator();
        while (iterator.hasNext()) {
            if (iterator.next().casterId == casterId) iterator.remove();
        }
        magicEffects.clearForCaster(casterId);
    }

    /** Applies SM_ALIVE vitals and restores the local player to the standing pose. */
    public synchronized void applyServerPlayerAlive(int hp, int maxHp) throws IOException {
        ensureOpen();
        player.stop();
        combatWorld.applyServerHitPoints(hp, maxHp);
    }

    /** Applies confirmed server attack animation to the local player. */
    public synchronized void applyServerPlayerAttack(int messageId, int direction)
            throws IOException {
        ensureOpen();
        if (messageId == Mir2ProtocolMessageIds.SM_HIT) {
            player.beginAttack(Mir2LocalProtocolServer.CM_HIT, direction);
        } else if (messageId == Mir2ProtocolMessageIds.SM_HEAVY_HIT) {
            player.beginAttack(Mir2LocalProtocolServer.CM_HEAVY_HIT, direction);
        } else if (messageId == Mir2ProtocolMessageIds.SM_BIG_HIT) {
            player.beginBigHit(direction);
        }
    }

    /** Rolls back a locally-started step when the original server emits SM_MOVEFAIL. */
    public synchronized void applyServerMoveFail(int tileX, int tileY, int direction) throws IOException {
        ensureOpen();
        if (direction < 0 || direction > 7) {
            throw new IllegalArgumentException("SM_MOVEFAIL direction must be 0..7");
        }
        player.restorePosition(tileX, tileY, direction, collision);
        combatWorld.movePlayer(player.tileX(), player.tileY(), player.direction());
        camera.setCenter(player.worldX(), player.worldY());
    }

    /** Applies server struck reaction and the HP/MaxHP values carried by SM_STRUCK. */
    public synchronized void applyServerPlayerStruck(int hp, int maxHp) throws IOException {
        ensureOpen();
        player.beginStruck();
        combatWorld.applyServerHitPoints(hp, maxHp);
    }

    /** Applies server death animation and zeroes the local player's HP. */
    public synchronized void applyServerPlayerDeath() throws IOException {
        ensureOpen();
        player.beginDeath();
        combatWorld.applyServerDeath();
    }

    /** Applies SM_STRUCK HP/MaxHP fields to the current player. */
    public synchronized void applyServerHitPoints(int hp, int maxHp) throws IOException {
        ensureOpen();
        combatWorld.applyServerHitPoints(hp, maxHp);
    }

    /** Applies a confirmed server death event to the current player. */
    public synchronized void applyServerDeath() throws IOException {
        ensureOpen();
        combatWorld.applyServerDeath();
    }

    /** Applies SM_HEALTHSPELLCHANGED to the current player HUD state. */
    public synchronized void applyServerVitals(int hp, int mp, int maxHp) throws IOException {
        ensureOpen();
        combatWorld.applyServerVitals(hp, mp, maxHp);
    }

    public synchronized boolean upsertServerHuman(int id, int tileX, int tileY, int direction,
                                                    int feature, Mir2PlayerController.Motion motion) throws IOException {
        ensureOpen();
        return combatWorld.upsertServerHuman(id, tileX, tileY, direction, feature, motion);
    }

    public synchronized boolean renameServerHuman(int id, String name) throws IOException {
        ensureOpen();
        return combatWorld.renameServerHuman(id, name);
    }

    public synchronized boolean removeServerHuman(int id) throws IOException {
        ensureOpen();
        return combatWorld.removeServerHuman(id);
    }

    public synchronized void clearServerActors() throws IOException {
        ensureOpen();
        combatWorld.clearServerActors();
        pendingServerMagicFire.clear();
        magicEffects.clear();
        mapEvents.clear();
    }

    public synchronized boolean updateServerHumanFeature(int id, int feature) throws IOException {
        ensureOpen();
        return combatWorld.updateServerHumanFeature(id, feature);
    }

    public synchronized boolean updateServerHumanVitals(int id, int hp, int maxHp) throws IOException {
        ensureOpen();
        return combatWorld.updateServerHumanVitals(id, hp, maxHp);
    }

    /** Applies a server-discovered NPC actor to the original Npc.wzl renderer. */
    public synchronized boolean upsertServerNpc(int id, int tileX, int tileY,
                                                 int direction, int appearance) throws IOException {
        ensureOpen();
        return combatWorld.upsertServerNpc(id, tileX, tileY, direction, appearance);
    }

    public synchronized boolean updateServerNpcAppearance(int id, int feature) throws IOException {
        ensureOpen();
        return combatWorld.updateServerNpcAppearance(id, feature);
    }

    public synchronized boolean updateServerNpcVitals(int id, int hp, int maxHp) throws IOException {
        ensureOpen();
        return combatWorld.updateServerNpcVitals(id, hp, maxHp);
    }

    public synchronized boolean renameServerNpc(int id, String name) throws IOException {
        ensureOpen();
        return combatWorld.renameServerNpc(id, name);
    }

    public synchronized boolean removeServerNpc(int id) throws IOException {
        ensureOpen();
        return combatWorld.removeServerNpc(id);
    }

    /** Applies a decoded non-human TCharDesc actor update from the live RunGate stream. */
    public synchronized boolean upsertServerMonster(int id, int tileX, int tileY,
                                                    int direction, int feature,
                                                    Mir2MonsterSpriteResolver.Action action) throws IOException {
        ensureOpen();
        return combatWorld.upsertServerMonster(id, tileX, tileY, direction, feature, action);
    }

    public synchronized boolean updateServerMonsterAction(int id, int direction,
                                                                Mir2MonsterSpriteResolver.Action action) throws IOException {
        ensureOpen();
        return combatWorld.updateServerMonsterAction(id, direction, action);
    }

    public synchronized boolean updateServerMonsterFeature(int id, int feature) throws IOException {
        ensureOpen();
        return combatWorld.updateServerMonsterFeature(id, feature);
    }

    public synchronized boolean updateServerMonsterVitals(int id, int hp, int maxHp) throws IOException {
        ensureOpen();
        return combatWorld.updateServerMonsterVitals(id, hp, maxHp);
    }

    public synchronized void updateServerExperience(int experience) throws IOException {
        ensureOpen();
        combatWorld.applyServerExperience(experience);
    }

    public synchronized void updateServerLevelUp(int experience, int level) throws IOException {
        ensureOpen();
        combatWorld.applyServerLevelUp(experience, level);
    }

    public synchronized void updateServerWeight(int weight, int wearWeight, int handWeight)
            throws IOException {
        ensureOpen();
        combatWorld.applyServerWeight(weight, wearWeight, handWeight);
    }

    public synchronized void updateServerSubAbility(int recog, int param, int tag, int series)
            throws IOException {
        ensureOpen();
        combatWorld.applyServerSubAbility(recog, param, tag, series);
    }

    public synchronized int updateServerGold(int gold) throws IOException {
        ensureOpen();
        return combatWorld.updateServerGold(gold);
    }

    public synchronized void updateServerDoor(int tileX, int tileY, boolean open) throws IOException {
        ensureOpen();
        int doorId = mapRuntime.doorGroupIdAt(tileX, tileY);
        collision.setDoorOpen(tileX, tileY, open);
        mapRuntime.setDoorOpen(tileX, tileY, open);
        long key = ((long) tileX << 32) | (tileY & 0xffffffffL);
        if (pendingDoorKey == key) pendingDoorKey = Long.MIN_VALUE;
        if (doorId > 0) {
            serverDoors.put(key, new DoorState(doorId, tileX, tileY, open, false));
        }
    }

    /** Records the last door request so a coordinate-less lock response can be attributed. */
    public synchronized void noteDoorOpenRequest(DoorState door) throws IOException {
        ensureOpen();
        if (door == null) return;
        long key = ((long) door.tileX << 32) | (door.tileY & 0xffffffffL);
        pendingDoorKey = key;
        serverDoors.put(key, door);
    }

    /** SM_OPEN_DOOR_LOCK carries no coordinates; apply it to the last requested door. */
    public synchronized void markPendingDoorLocked() throws IOException {
        ensureOpen();
        if (pendingDoorKey == Long.MIN_VALUE) return;
        DoorState pending = serverDoors.get(pendingDoorKey);
        if (pending != null) {
            serverDoors.put(pendingDoorKey,
                    new DoorState(pending.id, pending.tileX, pending.tileY, false, true));
        }
        pendingDoorKey = Long.MIN_VALUE;
    }

    /** Test/server adapter for an explicitly identified door when a caller has its ID. */
    public synchronized void updateServerDoor(int doorId, int tileX, int tileY,
            boolean open, boolean locked) throws IOException {
        ensureOpen();
        if (doorId <= 0 || mapRuntime.doorGroupIdAt(tileX, tileY) != doorId) return;
        updateServerDoor(tileX, tileY, open);
        long key = ((long) tileX << 32) | (tileY & 0xffffffffL);
        serverDoors.put(key, new DoorState(doorId, tileX, tileY, open, locked));
    }

    public synchronized DoorState nearestServerDoor(int maxDistance) throws IOException {
        ensureOpen();
        if (maxDistance < 0) return null;
        Mir2CombatWorld.PlayerState state = combatWorld.player();
        DoorState nearest = null;
        int nearestDistance = Integer.MAX_VALUE;
        for (int dx = -maxDistance; dx <= maxDistance; dx++) {
            for (int dy = -maxDistance; dy <= maxDistance; dy++) {
                int distance = Math.abs(dx) + Math.abs(dy);
                if (distance > maxDistance) continue;
                int tileX = state.tileX + dx;
                int tileY = state.tileY + dy;
                int doorId = mapRuntime.doorGroupIdAt(tileX, tileY);
                if (doorId <= 0 || mapRuntime.isDoorOpenAt(tileX, tileY)) continue;
                long key = ((long) tileX << 32) | (tileY & 0xffffffffL);
                DoorState tracked = serverDoors.get(key);
                if (tracked != null && (tracked.locked || tracked.open)) continue;
                if (distance < nearestDistance) {
                    nearest = tracked != null ? tracked
                            : new DoorState(doorId, tileX, tileY, false, false);
                    nearestDistance = distance;
                }
            }
        }
        for (DoorState tracked : serverDoors.values()) {
            if (tracked.locked || tracked.open) continue;
            int distance = Math.abs(tracked.tileX - state.tileX)
                    + Math.abs(tracked.tileY - state.tileY);
            if (distance <= maxDistance && distance < nearestDistance) {
                nearest = tracked;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    public synchronized void updateServerBagItems(java.util.List<Mir2BagItemsDecoder.Item> items)
            throws IOException {
        ensureOpen();
        combatWorld.updateServerBagItems(items);
    }

    public synchronized void updateServerEquippedItems(
            java.util.List<Mir2BagItemsDecoder.Item> items) throws IOException {
        ensureOpen();
        combatWorld.updateServerEquippedItems(items);
    }


    public synchronized void updateServerStandardItems(
            java.util.Map<Integer, Mir2StandardItemDecoder.ItemDef> definitions) throws IOException {
        ensureOpen();
        combatWorld.updateServerStandardItems(definitions);
    }


    public synchronized void updateServerMerchantGoods(int npcId,
            java.util.List<Mir2MerchantGoodsDecoder.Good> goods) throws IOException {
        ensureOpen();
        combatWorld.updateServerMerchantGoods(npcId, goods);
    }

    public synchronized void updateServerMerchantDetailGoods(int npcId, int offset,
            java.util.List<Mir2MerchantDetailGoodsDecoder.Good> goods) throws IOException {
        ensureOpen();
        combatWorld.updateServerMerchantDetailGoods(npcId, offset, goods);
    }

    /** Applies authoritative HP and struck animation from a server SM_STRUCK event. */
    public synchronized boolean applyServerMonsterStruck(Mir2StruckEventDecoder.Update update)
            throws IOException {
        ensureOpen();
        if (update == null) throw new IllegalArgumentException("struck update is required");
        if (!combatWorld.updateServerMonsterVitals(update.actorId, update.hp, update.maxHp)) {
            return false;
        }
        Mir2CombatWorld.Actor actor = combatWorld.monster(update.actorId);
        return actor != null && combatWorld.updateServerMonsterAction(update.actorId,
                actor.direction, Mir2MonsterSpriteResolver.Action.STRUCK);
    }

    public synchronized boolean renameServerMonster(int id, String name) throws IOException {
        ensureOpen();
        return combatWorld.renameServerMonster(id, name);
    }

    public synchronized boolean removeServerMonster(int id) throws IOException {
        ensureOpen();
        return combatWorld.removeServerMonster(id);
    }

    /** Applies the confirmed SM_ITEM_SHOW ground-drop record to the active map scene. */
    public synchronized void upsertServerGroundItem(int id, String name, int tileX, int tileY,
                                                    int lookIndex) throws IOException {
        ensureOpen();
        combatWorld.upsertServerGroundItem(id, name, tileX, tileY, lookIndex);
    }

    /** Applies the confirmed SM_ITEM_HIDE record; false means the ID was not present. */
    public synchronized boolean removeServerGroundItem(int id) throws IOException {
        ensureOpen();
        return combatWorld.removeGroundItem(id);
    }

    /** Local mock world state for monsters, skills, inventory, pickups, and NPC dialogue. */
    public synchronized Mir2CombatWorld combatWorld() throws IOException {
        ensureOpen();
        return combatWorld;
    }

    /** Checks whether a saved local world belongs to this exact MAP and a walkable player tile. */
    public synchronized boolean canRestoreCombatWorld(Mir2CombatWorld saved) throws IOException {
        ensureOpen();
        if (saved == null || !saved.matchesMap(mapName, mapRuntime.mapWidth(), mapRuntime.mapHeight())) {
            return false;
        }
        Mir2CombatWorld.PlayerState state = saved.player();
        float worldX = state.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
        float worldY = state.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
        return collision.canWalkAt(worldX, worldY);
    }

    /** Reuses a saved mock world after Android temporarily destroys this View's file-backed scene. */
    public synchronized void restoreCombatWorld(Mir2CombatWorld saved) throws IOException {
        ensureOpen();
        if (!canRestoreCombatWorld(saved)) {
            throw new IllegalArgumentException("saved combat world does not match the loaded MAP or a walkable tile");
        }
        Mir2CombatWorld.PlayerState savedPlayer = saved.player();
        player.restorePosition(savedPlayer.tileX, savedPlayer.tileY, savedPlayer.direction, collision);
        camera.setCenter(player.worldX(), player.worldY());
        combatWorld = saved;
    }

    /** Selects a mock monster by world-pixel position after inverse camera conversion. */
    public synchronized int selectMonsterAtWorld(float worldPixelX, float worldPixelY, int radiusTiles) throws IOException {
        ensureOpen();
        if (!Float.isFinite(worldPixelX) || !Float.isFinite(worldPixelY)) {
            throw new IllegalArgumentException("world target coordinates must be finite");
        }
        int tileX = (int) Math.floor(worldPixelX / Mir2MapScene.CELL_WIDTH);
        int tileY = (int) Math.floor(worldPixelY / Mir2MapScene.CELL_HEIGHT);
        if (tileX < 0 || tileY < 0 || tileX >= mapRuntime.mapWidth() || tileY >= mapRuntime.mapHeight()) {
            combatWorld.clearSelectedMonster();
            return 0;
        }
        return combatWorld.selectMonsterAt(tileX, tileY, radiusTiles);
    }

    /** Applies the accepted original attack animation to the currently selected local mock target. */
    public synchronized boolean attackSelectedMonster(int messageId) throws IOException {
        ensureOpen();
        int targetId = combatWorld.selectedMonsterId();
        if (targetId == 0) return false;
        int type = messageId == Mir2LocalProtocolServer.CM_HEAVY_HIT
                ? Mir2CombatWorld.ATTACK_HEAVY : Mir2CombatWorld.ATTACK_NORMAL;
        return combatWorld.attack(targetId, type);
    }

    /** Plays the original human ActSpell animation after a mock skill is accepted. */
    public synchronized void beginSpell() throws IOException {
        ensureOpen();
        player.beginSpell();
    }

    /** Applies a local mock basic attack to a nearby monster without inventing a wire packet ID. */
    public synchronized boolean attackMonster(int monsterId, int attackType) throws IOException {
        ensureOpen();
        return combatWorld.attack(monsterId, attackType);
    }

    /** Casts a local mock skill; IDs, costs and cooldowns remain explicitly mock-only. */
    public synchronized boolean castMockSkill(int skillId, int monsterId, long nowMs) throws IOException {
        ensureOpen();
        return combatWorld.castSkill(skillId, monsterId, nowMs);
    }

    public synchronized boolean pickupGroundItem(int itemId) throws IOException {
        ensureOpen();
        return combatWorld.pickup(itemId);
    }

    public synchronized Mir2CombatWorld.Npc talkToNpc(int npcId) throws IOException {
        ensureOpen();
        return combatWorld.talk(npcId);
    }

    public synchronized void advanceAnimation(long elapsedMs) {
        if (closed) return;
        player.advanceAnimation(elapsedMs);
        combatWorld.advanceAnimation(elapsedMs);
        mapEvents.advance(elapsedMs);
        try {
            for (Mir2MagicFireEventDecoder.Event event : drainServerMagicFireEvents()) {
                float sourceX = player.worldX();
                float sourceY = player.worldY();
                Mir2CombatWorld.RemoteHuman human = combatWorld.remoteHuman(event.casterId);
                if (human != null) {
                    sourceX = human.controller().worldX();
                    sourceY = human.controller().worldY();
                } else {
                    Mir2CombatWorld.Actor monster = combatWorld.monster(event.casterId);
                    if (monster != null) {
                        sourceX = monster.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                        sourceY = monster.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                    } else {
                        Mir2CombatWorld.Npc npc = combatWorld.npc(event.casterId);
                        if (npc != null) {
                            sourceX = npc.tileX * Mir2MapScene.CELL_WIDTH + Mir2MapScene.CELL_WIDTH / 2f;
                            sourceY = npc.tileY * Mir2MapScene.CELL_HEIGHT + Mir2MapScene.CELL_HEIGHT / 2f;
                        }
                    }
                }
                float targetX;
                float targetY;
                if (event.delphiBodyLayout && event.targetId > 0) {
                    Mir2CombatWorld.RemoteHuman targetHuman = combatWorld.remoteHuman(event.targetId);
                    Mir2CombatWorld.Actor targetMonster = combatWorld.monster(event.targetId);
                    Mir2CombatWorld.Npc targetNpc = combatWorld.npc(event.targetId);
                    if (targetHuman != null) {
                        targetX = targetHuman.controller().worldX();
                        targetY = targetHuman.controller().worldY();
                    } else if (targetMonster != null) {
                        targetX = targetMonster.tileX * Mir2MapScene.CELL_WIDTH
                                + Mir2MapScene.CELL_WIDTH / 2f;
                        targetY = targetMonster.tileY * Mir2MapScene.CELL_HEIGHT
                                + Mir2MapScene.CELL_HEIGHT / 2f;
                    } else if (targetNpc != null) {
                        targetX = targetNpc.tileX * Mir2MapScene.CELL_WIDTH
                                + Mir2MapScene.CELL_WIDTH / 2f;
                        targetY = targetNpc.tileY * Mir2MapScene.CELL_HEIGHT
                                + Mir2MapScene.CELL_HEIGHT / 2f;
                    } else {
                        int targetTileX = event.targetX;
                        int targetTileY = event.targetY;
                        if ((event.targetX >>> 16) != 0) {
                            targetTileX = event.targetX & 0xffff;
                            targetTileY = (event.targetX >>> 16) & 0xffff;
                        }
                        targetX = targetTileX * Mir2MapScene.CELL_WIDTH
                                + Mir2MapScene.CELL_WIDTH / 2f;
                        targetY = targetTileY * Mir2MapScene.CELL_HEIGHT
                                + Mir2MapScene.CELL_HEIGHT / 2f;
                    }
                } else {
                    targetX = event.targetX * Mir2MapScene.CELL_WIDTH
                            + Mir2MapScene.CELL_WIDTH / 2f;
                    targetY = event.targetY * Mir2MapScene.CELL_HEIGHT
                            + Mir2MapScene.CELL_HEIGHT / 2f;
                }
                magicEffects.add(event, sourceX, sourceY, targetX, targetY);
            }
        } catch (IOException ignored) {
            // Scene teardown can race the next animation tick.
        }
        magicEffects.advance(elapsedMs);
    }

    public synchronized int activeMagicEffectCount() {
        return magicEffects.activeCount();
    }

    /** Updates the visible mobile joystick knob, clamped to its original touch radius. */
    public synchronized void setJoystickVector(float dx, float dy) {
        if (Float.isNaN(dx) || Float.isInfinite(dx)
                || Float.isNaN(dy) || Float.isInfinite(dy)) {
            joystickOffsetX = joystickOffsetY = 0f;
            return;
        }
        // Promote before squaring: finite float inputs can still overflow when
        // dx*dx + dy*dy is evaluated as float (e.g. a large synthetic event).
        // Math.hypot is overflow-safe and keeps the knob finite and clamped.
        double length = Math.hypot((double) dx, (double) dy);
        double max = 40.0;
        double scale = length > max ? max / length : 1.0;
        joystickOffsetX = (float) (dx * scale);
        joystickOffsetY = (float) (dy * scale);
    }

    /** Returns and clears the sound index generated by the last accepted movement step. */
    public synchronized int consumeFootstepSoundIndex() {
        int result = lastFootstepSoundIndex;
        lastFootstepSoundIndex = -1;
        return result;
    }

    public synchronized float joystickOffsetX() { return joystickOffsetX; }
    public synchronized float joystickOffsetY() { return joystickOffsetY; }

    public synchronized void stop() { if (!closed) player.stop(); }
    public synchronized void toggleRunMode() { runMode = !runMode; }
    public synchronized void setRunMode(boolean enabled) { runMode = enabled; }
    public synchronized boolean isRunMode() { return runMode; }
    public synchronized int playerTileX() { return player.tileX(); }
    public synchronized int playerTileY() { return player.tileY(); }
    public synchronized int playerDirection() { return player.direction(); }
    public synchronized Mir2PlayerController.Motion playerMotion() { return player.motion(); }
    public synchronized int playerBodyFrameIndex() { return player.bodyFrameIndex(); }
    public synchronized CameraSystem camera() { return camera; }
    public int mapWidth() { return mapRuntime.mapWidth(); }
    public int mapHeight() { return mapRuntime.mapHeight(); }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("world scene is closed");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        pendingServerMagicFire.clear();
        magicEffects.clear();
        mapEvents.clear();
        IOException failure = null;
        try { collisionMapFile.close(); } catch (IOException e) { failure = e; }
        try { mapRuntime.close(); } catch (IOException e) {
            if (failure == null) failure = e;
            else failure.addSuppressed(e);
        }
        if (failure != null) throw failure;
    }
}
