package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

/**
 * Deterministic local combat/world model used until a real RunGate entity stream is connected.
 * IDs and damage values here are explicitly mock semantics, not claimed original wire IDs.
 */
public final class Mir2CombatWorld {
    public static final int SKILL_FIREBALL = 1;
    public static final int SKILL_HEAL = 2;
    public static final int SKILL_LIGHTNING = 3;
    public static final int SKILL_POISON = 4;

    public static final int ATTACK_NORMAL = 1;
    public static final int ATTACK_HEAVY = 2;

    private static final int MAX_INVENTORY_STACKS = 128;
    private static final int MAX_MONSTERS = 256;
    private static final int MAX_REMOTE_HUMANS = 256;
    private static final int MAX_ITEMS = 256;
    private static final int MAX_NPCS = 128;
    private static final int MAX_EVENT_LOG = 256;

    public static final class Actor {
        public final int id;
        public final String name;
        public final int tileX;
        public final int tileY;
        public final int hp;
        public final int maxHp;
        public final boolean alive;
        public final boolean poisoned;
        public final boolean hasServerVitals;
        public final int race;
        public final int appearance;
        public final int direction;
        public final int animationFrame;
        public final Mir2MonsterSpriteResolver.Action action;

        private Actor(Monster m) {
            id = m.id; name = m.name; tileX = m.x; tileY = m.y;
            hp = m.hp; maxHp = m.maxHp; alive = m.hp > 0; poisoned = m.poisoned;
            hasServerVitals = m.serverVitalsKnown;
            race = m.race; appearance = m.appearance;
            direction = m.direction; animationFrame = m.animationFrame; action = m.action;
        }
    }

    /** Remote human actor driven by server movement/action packets and original Hum/Hair/Weapon frames. */
    public static final class RemoteHuman {
        public final int id;
        private String name;
        private int feature;
        private int hp = 1;
        private int maxHp = 1;
        private boolean serverVitalsKnown;
        private Mir2PlayerController controller;
        private RemoteHuman(int id, String name, int feature, Mir2PlayerController controller) {
            this.id = id;
            this.name = name;
            this.feature = feature;
            this.controller = controller;
        }
        public String name() { return name; }
        public int feature() { return feature; }
        public int hp() { return hp; }
        public int maxHp() { return maxHp; }
        public boolean hasServerVitals() { return serverVitalsKnown; }
        public Mir2PlayerController controller() { return controller; }
    }

    public static final class GroundItem {
        public final int id;
        public final String name;
        public final int count;
        public final int tileX;
        public final int tileY;
        /** Original DnItems library frame index from the server's Looks field, or -1 when absent. */
        public final int lookIndex;
        private GroundItem(Item item) {
            id = item.id; name = item.name; count = item.count; tileX = item.x; tileY = item.y;
            lookIndex = item.lookIndex;
        }
    }

    public static final class InventoryStack {
        public final String name;
        public final int count;
        private InventoryStack(String name, int count) { this.name = name; this.count = count; }
    }

    public static final class Npc {
        public final int id;
        public String name;
        public int tileX;
        public int tileY;
        /** Original Npc library appearance index, or -1 when unavailable. */
        public int appearance;
        /** Eight-way Delphi map direction used to select the original NPC body frame. */
        public int direction;
        public final String greeting;
        public final List<String> options;
        private int hp = 1;
        private int maxHp = 1;
        private boolean serverVitalsKnown;
        private int animationFrame;
        private long animationElapsedMs;
        private Npc(int id, String name, int x, int y, int appearance, int direction,
                    String greeting, List<String> options) {
            this.id = id; this.name = name; tileX = x; tileY = y; this.appearance = appearance;
            this.direction = direction;
            this.greeting = greeting; this.options = Collections.unmodifiableList(new ArrayList<>(options));
        }
        public int hp() { return hp; }
        public int maxHp() { return maxHp; }
        public boolean hasServerVitals() { return serverVitalsKnown; }
        public int animationFrame() { return animationFrame; }
        private void advanceAnimation(long elapsedMs) {
            if (appearance < 0 || elapsedMs <= 0) return;
            int frameDurationMs = Mir2NpcSpriteResolver.animationFrameDurationMs(appearance);
            int frameCount = Mir2NpcSpriteResolver.animationFrameCount(appearance);
            long ticks = elapsedMs / frameDurationMs;
            long remainder = elapsedMs % frameDurationMs;
            long accumulated = animationElapsedMs + remainder;
            if (accumulated >= frameDurationMs) {
                ticks++;
                accumulated -= frameDurationMs;
            }
            animationElapsedMs = accumulated;
            animationFrame = (int) ((animationFrame + ticks % frameCount) % frameCount);
        }
    }

    public static final class PlayerState {
        public final int tileX;
        public final int tileY;
        public final int direction;
        public final int hp;
        public final int maxHp;
        public final int mp;
        public final int maxMp;
        public final int level;
        public final int experience;
        public final int gold;
        public final int weight;
        public final int wearWeight;
        public final int handWeight;
        public final boolean subAbilityKnown;
        public final int antiMagic;
        public final int hitPoint;
        public final int speedPoint;
        public final int antiPoison;
        public final int poisonRecover;
        public final int healthRecover;
        public final int spellRecover;
        private PlayerState(int x, int y, int direction, int hp, int maxHp, int mp, int maxMp,
                            int level, int exp, int gold, int weight, int wearWeight, int handWeight,
                            boolean subAbilityKnown, int antiMagic, int hitPoint, int speedPoint,
                            int antiPoison, int poisonRecover, int healthRecover, int spellRecover) {
            tileX=x; tileY=y; this.direction=direction; this.hp=hp; this.maxHp=maxHp; this.mp=mp; this.maxMp=maxMp;
            this.level=level; experience=exp; this.gold=gold;
            this.weight=weight; this.wearWeight=wearWeight; this.handWeight=handWeight;
            this.subAbilityKnown=subAbilityKnown; this.antiMagic=antiMagic; this.hitPoint=hitPoint;
            this.speedPoint=speedPoint; this.antiPoison=antiPoison; this.poisonRecover=poisonRecover;
            this.healthRecover=healthRecover; this.spellRecover=spellRecover;
        }
    }

