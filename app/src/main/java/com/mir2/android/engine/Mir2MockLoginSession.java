package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deterministic in-process server adapter for exercising the original pre-game state flow. */
public final class Mir2MockLoginSession {
    public enum Stage { LOGIN, SERVER_SELECT, CHARACTER_SELECT, WORLD }
    public enum Job { WARRIOR, MAGE, TAOIST }
    public enum Gender { MALE, FEMALE }

    public static final String DEFAULT_ACCOUNT = "111111";
    public static final String DEFAULT_PASSWORD = "111111";
    private Stage stage = Stage.LOGIN;
    private String account = DEFAULT_ACCOUNT;
    private String selectedServer;
    private String selectedCharacterId;
    private final List<Server> servers = Collections.singletonList(new Server("本地模拟区", 1));
    private final List<CharacterInfo> characters = new ArrayList<>();
    private int nextCharacterId = 1;

    public synchronized Stage stage() { return stage; }
    public synchronized String account() { return account; }
    public synchronized String selectedServer() { return selectedServer; }
    public synchronized String selectedCharacterId() { return selectedCharacterId; }
    public synchronized List<Server> servers() {
        return Collections.unmodifiableList(new ArrayList<>(servers));
    }
    public synchronized List<CharacterInfo> characters() {
        return Collections.unmodifiableList(new ArrayList<>(characters));
    }

    /** The local test endpoint accepts the documented default credentials. */
    public synchronized boolean submitLogin(String account, String password) {
        requireStage(Stage.LOGIN);
        if (account == null || account.trim().isEmpty() || password == null || password.isEmpty()) return false;
        if (!DEFAULT_ACCOUNT.equals(account) || !DEFAULT_PASSWORD.equals(password)) return false;
        this.account = account;
        stage = Stage.SERVER_SELECT;
        return true;
    }

    public synchronized boolean selectServer(int index) {
        requireStage(Stage.SERVER_SELECT);
        if (index < 0 || index >= servers.size()) return false;
        selectedServer = servers.get(index).name;
        stage = Stage.CHARACTER_SELECT;
        return true;
    }

    public synchronized CharacterInfo createCharacter(String name, Job job, Gender gender) {
        requireStage(Stage.CHARACTER_SELECT);
        if (name == null || name.trim().isEmpty() || name.length() > 14 || job == null || gender == null) {
            throw new IllegalArgumentException("character name, job and gender are required");
        }
        CharacterInfo character = new CharacterInfo("mock-" + nextCharacterId++, name.trim(), job, gender);
        characters.add(character);
        return character;
    }

    public synchronized boolean deleteCharacter(String id) {
        requireStage(Stage.CHARACTER_SELECT);
        for (int i = 0; i < characters.size(); i++) {
            if (characters.get(i).id.equals(id)) {
                characters.remove(i);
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
                selectedCharacterId = id;
                return true;
            }
        }
        return false;
    }

    public synchronized boolean enterWorld() {
        requireStage(Stage.CHARACTER_SELECT);
        if (selectedCharacterId == null) return false;
        stage = Stage.WORLD;
        return true;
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
        private CharacterInfo(String id, String name, Job job, Gender gender) {
            this.id = id;
            this.name = name;
            this.job = job;
            this.gender = gender;
        }
    }
}
