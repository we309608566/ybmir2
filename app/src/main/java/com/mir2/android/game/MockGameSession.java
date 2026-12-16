package com.mir2.android.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-process server/session model for exercising the original pre-game flow
 * before a real M2 connection is attached.
 */
public final class MockGameSession {
    public static final String DEFAULT_CREDENTIAL = "111111";

    public enum Screen {
        LOGIN, REGISTER, CHANGE_PASSWORD, SERVER_SELECT, CHARACTER_SELECT,
        CHARACTER_CREATE, IN_WORLD
    }

    public enum Job { WARRIOR, MAGE, TAOIST }
    public enum Gender { MALE, FEMALE }

    private final List<Server> servers;
    private final Map<String, List<GameCharacter>> charactersByAccountAndServer = new LinkedHashMap<>();
    private Screen screen = Screen.LOGIN;
    private String account = DEFAULT_CREDENTIAL;
    private String password = DEFAULT_CREDENTIAL;
    private Server selectedServer;
    private GameCharacter selectedCharacter;
    private int nextCharacterId = 1;

    public MockGameSession() {
        List<Server> initial = new ArrayList<>();
        initial.add(new Server("biqi-1", "比奇测试区", true));
        servers = Collections.unmodifiableList(initial);
    }

    public Screen screen() { return screen; }
    public String account() { return account; }
    public String password() { return password; }
    public Server selectedServer() { return selectedServer; }
    public GameCharacter selectedCharacter() { return selectedCharacter; }
    public List<Server> servers() { return servers; }

    public List<GameCharacter> characters() {
        if (selectedServer == null) return Collections.emptyList();
        List<GameCharacter> list = charactersByAccountAndServer.get(accountServerKey());
        if (list == null) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<>(list));
    }

    /** Local mock authentication intentionally accepts the configured test credentials. */
    public void login(String account, String password) {
        requireScreen(Screen.LOGIN);
        this.account = normalizeCredential(account);
        this.password = normalizeCredential(password);
        selectedServer = null;
        selectedCharacter = null;
        screen = Screen.SERVER_SELECT;
    }

    public void openRegister() {
        requireScreen(Screen.LOGIN);
        screen = Screen.REGISTER;
    }

    public void register(String newAccount, String newPassword) {
        requireScreen(Screen.REGISTER);
        account = normalizeCredential(newAccount);
        password = normalizeCredential(newPassword);
        screen = Screen.LOGIN;
    }

    public void openChangePassword() {
        requireScreen(Screen.LOGIN);
        screen = Screen.CHANGE_PASSWORD;
    }

    /** The mock gateway accepts the change and returns to login without blocking the test flow. */
    public void changePassword(String newPassword) {
        requireScreen(Screen.CHANGE_PASSWORD);
        password = normalizeCredential(newPassword);
        screen = Screen.LOGIN;
    }

    public void selectServer(String serverId) {
        requireScreen(Screen.SERVER_SELECT);
        Server found = null;
        for (Server server : servers) {
            if (server.id.equals(serverId)) { found = server; break; }
        }
        if (found == null || !found.available) throw new IllegalArgumentException("server is unavailable");
        selectedServer = found;
        selectedCharacter = null;
        screen = Screen.CHARACTER_SELECT;
    }

    public void openCreateCharacter() {
        requireScreen(Screen.CHARACTER_SELECT);
        screen = Screen.CHARACTER_CREATE;
    }

    public GameCharacter createCharacter(String name, Job job, Gender gender) {
        requireScreen(Screen.CHARACTER_CREATE);
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("character name is required");
        if (job == null || gender == null) throw new IllegalArgumentException("character appearance is required");
        List<GameCharacter> list = mutableCharacters();
        GameCharacter created = new GameCharacter(nextCharacterId++, name.trim(), job, gender, 1);
        list.add(created);
        screen = Screen.CHARACTER_SELECT;
        return created;
    }

    public void deleteCharacter(int characterId) {
        requireScreen(Screen.CHARACTER_SELECT);
        List<GameCharacter> list = mutableCharacters();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == characterId) {
                list.remove(i);
                if (selectedCharacter != null && selectedCharacter.id == characterId) selectedCharacter = null;
                return;
            }
        }
        throw new IllegalArgumentException("character does not exist");
    }

    public void selectCharacter(int characterId) {
        requireScreen(Screen.CHARACTER_SELECT);
        for (GameCharacter character : characters()) {
            if (character.id == characterId) {
                selectedCharacter = character;
                screen = Screen.IN_WORLD;
                return;
            }
        }
        throw new IllegalArgumentException("character does not exist");
    }

    public void leaveWorld() {
        requireScreen(Screen.IN_WORLD);
        screen = Screen.CHARACTER_SELECT;
        selectedCharacter = null;
    }

    public void backToLogin() {
        if (screen != Screen.SERVER_SELECT) throw new IllegalStateException("back to login is not available here");
        screen = Screen.LOGIN;
        selectedServer = null;
        selectedCharacter = null;
    }

    private List<GameCharacter> mutableCharacters() {
        String key = accountServerKey();
        List<GameCharacter> list = charactersByAccountAndServer.get(key);
        if (list == null) {
            list = new ArrayList<>();
            charactersByAccountAndServer.put(key, list);
        }
        return list;
    }

    private String accountServerKey() {
        return account + "|" + (selectedServer == null ? "" : selectedServer.id);
    }

    private static String normalizeCredential(String value) {
        return value == null || value.trim().isEmpty() ? DEFAULT_CREDENTIAL : value.trim();
    }

    private void requireScreen(Screen expected) {
        if (screen != expected) throw new IllegalStateException("expected " + expected + " but was " + screen);
    }

    public static final class Server {
        public final String id;
        public final String name;
        public final boolean available;
        private Server(String id, String name, boolean available) {
            this.id = id;
            this.name = name;
            this.available = available;
        }
    }

    public static final class GameCharacter {
        public final int id;
        public final String name;
        public final Job job;
        public final Gender gender;
        public final int level;
        private GameCharacter(int id, String name, Job job, Gender gender, int level) {
            this.id = id;
            this.name = name;
            this.job = job;
            this.gender = gender;
            this.level = level;
        }
    }
}
