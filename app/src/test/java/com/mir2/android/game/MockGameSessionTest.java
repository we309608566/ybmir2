package com.mir2.android.game;

import org.junit.Test;
import static org.junit.Assert.*;

public class MockGameSessionTest {
    @Test public void startsWithDefaultTestCredentialsAndLoginAdvances() {
        MockGameSession session = new MockGameSession();
        assertEquals("111111", session.account());
        assertEquals("111111", session.password());
        assertEquals(MockGameSession.Screen.LOGIN, session.screen());
        session.login(session.account(), session.password());
        assertEquals(MockGameSession.Screen.SERVER_SELECT, session.screen());
    }

    @Test public void supportsServerSelectionCharacterCreationAndWorldEntry() {
        MockGameSession session = new MockGameSession();
        session.login("111111", "111111");
        session.selectServer("biqi-1");
        assertEquals(MockGameSession.Screen.CHARACTER_SELECT, session.screen());
        assertTrue(session.characters().isEmpty());

        session.openCreateCharacter();
        MockGameSession.GameCharacter character = session.createCharacter(
                "测试角色", MockGameSession.Job.WARRIOR, MockGameSession.Gender.MALE);
        assertEquals(MockGameSession.Screen.CHARACTER_SELECT, session.screen());
        assertEquals(1, session.characters().size());

        session.selectCharacter(character.id);
        assertEquals(MockGameSession.Screen.IN_WORLD, session.screen());
        assertEquals(character.id, session.selectedCharacter().id);
        session.leaveWorld();
        assertEquals(MockGameSession.Screen.CHARACTER_SELECT, session.screen());
    }

    @Test public void supportsCharacterDeletion() {
        MockGameSession session = new MockGameSession();
        session.login("111111", "111111");
        session.selectServer("biqi-1");
        session.openCreateCharacter();
        MockGameSession.GameCharacter character = session.createCharacter(
                "待删除", MockGameSession.Job.MAGE, MockGameSession.Gender.FEMALE);
        session.deleteCharacter(character.id);
        assertTrue(session.characters().isEmpty());
    }

    @Test public void registrationAndPasswordChangeReturnToLogin() {
        MockGameSession session = new MockGameSession();
        session.openRegister();
        session.register("new-account", "new-password");
        assertEquals(MockGameSession.Screen.LOGIN, session.screen());
        assertEquals("new-account", session.account());

        session.openChangePassword();
        session.changePassword("changed-password");
        assertEquals(MockGameSession.Screen.LOGIN, session.screen());
        assertEquals("changed-password", session.password());
    }

    @Test public void emptyCredentialFieldsUseNonBlockingTestDefaults() {
        MockGameSession session = new MockGameSession();
        session.login("", "");
        assertEquals("111111", session.account());
        assertEquals("111111", session.password());
        assertEquals(MockGameSession.Screen.SERVER_SELECT, session.screen());
    }

    @Test(expected = IllegalStateException.class)
    public void rejectsOutOfOrderScreenAction() {
        new MockGameSession().selectServer("biqi-1");
    }
}