    private static final class Monster {
        final int id; String name; int maxHp; int x; int y; final int experience;
        int race; int appearance;
        int hp; boolean poisoned;
        boolean serverVitalsKnown;
        int direction = 4;
        int animationFrame;
        long animationElapsedMs;
        Mir2MonsterSpriteResolver.Action action = Mir2MonsterSpriteResolver.Action.STAND;
        Monster(int id, String name, int hp, int x, int y, int experience, int race, int appearance,
                boolean serverVitalsKnown) {
            this.id=id; this.name=name; maxHp=hp; this.hp=hp; this.x=x; this.y=y; this.experience=experience;
            this.race=race; this.appearance=appearance; this.serverVitalsKnown=serverVitalsKnown;
        }
    }

    private static final class Item {
        final int id; final String name; final int x; final int y; final int lookIndex; int count;
        Item(int id, String name, int count, int x, int y, int lookIndex) {
            this.id=id; this.name=name; this.count=count; this.x=x; this.y=y; this.lookIndex=lookIndex;
        }
    }

    private final Map<Integer, Monster> monsters = new LinkedHashMap<>();
    private final Map<Integer, RemoteHuman> remoteHumans = new LinkedHashMap<>();
    private final Map<Integer, Item> items = new LinkedHashMap<>();
    private final Map<Integer, Npc> npcs = new LinkedHashMap<>();
    private final Map<String, Integer> inventory = new LinkedHashMap<>();
    private final List<Mir2BagItemsDecoder.Item> serverBagItems = new ArrayList<>();
    private final List<Mir2BagItemsDecoder.Item> serverEquippedItems = new ArrayList<>();
    private final Map<Integer, Mir2StandardItemDecoder.ItemDef> serverStandardItems = new LinkedHashMap<>();
    private final List<Mir2MerchantGoodsDecoder.Good> serverMerchantGoods = new ArrayList<>();
    private final List<Mir2MerchantDetailGoodsDecoder.Good> serverMerchantDetailGoods = new ArrayList<>();
    private int serverMerchantNpcId;
    private int serverMerchantDetailOffset;
    private final Map<Integer, Long> cooldownUntil = new LinkedHashMap<>();
    private final List<String> eventLog = new ArrayList<>();
    private int nextMonsterId = 1;
    private int nextItemId = 1;
    private int playerX;
    private int playerY;
    private int playerDirection = 4;
    private final int mapWidth;
    private final int mapHeight;
    private final String mapKey;
    private int hp;
    private int maxHp;
    private int mp;
    private int maxMp;
    private int level = 1;
    private int experience;
    private int gold;
    private int weight;
    private int wearWeight;
    private int handWeight;
    private boolean subAbilityKnown;
    private int antiMagic;
    private int hitPoint;
    private int speedPoint;
    private int antiPoison;
    private int poisonRecover;
    private int healthRecover;
    private int spellRecover;
    private int selectedMonsterId;

    public Mir2CombatWorld(int tileX, int tileY, int maxHp, int maxMp) {
        this(tileX, tileY, maxHp, maxMp, 0, 0, "");
    }

    /** Optional map bounds prevent local mock entities from being placed outside the loaded MAP. */
    public Mir2CombatWorld(int tileX, int tileY, int maxHp, int maxMp, int mapWidth, int mapHeight) {
        this(tileX, tileY, maxHp, maxMp, mapWidth, mapHeight, "");
    }

