package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deterministic in-process server adapter for exercising the original pre-game state flow. */
public final class Mir2MockLoginSession {
    public enum Stage { LOGIN, SERVER_SELECT, CHARACTER_SELECT, WORLD }
    /** 10th-anniversary client class IDs: warrior=0, mage=1, taoist=2. */
    public enum Job { WARRIOR, MAGE, TAOIST }
    public enum Gender { MALE, FEMALE }

    public static final String DEFAULT_ACCOUNT = "111111";
    public static final String DEFAULT_PASSWORD = "111111";
    private Stage stage = Stage.LOGIN;
    private String account = DEFAULT_ACCOUNT;
    private String selectedServer;
    private String selectedCharacterId;
    private final List<Server> servers;
    private final List<CharacterInfo> characters = new ArrayList<>();
    private int nextCharacterId = 1;
    private String worldMapName;
    private int worldActorId = -1;
    private int worldSpawnX = -1, worldSpawnY = -1, worldDirection = 4;
    private String worldMapDescription = "";
    private int worldMapMusicId = -1;
    private int worldDress, worldHair, worldWeapon, worldJob, worldGender;
    private final Mir2SessionBackend protocolServer;

    /** Uses the local protocol backend by default; alternate gate transports can be injected. */
    public Mir2MockLoginSession() {
        this(new Mir2LocalSessionBackend(new Mir2LocalProtocolServer()), "本地模拟区");
    }

    /** Injects a gate backend while preserving the local mock as the default implementation. */
    public Mir2MockLoginSession(Mir2SessionBackend protocolServer) {
        this(protocolServer, "本地模拟区");
    }

    /** Creates a session with a user-configured login gate and server-selection name. */
    public Mir2MockLoginSession(Mir2SessionBackend protocolServer, String serverName) {
        if (protocolServer == null) throw new IllegalArgumentException("protocol backend is required");
        if (serverName == null || serverName.trim().isEmpty() || serverName.trim().length() > 64) {
            throw new IllegalArgumentException("server name must be 1..64 characters");
        }
        this.protocolServer = protocolServer;
        this.servers = Collections.singletonList(new Server(serverName.trim(), 1));
    }

