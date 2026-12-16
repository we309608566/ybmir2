package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MockLoginSessionTest {
    @Test public void defaultCredentialsAdvanceThroughServerSelection() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertEquals(Mir2MockLoginSession.Stage.LOGIN, session.stage());
        assertTrue(session.submitLogin("111111", "111111"));
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
        assertEquals(1, session.servers().size());
        assertEquals("本地模拟区", session.servers().get(0).name);
        assertTrue(session.selectServer(0));
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
    }

    @Test public void supportsCreateDeleteSelectAndEnterWorld() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        Mir2MockLoginSession.CharacterInfo created = session.createCharacter(
                "测试角色", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        assertEquals(1, session.characters().size());
        assertTrue(session.selectCharacter(created.id));
        assertTrue(session.enterWorld());
        assertEquals(Mir2MockLoginSession.Stage.WORLD, session.stage());
    }

    @Test public void rejectsBadCredentialsAndUnknownCharacterActions() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertFalse(session.submitLogin("111111", "wrong"));
        assertEquals(Mir2MockLoginSession.Stage.LOGIN, session.stage());
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        assertFalse(session.selectCharacter("missing"));
        assertFalse(session.deleteCharacter("missing"));
        assertFalse(session.enterWorld());
    }

    @Test public void deletingSelectedCharacterClearsSelection() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        session.submitLogin("111111", "111111");
        session.selectServer(0);
        Mir2MockLoginSession.CharacterInfo character = session.createCharacter(
                "Hero", Mir2MockLoginSession.Job.MAGE, Mir2MockLoginSession.Gender.FEMALE);
        session.selectCharacter(character.id);
        assertTrue(session.deleteCharacter(character.id));
        assertNull(session.selectedCharacterId());
        assertFalse(session.enterWorld());
    }
}