    /** Map identity prevents same-sized but unrelated MAPs from reusing a saved local world. */
    public Mir2CombatWorld(int tileX, int tileY, int maxHp, int maxMp,
                           int mapWidth, int mapHeight, String mapName) {
        if (maxHp <= 0 || maxMp < 0 || mapWidth < 0 || mapHeight < 0
                || (mapWidth == 0) != (mapHeight == 0)
                || (mapWidth > 0 && (tileX >= mapWidth || tileY >= mapHeight))
                || tileX < 0 || tileY < 0) {
            throw new IllegalArgumentException("invalid mock player state or map bounds");
        }
        playerX=tileX; playerY=tileY; hp=maxHp; this.maxHp=maxHp; mp=maxMp; this.maxMp=maxMp;
        this.mapWidth=mapWidth; this.mapHeight=mapHeight;
        this.mapKey = mapName == null ? "" : mapName.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Applies the confirmed 60-byte SM_ABILITY body layout. Delphi stores these
     * numeric fields little-endian; the TCP adapter preserves this body losslessly.
     */
    public synchronized void applyServerAbility(byte[] body) {
        if (body == null || body.length < 60) {
            throw new IllegalArgumentException("SM_ABILITY body must contain at least 60 bytes");
        }
        java.nio.ByteBuffer data = java.nio.ByteBuffer.wrap(body)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int newLevel = Short.toUnsignedInt(data.getShort(0));
        int newHp = Short.toUnsignedInt(data.getShort(22));
        int newMaxHp = Short.toUnsignedInt(data.getShort(24));
        int newMp = Short.toUnsignedInt(data.getShort(26));
        int newMaxMp = Short.toUnsignedInt(data.getShort(28));
        long newExperience = Integer.toUnsignedLong(data.getInt(30));
        if (newMaxHp <= 0 || newHp > newMaxHp || newMp > newMaxMp) {
            throw new IllegalArgumentException("SM_ABILITY contains inconsistent HP/MP values");
        }
        level = Math.max(1, newLevel);
        hp = newHp;
        maxHp = newMaxHp;
        mp = newMp;
        maxMp = newMaxMp;
        experience = (int) Math.min(Integer.MAX_VALUE, newExperience);
    }

    /** Applies the absolute experience value carried by SM_WINEXP. */
    public synchronized void applyServerExperience(int newExperience) {
        if (newExperience < 0) {
            throw new IllegalArgumentException("SM_WINEXP contains negative experience");
        }
        experience = newExperience;
    }

    /** Applies the authoritative experience and level carried by SM_LEVELUP. */
    public synchronized void applyServerLevelUp(int newExperience, int newLevel) {
        if (newExperience < 0 || newLevel < 1 || newLevel > 255) {
            throw new IllegalArgumentException("SM_LEVELUP contains invalid experience or level");
        }
        experience = newExperience;
        level = newLevel;
    }

    /** Applies the HP/MaxHP fields carried by a server SM_STRUCK message. */
    public synchronized void applyServerHitPoints(int newHp, int newMaxHp) {
        if (newHp < 0 || newMaxHp <= 0 || newHp > newMaxHp) {
            throw new IllegalArgumentException("SM_STRUCK contains invalid HP values");
        }
        hp = newHp;
        maxHp = newMaxHp;
    }

    /** Marks the local player dead after SM_DEATH or SM_NOWDEATH. */
    public synchronized void applyServerDeath() {
        hp = 0;
    }

    /** Applies SM_HEALTHSPELLCHANGED for the local player (HP, MP, MaxHP). */
    public synchronized void applyServerVitals(int newHp, int newMp, int newMaxHp) {
        if (newHp < 0 || newMaxHp <= 0 || newHp > newMaxHp
                || newMp < 0 || (maxMp > 0 && newMp > maxMp)) {
            throw new IllegalArgumentException("SM_HEALTHSPELLCHANGED contains invalid HP/MP values");
        }
        hp = newHp;
        mp = newMp;
        maxHp = newMaxHp;
    }

    private void requireValidTile(int tileX, int tileY) {
        if (tileX < 0 || tileY < 0 || (mapWidth > 0 && (tileX >= mapWidth || tileY >= mapHeight))) {
            throw new IllegalArgumentException("entity tile is outside the loaded map");
        }
    }

    private int nextEntityId(boolean monster) {
        int id = monster ? nextMonsterId : nextItemId;
        while (id > 0 && (monster ? monsters.containsKey(id) : items.containsKey(id))) {
            id = id == Integer.MAX_VALUE ? 0 : id + 1;
        }
        if (id <= 0) throw new IllegalStateException("mock entity identifier space exhausted");
        if (monster) nextMonsterId = id == Integer.MAX_VALUE ? 0 : id + 1;
        else nextItemId = id == Integer.MAX_VALUE ? 0 : id + 1;
        return id;
    }

    private long distanceToPlayer(int x, int y) {
        return Math.max(Math.abs((long) x - playerX), Math.abs((long) y - playerY));
    }

    /**
     * Applies a source-decoded Delphi actor update. Only non-human races are inserted
     * into the monster renderer; the local player remains owned by Mir2PlayerController.
     */
    /** Applies Delphi race-0 actor appearance and movement to the remote-human renderer. */
    public synchronized boolean upsertServerHuman(int id, int tileX, int tileY, int direction,
                                                  int feature, Mir2PlayerController.Motion motion) {
        if (id <= 0 || direction < 0 || direction > 7 || motion == null) {
            throw new IllegalArgumentException("invalid remote human update");
        }
        requireValidTile(tileX, tileY);
        int race = feature & 0xff;
        if (race != 0) {
            remoteHumans.remove(id);
            return false;
        }
        int weapon = (feature >>> 8) & 0xff;
        int hair = (feature >>> 16) & 0xff;
        int dress = (feature >>> 24) & 0xff;
        // Delphi Actor.pas derives sex from the hair byte, not the dress index.
        int sex = hair & 1;
        RemoteHuman human = remoteHumans.get(id);
        if (human == null && remoteHumans.size() >= MAX_REMOTE_HUMANS) {
            throw new IllegalStateException("remote human actor capacity reached");
        }
        if (human == null || human.feature != feature) {
            String previousName = human == null ? "玩家#" + id : human.name;
            int previousHp = human == null ? 1 : human.hp;
            int previousMaxHp = human == null ? 1 : human.maxHp;
            boolean previousServerVitalsKnown = human != null && human.serverVitalsKnown;
            Mir2PlayerController controller = new Mir2PlayerController(
                    tileX, tileY, direction, dress, weapon, hair, sex);
            human = new RemoteHuman(id, previousName, feature, controller);
            human.hp = previousHp;
            human.maxHp = previousMaxHp;
            human.serverVitalsKnown = previousServerVitalsKnown;
            remoteHumans.put(id, human);
        }
        switch (motion) {
            case WALK:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                break;
            case RUN:
                human.controller.applyServerPosition(tileX, tileY, direction, true);
                break;
            case ATTACK:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginAttack(Mir2LocalProtocolServer.CM_HIT, direction);
                break;
            case HEAVY_HIT:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginAttack(Mir2LocalProtocolServer.CM_HEAVY_HIT, direction);
                break;
            case BIG_HIT:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginBigHit(direction);
                break;
            case SPELL:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginSpell();
                break;
            case STRUCK:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginStruck();
                break;
            case DIE:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginDeath();
                break;
            case SIT_DOWN:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.beginSitDown();
                break;
            case STAND:
            default:
                human.controller.applyServerPosition(tileX, tileY, direction, false);
                human.controller.face(direction);
                break;
        }
        return true;
    }

    public synchronized boolean renameServerHuman(int id, String name) {
        RemoteHuman human = remoteHumans.get(id);
        if (human == null || name == null || name.trim().isEmpty()) return false;
        human.name = name.trim();
        return true;
    }

    public synchronized boolean removeServerHuman(int id) {
        return remoteHumans.remove(id) != null;
    }

    /** Delphi SM_CLEAROBJECTS removes remote actors/effects but preserves ground drops and self. */
    public synchronized void clearServerActors() {
        monsters.clear();
        remoteHumans.clear();
        npcs.clear();
        selectedMonsterId = 0;
    }

    public synchronized RemoteHuman remoteHuman(int id) {
        return remoteHumans.get(id);
    }

    public synchronized List<RemoteHuman> remoteHumans() {
        return Collections.unmodifiableList(new ArrayList<>(remoteHumans.values()));
    }

    public synchronized boolean updateServerHumanVitals(int id, int hp, int maxHp) {
        if (hp < 0 || maxHp < 0 || hp > maxHp) {
            throw new IllegalArgumentException("invalid remote human HP values");
        }
        RemoteHuman human = remoteHumans.get(id);
        if (human == null) return false;
        human.hp = hp;
        human.maxHp = maxHp;
        human.serverVitalsKnown = true;
        return true;
    }

    public synchronized boolean updateServerHumanFeature(int id, int feature) {
        RemoteHuman human = remoteHumans.get(id);
        if (human == null) return false;
        Mir2PlayerController old = human.controller;
        Mir2PlayerController.Motion motion = old.motion();
        return upsertServerHuman(id, old.tileX(), old.tileY(), old.direction(), feature, motion);
    }

    public synchronized boolean upsertServerMonster(int id, int tileX, int tileY,
                                                    int direction, int feature,
                                                    Mir2MonsterSpriteResolver.Action action) {
        if (id <= 0 || direction < 0 || direction > 7 || action == null) {
            throw new IllegalArgumentException("invalid server monster update");
        }
        requireValidTile(tileX, tileY);
        int race = feature & 0xff;
        int appearance = (feature >>> 16) & 0xffff;
        Monster monster = monsters.get(id);
        if (race == 0) {
            if (monster != null) monsters.remove(id);
            return false;
        }
        if (monster == null) {
            if (monsters.size() >= MAX_MONSTERS) throw new IllegalStateException("server monster capacity reached");
            monster = new Monster(id, "怪物#" + id, 1, tileX, tileY, 0, race, appearance, false);
            monsters.put(id, monster);
        }
        monster.x = tileX;
        monster.y = tileY;
        monster.race = race;
        monster.appearance = appearance;
        monster.direction = direction;
        monster.action = action;
        monster.animationFrame = 0;
        monster.animationElapsedMs = 0;
        return true;
    }

    public synchronized boolean updateServerMonsterAction(int id, int direction,
                                                                Mir2MonsterSpriteResolver.Action action) {
        Monster monster = monsters.get(id);
        if (monster == null) return false;
        if (direction < 0 || direction > 7 || action == null) {
            throw new IllegalArgumentException("invalid server monster action");
        }
        monster.direction = direction;
        monster.action = action;
        monster.animationFrame = 0;
        monster.animationElapsedMs = 0;
        return true;
    }

    public synchronized boolean updateServerMonsterFeature(int id, int feature) {
        Monster monster = monsters.get(id);
        if (monster == null) return false;
        int race = feature & 0xff;
        if (race == 0) {
            monsters.remove(id);
            return true;
        }
        monster.race = race;
        monster.appearance = (feature >>> 16) & 0xffff;
        return true;
    }

    public synchronized boolean updateServerMonsterVitals(int id, int hp, int maxHp) {
        Monster monster = monsters.get(id);
        if (monster == null) return false;
        if (hp < 0 || maxHp < 0 || hp > maxHp) {
            throw new IllegalArgumentException("invalid server monster HP values");
        }
        monster.hp = hp;
        monster.maxHp = Math.max(1, maxHp);
        monster.serverVitalsKnown = true;
        return true;
    }

    public synchronized boolean renameServerMonster(int id, String name) {
        Monster monster = monsters.get(id);
        if (monster == null) return false;
        if (name == null || name.trim().isEmpty()) return false;
        monster.name = name.trim();
        return true;
    }

    public synchronized boolean removeServerMonster(int id) {
        return monsters.remove(id) != null;
    }

    public synchronized int spawnMonster(String name, int hp, int tileX, int tileY, int experience) {
        return spawnMonster(name, hp, tileX, tileY, experience, 0, 0);
    }

    public synchronized int spawnMonster(String name, int hp, int tileX, int tileY,
                                         int experience, int race, int appearance) {
        if (name == null || name.trim().isEmpty() || hp <= 0 || experience < 0
                || race < 0 || appearance < 0 || appearance > 999) {
            throw new IllegalArgumentException("invalid monster definition");
        }
        requireValidTile(tileX, tileY);
        if (monsters.size() >= MAX_MONSTERS) throw new IllegalStateException("mock monster capacity reached");
        int id=nextEntityId(true);
        monsters.put(id, new Monster(id, name.trim(), hp, tileX, tileY, experience, race, appearance, true));
        return id;
    }

    public synchronized int dropItem(String name, int count, int tileX, int tileY) {
        return dropItem(name, count, tileX, tileY, -1);
    }

    /** Drops an item with its original Items library look index when supplied by the server. */
    public synchronized int dropItem(String name, int count, int tileX, int tileY, int lookIndex) {
        if (name == null || name.trim().isEmpty() || count <= 0 || lookIndex < -1) {
            throw new IllegalArgumentException("invalid ground item");
        }
        requireValidTile(tileX, tileY);
        if (items.size() >= MAX_ITEMS) throw new IllegalStateException("mock ground item capacity reached");
        int id=nextEntityId(false);
        items.put(id, new Item(id, name.trim(), count, tileX, tileY, lookIndex));
        return id;
    }

    /**
     * Inserts or refreshes a server-owned ground item using SM_ITEM_SHOW fields:
     * Recog=id, Param=x, Tag=y, Series=Looks, body=name.
     */
    public synchronized void upsertServerGroundItem(int id, String name, int tileX, int tileY,
                                                    int lookIndex) {
        if (id <= 0 || name == null || name.trim().isEmpty()
                || lookIndex < 0 || lookIndex > 0xffff) {
            throw new IllegalArgumentException("invalid server ground item");
        }
        requireValidTile(tileX, tileY);
        if (!items.containsKey(id) && items.size() >= MAX_ITEMS) {
            throw new IllegalStateException("ground item capacity reached");
        }
        items.put(id, new Item(id, name.trim(), 1, tileX, tileY, lookIndex));
    }

    /** Removes the exact server-owned ground item referenced by SM_ITEM_HIDE. */
    public synchronized boolean removeGroundItem(int id) {
        return items.remove(id) != null;
    }

    /** Creates or updates an NPC discovered through a Delphi TCharDesc actor message. */
    public synchronized boolean upsertServerNpc(int id, int tileX, int tileY,
                                                 int direction, int appearance) {
        if (id <= 0 || direction < 0 || direction > 7 || appearance < 0 || appearance > 0xffff) {
            throw new IllegalArgumentException("invalid server NPC update");
        }
        requireValidTile(tileX, tileY);
        Npc npc = npcs.get(id);
        if (npc == null) {
            if (npcs.size() >= MAX_NPCS) throw new IllegalStateException("server NPC capacity reached");
            addNpc(id, "NPC#" + id, tileX, tileY, appearance, direction, "", Collections.emptyList());
        } else {
            npc.tileX = tileX;
            npc.tileY = tileY;
            npc.direction = direction;
            npc.appearance = appearance;
            npc.animationFrame = 0;
            npc.animationElapsedMs = 0;
        }
        return true;
    }

    public synchronized boolean updateServerNpcAppearance(int id, int feature) {
        Npc npc = npcs.get(id);
        if (npc == null) return false;
        int race = feature & 0xff;
        if (!isNpcRace(race)) {
            npcs.remove(id);
            return false;
        }
        npc.appearance = (feature >>> 16) & 0xffff;
        npc.animationFrame = 0;
        npc.animationElapsedMs = 0;
        return true;
    }

    public synchronized boolean updateServerNpcVitals(int id, int hp, int maxHp) {
        if (hp < 0 || maxHp < 0 || hp > maxHp) {
            throw new IllegalArgumentException("invalid NPC HP values");
        }
        Npc npc = npcs.get(id);
        if (npc == null) return false;
        npc.hp = hp;
        npc.maxHp = maxHp;
        npc.serverVitalsKnown = true;
        return true;
    }

    public synchronized boolean renameServerNpc(int id, String name) {
        Npc npc = npcs.get(id);
        if (npc == null || name == null || name.trim().isEmpty()) return false;
        npc.name = name.trim();
        return true;
    }

    public synchronized boolean removeServerNpc(int id) {
        return npcs.remove(id) != null;
    }

    public static boolean isNpcRace(int race) {
        return race == 50;
    }

    public synchronized void addNpc(int id, String name, int tileX, int tileY,
                                    String greeting, List<String> options) {
        addNpc(id, name, tileX, tileY, -1, greeting, options);
    }

    /** Adds an NPC with its original Npc library appearance when supplied by the server. */
    public synchronized void addNpc(int id, String name, int tileX, int tileY, int appearance,
                                    String greeting, List<String> options) {
        addNpc(id, name, tileX, tileY, appearance, 0, greeting, options);
    }

    /** Adds an NPC with its original appearance and eight-way facing direction. */
    public synchronized void addNpc(int id, String name, int tileX, int tileY, int appearance,
                                    int direction, String greeting, List<String> options) {
        if (id <= 0 || name == null || name.trim().isEmpty()
                || appearance < -1 || direction < 0 || direction > 7
                || greeting == null || options == null) {
            throw new IllegalArgumentException("invalid NPC");
        }
        requireValidTile(tileX, tileY);
        List<String> clean = new ArrayList<>();
        for (String option : options) {
            if (option == null || option.trim().isEmpty()) throw new IllegalArgumentException("invalid NPC option");
            clean.add(option.trim());
        }
        if (!npcs.containsKey(id) && npcs.size() >= MAX_NPCS) {
            throw new IllegalStateException("mock NPC capacity reached");
        }
        npcs.put(id, new Npc(id, name.trim(), tileX, tileY, appearance, direction, greeting, clean));
    }

    /**
     * Applies an authoritative eight-way facing update for an existing NPC.
     * Returns false when the server references an NPC that is not in this map.
     */
    public synchronized boolean setNpcDirection(int id, int direction) {
        if (direction < 0 || direction > 7) {
            throw new IllegalArgumentException("NPC direction must be in the eight-way range");
        }
        Npc npc = npcs.get(id);
        if (npc == null) return false;
        npc.direction = direction;
        return true;
    }

    /** Selects the nearest living monster at the supplied map tile within the requested radius. */
    public synchronized int selectMonsterAt(int tileX, int tileY, int radius) {
        requireValidTile(tileX, tileY);
        if (radius < 0) throw new IllegalArgumentException("invalid target selection radius");
        Monster best = null;
        long bestDistance = Long.MAX_VALUE;
        for (Monster monster : monsters.values()) {
            if (monster.hp <= 0) continue;
            long dx = (long) monster.x - tileX;
            long dy = (long) monster.y - tileY;
            if (Math.max(Math.abs(dx), Math.abs(dy)) > radius) continue;
            long distance = dx * dx + dy * dy;
            if (distance < bestDistance || (distance == bestDistance && (best == null || monster.id < best.id))) {
                best = monster;
                bestDistance = distance;
            }
        }
        selectedMonsterId = best == null ? 0 : best.id;
        logEvent(selectedMonsterId == 0 ? "target:none" : "target:" + selectedMonsterId);
        return selectedMonsterId;
    }

    public synchronized void clearSelectedMonster() {
        selectedMonsterId = 0;
    }

    public synchronized int selectedMonsterId() { return selectedMonsterId; }

    public synchronized Actor selectedMonster() {
        return selectedMonsterId == 0 ? null : monster(selectedMonsterId);
    }

    public synchronized boolean attack(int monsterId, int attackType) {
        Monster target = monsters.get(monsterId);
        if (target == null || target.hp <= 0 || !inRange(target.x, target.y, 1)) return false;
        int damage;
        if (attackType == ATTACK_NORMAL) damage = 10;
        else if (attackType == ATTACK_HEAVY) damage = 18;
        else throw new IllegalArgumentException("unknown mock attack type");
        damageMonster(target, damage);
        return true;
    }

    public synchronized boolean castSkill(int skillId, int monsterId, long nowMs) {
        if (nowMs < 0) throw new IllegalArgumentException("time cannot be negative");
        Monster target = monsterId == 0 ? null : monsters.get(monsterId);
        int cost;
        int damage;
        int range;
        long cooldown;
        switch (skillId) {
            case SKILL_FIREBALL: cost=8; damage=28; range=5; cooldown=1200; break;
            case SKILL_LIGHTNING: cost=12; damage=42; range=6; cooldown=1800; break;
            case SKILL_POISON: cost=10; damage=6; range=5; cooldown=2500; break;
            case SKILL_HEAL: cost=10; damage=0; range=0; cooldown=3000; break;
            default: throw new IllegalArgumentException("unknown mock skill");
        }
        if (mp < cost || nowMs < cooldownUntil.getOrDefault(skillId, 0L)) return false;
        if (skillId == SKILL_HEAL) {
            if (hp == maxHp) return false;
            mp -= cost;
            hp = (int) Math.min(maxHp, (long) hp + 35L);
        } else {
            if (target == null || target.hp <= 0 || !inRange(target.x, target.y, range)) return false;
            mp -= cost;
            if (skillId == SKILL_POISON) {
                target.poisoned = true;
                damageMonster(target, damage);
            } else {
                damageMonster(target, damage);
            }
        }
        cooldownUntil.put(skillId, nowMs > Long.MAX_VALUE - cooldown ? Long.MAX_VALUE : nowMs + cooldown);
        logEvent("skill:" + skillId);
        return true;
    }

    public synchronized boolean pickup(int itemId) {
        Item item = items.get(itemId);
        if (item == null || !inRange(item.x, item.y, 1)) return false;
        Integer existing = inventory.get(item.name);
        if (existing == null && inventory.size() >= MAX_INVENTORY_STACKS) return false;
        int count = existing == null ? 0 : existing;
        if (count > Integer.MAX_VALUE - item.count) return false;
        inventory.put(item.name, count + item.count);
        items.remove(itemId);
        logEvent("pickup:" + item.name);
        return true;
    }

    public synchronized Npc talk(int npcId) {
        Npc npc = npcs.get(npcId);
        if (npc == null || !inRange(npc.tileX, npc.tileY, 2)) return null;
        logEvent("talk:" + npc.id);
        return npc;
    }

    /** True only when map identity and dimensions both match the saved local world. */
    public synchronized boolean matchesMap(String mapName, int width, int height) {
        if (mapName == null || mapName.trim().isEmpty() || mapKey.isEmpty()) return false;
        return width > 0 && height > 0 && mapWidth == width && mapHeight == height
                && mapKey.equals(mapName.trim().toLowerCase(Locale.ROOT));
    }

    public synchronized void movePlayer(int tileX, int tileY) {
        movePlayer(tileX, tileY, playerDirection);
    }

    public synchronized void movePlayer(int tileX, int tileY, int direction) {
        requireValidTile(tileX, tileY);
        if (direction < 0 || direction > 7) throw new IllegalArgumentException("invalid player direction");
        playerX=tileX; playerY=tileY; playerDirection=direction;
    }

    /** Applies server-authoritative player vitals; values are clamped to the configured maxima. */
    public synchronized void applyServerVitals(int currentHp, int currentMp) {
        if (currentHp < 0 || currentMp < 0 || currentHp > maxHp || currentMp > maxMp) {
            throw new IllegalArgumentException("server vitals are outside configured bounds");
        }
        hp = currentHp;
        mp = currentMp;
    }

    public synchronized void restoreMana(int amount) {
        if (amount < 0) throw new IllegalArgumentException("mana restore cannot be negative");
        mp = (int) Math.min(maxMp, (long) mp + amount);
    }

    private void damageMonster(Monster target, int damage) {
        faceMonsterTowardPlayer(target);
        target.hp = Math.max(0, target.hp - damage);
        target.action = target.hp == 0
                ? Mir2MonsterSpriteResolver.Action.DIE : Mir2MonsterSpriteResolver.Action.STRUCK;
        target.animationFrame = 0;
        target.animationElapsedMs = 0;
        if (target.hp == 0) {
            if (selectedMonsterId == target.id) selectedMonsterId = 0;
            experience = (int) Math.min(Integer.MAX_VALUE, (long) experience + target.experience);
            while (level < 99 && experience >= level * 100) level++;
            logEvent("kill:" + target.id);
        } else {
            logEvent("damage:" + target.id + ":" + damage);
        }
    }

    public synchronized void advanceAnimation(long elapsedMs) {
        if (elapsedMs < 0) throw new IllegalArgumentException("animation elapsed time cannot be negative");
        if (elapsedMs == 0) return;
        // Cap a stalled/background frame so one late callback cannot spin through
        // billions of animation ticks after the Activity resumes.
        for (Monster monster : monsters.values()) {
            long remaining = Math.min(elapsedMs, 60_000L);
            while (remaining > 0) {
                Mir2MonsterSpriteResolver.Action action = monster.action;
                int interval = Mir2MonsterSpriteResolver.frameDurationMs(monster.race, monster.appearance, action);
                int frameCount = Mir2MonsterSpriteResolver.frameCount(monster.race, monster.appearance, action);
                if (interval <= 0 || frameCount <= 0) break;
                long untilNextFrame = interval - monster.animationElapsedMs;
                if (remaining < untilNextFrame) {
                    monster.animationElapsedMs += remaining;
                    break;
                }
                remaining -= untilNextFrame;
                monster.animationElapsedMs = 0;
                int nextFrame = monster.animationFrame + 1;
                if (nextFrame < frameCount) {
                    monster.animationFrame = nextFrame;
                    continue;
                }
                switch (action) {
                    case STAND:
                    case WALK:
                    case ATTACK:
                        monster.animationFrame = 0;
                        break;
                    case STRUCK:
                        monster.action = Mir2MonsterSpriteResolver.Action.STAND;
                        monster.animationFrame = 0;
                        break;
                    case DIE:
                        monster.action = Mir2MonsterSpriteResolver.Action.DEATH;
                        monster.animationFrame = 0;
                        break;
                    case DEATH:
                        monster.animationFrame = frameCount - 1;
                        remaining = 0;
                        break;
                    default:
                        remaining = 0;
                        break;
                }
            }
        }
        // NPC MA35/MA36/MA37/MA41 idle bands all cycle four frames at 200 ms.
        for (Npc npc : npcs.values()) npc.advanceAnimation(elapsedMs);
    }

    private void faceMonsterTowardPlayer(Monster monster) {
        int dx = Integer.compare(playerX, monster.x);
        int dy = Integer.compare(playerY, monster.y);
        if (dx == 0 && dy < 0) monster.direction = 0;
        else if (dx > 0 && dy < 0) monster.direction = 1;
        else if (dx > 0 && dy == 0) monster.direction = 2;
        else if (dx > 0) monster.direction = 3;
        else if (dx == 0 && dy > 0) monster.direction = 4;
        else if (dx < 0 && dy > 0) monster.direction = 5;
        else if (dx < 0 && dy == 0) monster.direction = 6;
        else if (dx < 0) monster.direction = 7;
    }

    private void logEvent(String event) {
        if (eventLog.size() == MAX_EVENT_LOG) eventLog.remove(0);
        eventLog.add(event);
    }

    private boolean inRange(int x, int y, int range) {
        return distanceToPlayer(x, y) <= range;
    }

    /** Returns the closest living mock monster within Chebyshev tile range, or -1. */
    public synchronized int nearestMonsterId(int range) {
        if (range < 0) throw new IllegalArgumentException("range cannot be negative");
        int selected = -1;
        long bestDistance = Long.MAX_VALUE;
        for (Monster monster : monsters.values()) {
            if (monster.hp <= 0) continue;
            long distance = distanceToPlayer(monster.x, monster.y);
            if (distance <= range && distance < bestDistance) { selected = monster.id; bestDistance = distance; }
        }
        return selected;
    }

    /** Returns the closest ground item within the requested range, or -1. */
    public synchronized int nearestItemId(int range) {
        if (range < 0) throw new IllegalArgumentException("range cannot be negative");
        int selected = -1;
        long bestDistance = Long.MAX_VALUE;
        for (Item item : items.values()) {
            long distance = distanceToPlayer(item.x, item.y);
            if (distance <= range && distance < bestDistance) { selected = item.id; bestDistance = distance; }
        }
        return selected;
    }

    /** Returns the closest NPC within the requested interaction range, or -1. */
    public synchronized int nearestNpcId(int range) {
        if (range < 0) throw new IllegalArgumentException("range cannot be negative");
        int selected = -1;
        long bestDistance = Long.MAX_VALUE;
        for (Npc npc : npcs.values()) {
            long distance = distanceToPlayer(npc.tileX, npc.tileY);
            if (distance <= range && distance < bestDistance) { selected = npc.id; bestDistance = distance; }
        }
        return selected;
    }

    public synchronized int updateServerGold(int nextGold) {
        int previous = gold;
        gold = Math.max(0, nextGold);
        return previous;
    }

    /** Applies SM_WEIGHTCHANGED: current, equipment, and hand load. */
    public synchronized void applyServerWeight(int current, int equipment, int hand) {
        if (current < 0 || equipment < 0 || hand < 0) {
            throw new IllegalArgumentException("SM_WEIGHTCHANGED contains negative weight");
        }
        weight = current;
        wearWeight = equipment;
        handWeight = hand;
    }

    /** Applies the packed Delphi SM_SUBABILITY fields without sign extension. */
    public synchronized void applyServerSubAbility(int recog, int param, int tag, int series) {
        antiMagic = recog & 0xff;
        hitPoint = param & 0xff;
        speedPoint = (param >>> 8) & 0xff;
        antiPoison = tag & 0xff;
        poisonRecover = (tag >>> 8) & 0xff;
        healthRecover = series & 0xff;
        spellRecover = (series >>> 8) & 0xff;
        subAbilityKnown = true;
    }

    public synchronized PlayerState player() {
        return new PlayerState(playerX, playerY, playerDirection, hp, maxHp, mp, maxMp,
                level, experience, gold, weight, wearWeight, handWeight, subAbilityKnown,
                antiMagic, hitPoint, speedPoint, antiPoison, poisonRecover, healthRecover, spellRecover);
    }

    public synchronized Actor monster(int id) {
        Monster m=monsters.get(id); return m == null ? null : new Actor(m);
    }

    public synchronized List<Actor> monsters() {
        List<Actor> result=new ArrayList<>();
        for (Monster m : monsters.values()) result.add(new Actor(m));
        return Collections.unmodifiableList(result);
    }

    public synchronized List<GroundItem> groundItems() {
        List<GroundItem> result=new ArrayList<>();
        for (Item item : items.values()) result.add(new GroundItem(item));
        return Collections.unmodifiableList(result);
    }

    public synchronized int inventoryCount(String name) {
        return inventory.getOrDefault(name, 0);
    }

    public synchronized Npc npc(int id) {
        return npcs.get(id);
    }

    public synchronized List<Npc> npcs() {
        return Collections.unmodifiableList(new ArrayList<>(npcs.values()));
    }

    public synchronized List<InventoryStack> inventory() {
        List<InventoryStack> result=new ArrayList<>();
        for (Map.Entry<String,Integer> entry : inventory.entrySet()) {
            result.add(new InventoryStack(entry.getKey(), entry.getValue()));
        }
        return Collections.unmodifiableList(result);
    }

    /** Replaces the server-authoritative bag snapshot without touching local mock inventory. */
    public synchronized void updateServerBagItems(List<Mir2BagItemsDecoder.Item> items) {
        serverBagItems.clear();
        if (items != null) serverBagItems.addAll(items);
    }

    public synchronized List<Mir2BagItemsDecoder.Item> serverBagItems() {
        return Collections.unmodifiableList(new ArrayList<>(serverBagItems));
    }

    public synchronized void updateServerEquippedItems(List<Mir2BagItemsDecoder.Item> items) {
        serverEquippedItems.clear();
        if (items != null) serverEquippedItems.addAll(items);
    }

    public synchronized List<Mir2BagItemsDecoder.Item> serverEquippedItems() {
        return Collections.unmodifiableList(new ArrayList<>(serverEquippedItems));
    }


    public synchronized void updateServerStandardItems(
            Map<Integer, Mir2StandardItemDecoder.ItemDef> definitions) {
        serverStandardItems.clear();
        if (definitions != null) serverStandardItems.putAll(definitions);
    }

    public synchronized String serverItemName(int itemIndex) {
        Mir2StandardItemDecoder.ItemDef item = serverStandardItems.get(itemIndex);
        return item == null || item.name == null || item.name.isEmpty()
                ? "物品 #" + itemIndex : item.name;
    }

    /** Returns the authoritative server item definition for equipment/action routing. */
    public synchronized Mir2StandardItemDecoder.ItemDef serverItemDefinition(int itemIndex) {
        return serverStandardItems.get(itemIndex);
    }


    /** Replaces the latest server-owned merchant goods menu. */
    public synchronized void updateServerMerchantGoods(int npcId,
            List<Mir2MerchantGoodsDecoder.Good> goods) {
        serverMerchantNpcId = npcId;
        serverMerchantGoods.clear();
        if (goods != null) serverMerchantGoods.addAll(goods);
    }

    public synchronized int serverMerchantNpcId() { return serverMerchantNpcId; }

    public synchronized List<Mir2MerchantGoodsDecoder.Good> serverMerchantGoods() {
        return Collections.unmodifiableList(new ArrayList<>(serverMerchantGoods));
    }

    public synchronized void updateServerMerchantDetailGoods(int npcId, int offset,
            List<Mir2MerchantDetailGoodsDecoder.Good> goods) {
        serverMerchantNpcId = npcId;
        serverMerchantDetailOffset = offset;
        serverMerchantDetailGoods.clear();
        if (goods != null) serverMerchantDetailGoods.addAll(goods);
    }

    public synchronized int serverMerchantDetailOffset() { return serverMerchantDetailOffset; }

    public synchronized List<Mir2MerchantDetailGoodsDecoder.Good> serverMerchantDetailGoods() {
        return Collections.unmodifiableList(new ArrayList<>(serverMerchantDetailGoods));
    }

    public synchronized List<String> eventLog() {
        return Collections.unmodifiableList(new ArrayList<>(eventLog));
    }
}