    /** Releases a connected TCP backend when the Activity is permanently destroyed. */
    public void close() {
        // Teardown must bypass this session's monitor because a gate operation
        // may hold it while blocked on socket I/O. TCP close interrupts that read.
        if (protocolServer instanceof AutoCloseable) {
            try { ((AutoCloseable) protocolServer).close(); }
            catch (Exception ignored) { }
        }
    }
    private boolean ensureProtocolNegotiated() {
        if (protocolNegotiated) return true;
        Mir2SessionResponse negotiation = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "");
        if (negotiation.ident != 0) return false;
        protocolNegotiated = true;
        return true;
    }

    // Protocol negotiation is connection-scoped. A rejected credential attempt
    // must not renegotiate on the same connection before the user retries login.
    private boolean protocolNegotiated;

    public synchronized Stage stage() { return stage; }
    public synchronized String account() { return account; }
    public synchronized String selectedServer() { return selectedServer; }
    public synchronized String selectedCharacterId() { return selectedCharacterId; }
    public synchronized String worldMapName() { return worldMapName; }
    public synchronized int worldActorId() { return worldActorId; }
    public synchronized String worldMapDescription() { return worldMapDescription; }
    public synchronized int worldMapMusicId() { return worldMapMusicId; }
    public synchronized int worldSpawnX() { return worldSpawnX; }
    public synchronized int worldSpawnY() { return worldSpawnY; }
    public synchronized int worldDirection() { return worldDirection; }
    public synchronized int worldDress() { return worldDress; }
    public synchronized int worldHair() { return worldHair; }
    public synchronized int worldWeapon() { return worldWeapon; }
    public synchronized int worldJob() { return worldJob; }
    public synchronized int worldGender() { return worldGender; }

    /** Preserve the last server-confirmed tile before the render scene releases its MAP resources. */
    public synchronized void rememberWorldPosition(int tileX, int tileY, int direction) {
        requireStage(Stage.WORLD);
        if (tileX < 0 || tileY < 0 || direction < 0 || direction > 7) {
            throw new IllegalArgumentException("invalid world position snapshot");
        }
        worldSpawnX = tileX;
        worldSpawnY = tileY;
        worldDirection = direction;
    }
    public synchronized List<Server> servers() {
        return Collections.unmodifiableList(new ArrayList<>(servers));
    }
    public synchronized List<CharacterInfo> characters() {
        return Collections.unmodifiableList(new ArrayList<>(characters));
    }

    /** Registers an account through the local CM/SM protocol adapter. */
    public synchronized boolean registerAccount(String account, String password, String confirmation) {
        requireStage(Stage.LOGIN);
        String normalizedAccount = account == null ? "" : account.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalizedAccount.isEmpty() || normalizedAccount.indexOf('/') >= 0
                || password == null || password.isEmpty() || password.indexOf('/') >= 0
                || confirmation == null || !password.equals(confirmation)) return false;
        if (!ensureProtocolNegotiated()) return false;
        Mir2SessionResponse response = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT, normalizedAccount + "/" + password);
        return response.ident == Mir2LocalProtocolServer.SM_REGISTER_OK;
    }

    /** Sends the original 13-field registration form using the Delphi fixed-buffer wire format. */
    public synchronized boolean registerAccount(String account, String password,
                                                String confirmation, String[] profileFields) {
        if (profileFields == null || profileFields.length != 13
                || !protocolServer.supportsRegistrationProfile()
                || account == null || password == null || confirmation == null
                || !account.trim().equalsIgnoreCase(profileFields[0] == null ? "" : profileFields[0].trim())
                || !password.equals(profileFields[1]) || !confirmation.equals(profileFields[2])) {
            return false;
        }
        String normalizedAccount = account.trim().toLowerCase(java.util.Locale.ROOT);
        if (!normalizedAccount.matches("[A-Za-z0-9_]{3,10}")
                || !password.matches("[A-Za-z0-9_]{3,10}")) return false;
        for (int required : new int[]{3, 4, 5, 6, 7, 8, 9}) {
            if (profileFields[required] == null || profileFields[required].trim().isEmpty()) return false;
        }
        if (!ensureProtocolNegotiated()) return false;
        String[] normalizedProfile = java.util.Arrays.copyOf(profileFields, profileFields.length);
        normalizedProfile[0] = account.trim().toLowerCase(java.util.Locale.ROOT);
        // Match the 10th-anniversary form: only security answers and email
        // are TrimSpace'd before populating TUserEntry/TUserEntryAdd.
        for (int index : new int[]{7, 9, 12}) {
            if (normalizedProfile[index] != null) normalizedProfile[index] = normalizedProfile[index].trim();
        }
        Mir2SessionResponse response = protocolServer.registerAccountProfile(normalizedProfile);
        return response != null && response.ident == Mir2LocalProtocolServer.SM_REGISTER_OK;
    }

    public synchronized String[] registrationProfile(String account) {
        String normalizedAccount = account == null ? "" : account.trim().toLowerCase(java.util.Locale.ROOT);
        return protocolServer.registrationProfile(normalizedAccount);
    }

    /** Changes a local account password before authentication. */
    public synchronized boolean changePassword(String account, String oldPassword, String newPassword, String confirmation) {
        requireStage(Stage.LOGIN);
        String normalizedAccount = account == null ? "" : account.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalizedAccount.isEmpty() || normalizedAccount.indexOf('/') >= 0
                || oldPassword == null || oldPassword.isEmpty() || oldPassword.indexOf('/') >= 0
                || newPassword == null || newPassword.isEmpty() || newPassword.indexOf('/') >= 0
                || confirmation == null || !newPassword.equals(confirmation)) return false;
        if (!normalizedAccount.matches("[A-Za-z0-9_]{3,10}")
                || !oldPassword.matches("[A-Za-z0-9_]{3,10}")
                || !newPassword.matches("[A-Za-z0-9_]{3,10}")) return false;
        if (!ensureProtocolNegotiated()) return false;
        Mir2SessionResponse response = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                normalizedAccount + String.valueOf((char) 9) + oldPassword + String.valueOf((char) 9) + newPassword);
        return response.ident == Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK;
    }

    /** The local test endpoint accepts the seeded account and accounts registered in this session. */
    public synchronized boolean submitLogin(String account, String password) {
        requireStage(Stage.LOGIN);
        String normalizedAccount = account == null ? "" : account.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalizedAccount.isEmpty() || normalizedAccount.indexOf('/') >= 0
                || password == null || password.isEmpty() || password.indexOf('/') >= 0) return false;
        if (!ensureProtocolNegotiated()) return false;
        Mir2SessionResponse auth = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_ID_PASSWORD, normalizedAccount + "/" + password);
        if (auth.ident != Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER) return false;
        this.account = normalizedAccount;
        stage = Stage.SERVER_SELECT;
        return true;
    }

    public synchronized boolean selectServer(int index) {
        requireStage(Stage.SERVER_SELECT);
        if (index < 0 || index >= servers.size()) return false;
        selectedServer = servers.get(index).name;
        Mir2SessionResponse select = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_SELECT_SERVER, selectedServer);
        if (select.ident != Mir2LocalProtocolServer.SM_SELECT_SERVER_OK) return false;
        protocolServer.reconnectAfterServerSelect();
        Mir2SessionResponse query = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_QUERY_CHR, account + "/" + protocolServer.certification());
        if (query.ident != Mir2LocalProtocolServer.SM_QUERY_CHR) return false;
        refreshCharacterList(query.body);
        stage = Stage.CHARACTER_SELECT;
        return true;
    }

    public synchronized CharacterInfo createCharacter(String name, Job job, Gender gender) {
        requireStage(Stage.CHARACTER_SELECT);
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isEmpty() || normalizedName.length() > 14 || normalizedName.indexOf('/') >= 0
                || job == null || gender == null) {
            throw new IllegalArgumentException("character name must be 1..14 characters without protocol separators");
        }
        int sex = gender == Gender.FEMALE ? 1 : 0;
        Mir2SessionResponse response = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_NEW_CHR,
                account + "/" + normalizedName + "/0/" + job.ordinal() + "/" + sex);
        if (response.ident != 521) throw new IllegalStateException("CM_NEWCHR rejected by local server: " + response.ident);
        Mir2SessionResponse query = protocolServer.exchange(
                Mir2LocalProtocolServer.CM_QUERY_CHR, account + "/" + protocolServer.certification());
        if (query.ident != Mir2LocalProtocolServer.SM_QUERY_CHR) {
            throw new IllegalStateException("CM_QUERYCHR failed after create: " + query.ident);
        }
        refreshCharacterList(query.body);
        for (CharacterInfo character : characters) if (character.name.equals(normalizedName)) return character;
        throw new IllegalStateException("created character missing from refreshed server list");
    }

    public synchronized boolean deleteCharacter(String id) {
        requireStage(Stage.CHARACTER_SELECT);
        for (int i = 0; i < characters.size(); i++) {
            if (characters.get(i).id.equals(id)) {
                Mir2SessionResponse response = protocolServer.exchange(
                        Mir2LocalProtocolServer.CM_DEL_CHR, characters.get(i).name);
                if (response.ident != 523) return false;
                Mir2SessionResponse query = protocolServer.exchange(
                        Mir2LocalProtocolServer.CM_QUERY_CHR, account + "/" + protocolServer.certification());
                if (query.ident != Mir2LocalProtocolServer.SM_QUERY_CHR) return false;
                // The gate's refreshed character list is authoritative; do not mutate local
                // slots optimistically before that response has been validated.
                refreshCharacterList(query.body);
                if (id.equals(selectedCharacterId)) selectedCharacterId = null;
                return true;
            }
        }
        return false;
    }

    public synchronized boolean selectCharacter(String id) {
        requireStage(Stage.CHARACTER_SELECT);
        for (CharacterInfo character : characters) {
            if (character.id.equals(id)) {
                Mir2SessionResponse selected = protocolServer.exchange(
                        Mir2LocalProtocolServer.CM_SEL_CHR, account + "/" + character.name);
                if (selected.ident != Mir2LocalProtocolServer.SM_START_PLAY) return false;
                selectedCharacterId = id;
                return true;
            }
        }
        return false;
    }

    /** Compatibility entry point; use the coordinate-aware overload from the world scene. */
    public Mir2SessionResponse attack(int messageId, int direction) throws java.io.IOException {
        return attack(messageId, -1, -1, direction);
    }

    /** Sends the original Delphi attack fields: current player tile X/Y and facing direction. */
    public Mir2SessionResponse attack(int messageId, int tileX, int tileY, int direction)
            throws java.io.IOException {
        synchronized (this) {
            requireStage(Stage.WORLD);
        }
        if (direction < 0 || direction > 7 || tileX < -1 || tileY < -1
                || ((tileX < 0) != (tileY < 0))) {
            throw new IllegalArgumentException("invalid attack tile or direction");
        }
        // Do not hold the session monitor while waiting for a remote RunGate attack ACK.
        return tileX < 0
                ? protocolServer.attack(messageId, direction)
                : protocolServer.attack(messageId, tileX, tileY, direction);
    }

    /** Sends a remote one-way CM_PICKUP request without mutating local inventory state. */
    /** Requests the server-authoritative inventory snapshot. */
    public void queryBagItems() throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.queryBagItems();
    }

    public void takeOnItem(int makeIndex, int slot) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.takeOnItem(makeIndex, slot);
    }

    public void takeOffItem(int slot) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.takeOffItem(slot);
    }

    public void useItem(int makeIndex) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.useItem(makeIndex);
    }

    public void dropItem(int makeIndex, int quantity) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.dropItem(makeIndex, quantity);
    }

    public void dropGold(int amount) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.dropGold(amount);
    }

    public void openDoor(int doorId, int tileX, int tileY) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.openDoor(doorId, tileX, tileY);
    }

    public void pickup() throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.pickup();
    }

    /** Sends a source-layout CM_SPELL request for a selected server-known magic ID. */
    public void castSpell(int magicId, int targetX, int targetY) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.castSpell(magicId, targetX, targetY);
    }

    /** Sends a remote NPC click without changing local mock dialogue state. */
    public void clickNpc(int npcId) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.clickNpc(npcId);
    }

    /** Sends a selected server-owned merchant dialogue link without local state mutation. */
    public void selectMerchantDialog(int npcId, String tag) throws java.io.IOException {
        Mir2SessionBackend current;
        synchronized (this) {
            requireStage(Stage.WORLD);
            current = protocolServer;
        }
        current.selectMerchantDialog(npcId, tag);
    }

    public void queryMerchantSellPrice(int makeIndex) throws java.io.IOException {
        activeWorldBackend().queryMerchantSellPrice(makeIndex);
    }
    public void sellMerchantItem(int makeIndex) throws java.io.IOException {
        activeWorldBackend().sellMerchantItem(makeIndex);
    }
    public void buyMerchantItem(int npcId, int makeIndex, String itemName) throws java.io.IOException {
        activeWorldBackend().buyMerchantItem(npcId, makeIndex, itemName);
    }
    public void getMerchantDetailItems(int npcId, int offset, String menuName) throws java.io.IOException {
        activeWorldBackend().getMerchantDetailItems(npcId, offset, menuName);
    }
    public void queryMerchantRepairCost(int makeIndex) throws java.io.IOException {
        activeWorldBackend().queryMerchantRepairCost(makeIndex);
    }
    public void repairMerchantItem(int makeIndex) throws java.io.IOException {
        activeWorldBackend().repairMerchantItem(makeIndex);
    }

    private Mir2SessionBackend activeWorldBackend() {
        synchronized (this) {
            requireStage(Stage.WORLD);
            return protocolServer;
        }
    }

    /** The external MAP collision grid supplies a safe spawn for the local mock RunGate. */
    public synchronized boolean enterWorld(Mir2ResourcePaths paths) throws java.io.IOException {
        requireStage(Stage.CHARACTER_SELECT);
        if (selectedCharacterId == null) return false;
        int[] spawn = Mir2WorldScene.findWalkableSpawn(paths, "Biqi");
        protocolServer.setSpawn(spawn[0], spawn[1]);
        return enterWorld();
    }

    public synchronized boolean enterWorld() {
        requireStage(Stage.CHARACTER_SELECT);
        if (selectedCharacterId == null) return false;
        CharacterInfo character = null;
        for (CharacterInfo candidate : characters) if (candidate.id.equals(selectedCharacterId)) character = candidate;
        if (character == null) return false;
        Mir2SessionResponse world = protocolServer.runLogin(
                "**" + account + "/" + character.name + "/" + protocolServer.certification() + "/120040918/9");
        if (world.ident != Mir2LocalProtocolServer.SM_SEND_NOTICE) return false;
        Mir2SessionResponse[] startMessages = protocolServer.acknowledgeLoginNotice();
        if (startMessages == null || (startMessages.length != 2 && startMessages.length != 3)
                || startMessages[0] == null || startMessages[1] == null
                || startMessages[0].ident != Mir2LocalProtocolServer.SM_NEW_MAP
                || !"Biqi".equalsIgnoreCase(startMessages[0].body)
                || startMessages[1].ident != Mir2LocalProtocolServer.SM_LOGON
                || startMessages[1].param < 0 || startMessages[1].tag < 0
                || (startMessages[1].series & 0xff) > 7) return false;
        // The local mock emits SM_MAPDESCRIPTION with the initial sequence.
        // A real TCP gate may send it asynchronously after SM_NEWMAP + SM_LOGON;
        // do not reject a valid world entry while that event pump is pending.
        String mapDescription = "";
        int mapMusicId = -1;
        if (startMessages.length == 3) {
            if (startMessages[2] == null
                    || startMessages[2].ident != Mir2LocalProtocolServer.SM_MAP_DESCRIPTION
                    || startMessages[2].body.trim().isEmpty()
                    || startMessages[2].recog < -1) return false;
            // Original Delphi ClientGetMapDescription stores Msg.Recog in g_nMapMusic
            // and passes it to PlayMapMusic; body is the map description text.
            mapDescription = startMessages[2].body;
            mapMusicId = startMessages[2].recog;
        }
        byte[] logonBody = startMessages[1].body.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        if (logonBody.length < 12) return false;
        java.nio.ByteBuffer appearance = java.nio.ByteBuffer.wrap(logonBody)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN);
        int feature = appearance.getInt();
        int dress = (feature >>> 24) & 0xff;
        int hair = (feature >>> 16) & 0xff;
        int weapon = (feature >>> 8) & 0xff;
        int gender = feature & 0xff;
        int job = appearance.getInt(8);
        if (gender > 1 || job < 0 || job >= Job.values().length) return false;

        // Commit world state only after the complete map/logon pair and its
        // packed appearance block have passed validation.
        worldMapName = startMessages[0].body;
        worldActorId = startMessages[1].recog;
        worldMapDescription = mapDescription;
        worldMapMusicId = mapMusicId;
        worldSpawnX = startMessages[1].param;
        worldSpawnY = startMessages[1].tag;
        worldDirection = startMessages[1].series & 0xff;
        worldDress = dress;
        worldHair = hair;
        worldWeapon = weapon;
        worldGender = gender;
        worldJob = job;
        stage = Stage.WORLD;
        return true;
    }

    /** Sends movement through the same local CM/SM protocol adapter used by login. */
    public Mir2SessionResponse move(
            int direction, boolean run, Mir2MapCollision collision) throws java.io.IOException {
        synchronized (this) {
            requireStage(Stage.WORLD);
        }
        return protocolServer.move(direction, run, collision);
    }

    /** Sends Delphi movement with the destination tile captured by the world scene. */
    public Mir2SessionResponse move(int direction, boolean run, int targetX, int targetY,
                                    Mir2MapCollision collision) throws java.io.IOException {
        synchronized (this) {
            requireStage(Stage.WORLD);
        }
        // Keep the session monitor free while a remote RunGate confirms the movement.
        return protocolServer.move(direction, run, targetX, targetY, collision);
    }

    /** Receives unsolicited world-state messages from the active RunGate backend. */
    public List<Mir2SessionResponse> pollServerEvents(int timeoutMs)
            throws java.io.IOException {
        final Mir2SessionBackend backend;
        synchronized (this) {
            requireStage(Stage.WORLD);
            backend = protocolServer;
        }
        // The receiver may block for the poll interval; keep the session monitor free.
        return backend.pollServerEvents(timeoutMs);
    }

    /** True only for a live TCP session; local mock sessions have no background event stream. */
    public synchronized boolean hasRemoteWorldEventStream() {
        return protocolServer instanceof Mir2TcpSessionBackend;
    }

    public synchronized List<String> protocolTrace() { return protocolServer.trace(); }

    /**
     * Applies a complete CM_QUERYCHR payload atomically. A malformed server list must never
     * erase or partially replace the last known-good character slots.
     */
    synchronized void refreshCharacterList(String body) {
        if (body == null || !body.startsWith("*")) {
            throw new IllegalArgumentException("CM_QUERYCHR payload must start with the list marker");
        }
        String payload = body.substring(1);
        if (payload.isEmpty()) {
            characters.clear();
            selectedCharacterId = null;
            return;
        }

        String[] fields = payload.split("/", -1);
        if (fields.length % 5 != 0 || fields.length / 5 > 2) {
            throw new IllegalArgumentException("CM_QUERYCHR character record count is invalid");
        }
        List<CharacterInfo> previous = new ArrayList<>(characters);
        List<CharacterInfo> parsed = new ArrayList<>();
        java.util.HashSet<String> names = new java.util.HashSet<>();
        int candidateNextCharacterId = nextCharacterId;
        for (int offset = 0; offset < fields.length; offset += 5) {
            String name = fields[offset];
            int job = parseIntStrict(fields[offset + 1], "job");
            int hair = parseIntStrict(fields[offset + 2], "hair");
            int level = parseIntStrict(fields[offset + 3], "level");
            int gender = parseIntStrict(fields[offset + 4], "gender");
            if (name.isEmpty() || name.length() > 14 || name.indexOf('/') >= 0
                    || !names.add(name) || job < 0 || job >= Job.values().length
                    || hair < 0 || level < 1 || gender < 0 || gender > 1) {
                throw new IllegalArgumentException("CM_QUERYCHR contains an invalid character record");
            }
            String id = null;
            for (CharacterInfo old : previous) {
                if (old.name.equals(name)) { id = old.id; break; }
            }
            if (id == null) id = "mock-" + candidateNextCharacterId++;
            parsed.add(new CharacterInfo(id, name, Job.values()[job],
                    gender == 1 ? Gender.FEMALE : Gender.MALE));
        }
        characters.clear();
        characters.addAll(parsed);
        nextCharacterId = candidateNextCharacterId;
        if (selectedCharacterId != null) {
            boolean selectedStillExists = false;
            for (CharacterInfo character : characters) {
                if (selectedCharacterId.equals(character.id)) selectedStillExists = true;
            }
            if (!selectedStillExists) selectedCharacterId = null;
        }
    }

    private static int parseIntStrict(String value, String field) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException ignored) {
            throw new IllegalArgumentException("CM_QUERYCHR " + field + " is not numeric");
        }
    }

    private void requireStage(Stage expected) {
        if (stage != expected) throw new IllegalStateException("expected " + expected + " but was " + stage);
    }

    public static final class Server {
        public final String name;
        public final int status;
        private Server(String name, int status) { this.name = name; this.status = status; }
    }

    public static final class CharacterInfo {
        public final String id;
        public final String name;
        public final Job job;
        public final Gender gender;
        public final int level;
        CharacterInfo(String id, String name, Job job, Gender gender) {
            this(id, name, job, gender, 1);
        }
        CharacterInfo(String id, String name, Job job, Gender gender, int level) {
            if (level < 1) throw new IllegalArgumentException("character level must be positive");
            this.id = id;
            this.name = name;
            this.job = job;
            this.gender = gender;
            this.level = level;
        }
    }
}
