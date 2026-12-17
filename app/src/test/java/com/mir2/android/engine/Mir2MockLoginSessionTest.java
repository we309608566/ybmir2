package com.mir2.android.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class Mir2MockLoginSessionTest {
    @Test public void jobEnumUsesTenthAnniversaryClientOrder() {
        assertEquals(0, Mir2MockLoginSession.Job.WARRIOR.ordinal());
        assertEquals(1, Mir2MockLoginSession.Job.MAGE.ordinal());
        assertEquals(2, Mir2MockLoginSession.Job.TAOIST.ordinal());
    }


    @Test public void accountResponseIdentifiersMatchOriginalProtocolHeader() {
        assertEquals(504, Mir2LocalProtocolServer.SM_REGISTER_OK);
        assertEquals(505, Mir2LocalProtocolServer.SM_REGISTER_FAIL);
        assertEquals(506, Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK);
        assertEquals(507, Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_FAIL);
        assertEquals(54, Mir2LocalProtocolServer.SM_MAP_DESCRIPTION);
    }

    @Test public void sessionAcceptsAnInjectedLocalProtocolBackend() {
        Mir2LocalSessionBackend backend = new Mir2LocalSessionBackend(new Mir2LocalProtocolServer());
        Mir2MockLoginSession session = new Mir2MockLoginSession(backend);
        assertTrue(session.registerAccount("inject01", "secret1", "secret1"));
        assertTrue(session.submitLogin("inject01", "secret1"));
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_2002")));
    }

    @Test public void registersAccountAndLogsInThroughMockProtocol() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.registerAccount("player01", "secret1", "secret1"));
        assertFalse(session.registerAccount("player01", "secret1", "different"));
        assertFalse(session.registerAccount("player01", "secret1", "secret1"));
        assertFalse(session.submitLogin("player01", "wrongpass"));
        assertTrue(session.submitLogin("player01", "secret1"));
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_2002")));
    }

    @Test public void newlyRegisteredAccountStartsWithItsOwnCharacterSlots() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL,
                120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_OK, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "player01/pass123").ident);
        assertEquals(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER,
                server.exchange(Mir2LocalProtocolServer.CM_ID_PASSWORD,
                        "player01/pass123").ident);
        assertEquals(Mir2LocalProtocolServer.SM_SELECT_SERVER_OK,
                server.exchange(Mir2LocalProtocolServer.CM_SELECT_SERVER, "本地模拟区").ident);
        server.reconnectAfterServerSelect();

        Mir2LocalProtocolServer.Response initial = server.exchange(
                Mir2LocalProtocolServer.CM_QUERY_CHR,
                "player01/" + server.certification());
        assertEquals(Mir2LocalProtocolServer.SM_QUERY_CHR, initial.ident);
        assertEquals("*", initial.body);

        assertEquals(521, server.exchange(Mir2LocalProtocolServer.CM_NEW_CHR,
                "player01/SecondHero/0/0/0").ident);
        Mir2LocalProtocolServer.Response refreshed = server.exchange(
                Mir2LocalProtocolServer.CM_QUERY_CHR,
                "player01/" + server.certification());
        assertEquals("*SecondHero/0/0/1/0", refreshed.body);
    }

    @Test public void accountIdentifiersAreCaseNormalizedAcrossRegisterLoginAndPasswordChange() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.registerAccount("MixCase01", "secret1", "secret1"));
        assertTrue(session.changePassword("MIXCASE01", "secret1", "newpass", "newpass"));
        assertTrue(session.submitLogin("MixCase01", "newpass"));
        assertEquals("mixcase01", session.account());
    }

    @Test public void mockServerUsesLowercaseAccountKeys() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_OK, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT, "MixCase01/pass123").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT, "mixcase01/pass123").ident);
        String[] profile = new String[13];
        profile[0] = "MixCase01";
        server.storeRegistrationProfile("MixCase01", profile);
        assertArrayEquals(profile, server.registrationProfile("MIXCASE01"));
        assertArrayEquals(profile, server.registrationProfile(" mixcase01 "));
        assertEquals(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER,
                server.exchange(Mir2LocalProtocolServer.CM_ID_PASSWORD, "MIXCASE01/pass123").ident);
    }

    @Test public void registrationProtocolEnforcesOriginalTenCharacterAccountAndPasswordLimits() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL,
                120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "abcdefghijk/pass123").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "abcdefghij/password123").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_OK, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "abcdefghij/pass1234").ident);
    }

    @Test public void localProtocolRejectsCredentialCharactersOutsideItsDeclaredAlphabet() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL,
                120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "user01/pass~word").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "user'01/password").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL, server.exchange(Mir2LocalProtocolServer.CM_REGISTER_ACCOUNT,
                "user 01/password").ident);
    }

    @Test public void changePasswordProtocolUsesOriginalTenCharacterMaximum() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL,
                120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_FAIL, server.exchange(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                "111111" + String.valueOf((char) 9) + "111111" + String.valueOf((char) 9) + "abcdefghijk").ident);
        assertEquals(Mir2LocalProtocolServer.SM_CHANGE_PASSWORD_OK, server.exchange(Mir2LocalProtocolServer.CM_CHANGE_PASSWORD,
                "111111" + String.valueOf((char) 9) + "111111" + String.valueOf((char) 9) + "abc").ident);
    }

    @Test public void localBinaryRegistrationRequiresProtocolNegotiation() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        String[] profile = {
                "profile03", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "1234567890",
                "1234567890123", "user@example.test"
        };
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_FAIL,
                server.registerAccountProfile(profile).ident);
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL, 120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_REGISTER_OK,
                server.registerAccountProfile(profile).ident);
    }

    @Test public void registrationTrimsOnlyAnswersAndEmailLikeOriginalClient() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        String[] profile = {
                "profile02", "secret1", "secret1", " Test User ", "ID123456",
                "1990/01/01", " First question ", " First answer ",
                " Second question ", " Second answ ", " 1234567890 ",
                "123456789012345", " user@example.test "
        };
        assertTrue(session.registerAccount("profile02", "secret1", "secret1", profile));
        String[] stored = session.registrationProfile("profile02");
        assertEquals(" Test User ", stored[3]);
        assertEquals(" First question ", stored[6]);
        assertEquals("First answer", stored[7]);
        assertEquals(" Second question ", stored[8]);
        assertEquals("Second answ", stored[9]);
        assertEquals(" 1234567890 ", stored[10]);
        assertEquals("user@example.test", stored[12]);
    }

    @Test public void remoteBackendSupportsOriginalBinaryRegistrationPayload() {
        Mir2TcpSessionBackend remote = new Mir2TcpSessionBackend("127.0.0.1", 7000);
        assertTrue(remote.supportsRegistrationProfile());
        String[] profile = {
                "profile01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "1234567890", "123456789012345",
                "user@example.test"
        };
        assertEquals(Mir2RegistrationCodec.ENCODED_BODY_SIZE, Mir2RegistrationCodec.encode(profile).length);
        assertTrue(new Mir2LocalSessionBackend(new Mir2LocalProtocolServer())
                .supportsRegistrationProfile());
        remote.close();
    }

    @Test public void fullRegistrationProfileMustMatchSubmittedCredentialsAndRequiredFields() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        String[] profile = {
                "profile01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "", "", "user@example.test"
        };
        String[] mismatchedAccount = profile.clone();
        mismatchedAccount[0] = "otheruser";
        assertFalse(session.registerAccount("profile01", "secret1", "secret1", mismatchedAccount));
        String[] mismatchedPassword = profile.clone();
        mismatchedPassword[1] = "otherpass";
        assertFalse(session.registerAccount("profile01", "secret1", "secret1", mismatchedPassword));
        String[] missingRequiredField = profile.clone();
        missingRequiredField[8] = " ";
        assertFalse(session.registerAccount("profile01", "secret1", "secret1", missingRequiredField));
        assertTrue(session.protocolTrace().isEmpty());
        assertTrue(session.registerAccount("profile01", "secret1", "secret1", profile));
    }

    @Test public void fullRegistrationProfileIsStoredAlongsideAccountCredentials() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        String[] profile = {
                "profile01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "", "", "user@example.test"
        };
        assertTrue(session.registerAccount("profile01", "secret1", "secret1", profile));
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_2002 binary-profile bytes=389")));
        assertArrayEquals(profile, session.registrationProfile("profile01"));
        profile[3] = "mutated caller copy";
        assertEquals("Test User", session.registrationProfile("profile01")[3]);
        String[] returned = session.registrationProfile("profile01");
        returned[3] = "mutated returned copy";
        assertEquals("Test User", session.registrationProfile("profile01")[3]);
        assertTrue(session.submitLogin("profile01", "secret1"));
    }

    @Test public void mixedCaseRegistrationProfileIsStoredUnderNormalizedAccount() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        String[] profile = {
                "MixCase01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "First question", "First answer",
                "Second question", "Second answ", "", "", "user@example.test"
        };
        assertTrue(session.registerAccount("MixCase01", "secret1", "secret1", profile));
        assertEquals("mixcase01", session.registrationProfile("MIXCASE01")[0]);
        assertEquals("Test User", session.registrationProfile("mixcase01")[3]);
    }

    @Test public void changesPasswordAndRejectsOldCredentialAfterward() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertFalse(session.changePassword("111111", "wrong", "newpass1", "newpass1"));
        assertFalse(session.changePassword("111111", "111111", "newpass1", "mismatch"));
        assertTrue(session.changePassword("111111", "111111", "newpass1", "newpass1"));
        assertFalse(session.submitLogin("111111", "111111"));
        assertTrue(session.submitLogin("111111", "newpass1"));
        String expectedChangePayload = "CM_2003 111111" + String.valueOf((char) 9)
                + "111111" + String.valueOf((char) 9) + "newpass1";
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains(expectedChangePayload)));
    }

    @Test public void registrationAndPasswordChangeRejectSlashDelimitedFieldsBeforeProtocolSend() {
        Mir2MockLoginSession registration = new Mir2MockLoginSession();
        assertFalse(registration.registerAccount("new/user", "secret1", "secret1"));
        assertFalse(registration.registerAccount("newuser", "sec/ret", "sec/ret"));
        assertTrue(registration.protocolTrace().isEmpty());

        Mir2MockLoginSession passwordChange = new Mir2MockLoginSession();
        assertFalse(passwordChange.changePassword("111111/other", "111111", "newpass", "newpass"));
        assertFalse(passwordChange.changePassword("111111", "111/111", "newpass", "newpass"));
        assertFalse(passwordChange.changePassword("111111", "111111", "new/pass", "new/pass"));
        assertTrue(passwordChange.protocolTrace().isEmpty());
        assertTrue(passwordChange.changePassword("111111", "111111", "newpass", "newpass"));
    }

    @Test public void loginTrimsAccountAndRejectsSlashDelimitedCredentialInjection() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertFalse(session.submitLogin("player/other", "secret1"));
        assertFalse(session.submitLogin("player01", "secret/other"));
        assertEquals(Mir2MockLoginSession.Stage.LOGIN, session.stage());
        assertTrue(session.registerAccount("player01", "secret1", "secret1"));
        assertTrue(session.submitLogin("  player01  ", "secret1"));
        assertEquals("player01", session.account());
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
    }

    @Test public void configuredRemoteServerNameIsExposedToServerSelectionUi() {
        Mir2MockLoginSession session = new Mir2MockLoginSession(
                new Mir2LocalSessionBackend(new Mir2LocalProtocolServer()), "测试远程区");
        assertEquals(1, session.servers().size());
        assertEquals("测试远程区", session.servers().get(0).name);
    }

    @Test public void defaultCredentialsAdvanceThroughServerSelection() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertEquals(Mir2MockLoginSession.Stage.LOGIN, session.stage());
        assertTrue(session.submitLogin("111111", "111111"));
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
        assertEquals(1, session.servers().size());
        assertEquals("本地模拟区", session.servers().get(0).name);
        assertTrue(session.selectServer(0));
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
        assertEquals("Hero", session.characters().get(0).name);
    }

    @Test public void defaultCredentialsReachBiqiWithThePrecreatedHero() throws Exception {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        assertEquals(1, session.characters().size());
        Mir2MockLoginSession.CharacterInfo hero = session.characters().get(0);
        assertEquals("Hero", hero.name);
        assertTrue(session.selectCharacter(hero.id));
        assertTrue(session.enterWorld());
        assertEquals(Mir2MockLoginSession.Stage.WORLD, session.stage());
        assertTrue("local mock has no unsolicited packets",
                session.pollServerEvents(50).isEmpty());
        boolean invalidPollRejected = false;
        try {
            session.pollServerEvents(0);
        } catch (IllegalArgumentException expected) {
            invalidPollRejected = true;
        }
        assertTrue("invalid event-poll timeout must be rejected", invalidPollRejected);
        assertEquals("Biqi", session.worldMapName());
        assertEquals("Biqi", session.worldMapDescription());
        assertEquals(0, session.worldMapMusicId());
        assertEquals(1, session.worldActorId());
        assertEquals(2, session.worldSpawnX());
        assertEquals(2, session.worldSpawnY());
        assertTrue(session.protocolTrace().stream().anyMatch(line ->
                line.contains("SM_MAPDESCRIPTION Biqi")));
    }

    @Test public void rejectsInvalidCharacterNamesWithoutMutatingCharacterList() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        try {
            session.createCharacter("   ", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("empty character name must be rejected");
        } catch (IllegalArgumentException expected) { }
        try {
            session.createCharacter("bad/name", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("protocol separator must be rejected");
        } catch (IllegalArgumentException expected) { }
        try {
            session.createCharacter("123456789012345", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("name longer than 14 characters must be rejected");
        } catch (IllegalArgumentException expected) { }
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
        assertEquals(1, session.characters().size());
    }

    @Test public void rejectedDuplicateCharacterNameDoesNotMutateCharacterList() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        try {
            session.createCharacter("Hero", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("duplicate character name must be rejected by the mock server");
        } catch (IllegalStateException expected) { }
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
        assertEquals(1, session.characters().size());
        assertEquals("Hero", session.characters().get(0).name);
        assertEquals("NewHero", session.createCharacter("NewHero",
                Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE).name);
    }

    @Test public void registeredAccountCompletesPasswordChangeCharacterManagementAndWorldEntry() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        String[] profile = {
                "fullflow01", "secret1", "secret1", "Test User", "ID123456",
                "1990/01/01", "Question one", "Answer one",
                "Question two", "Answer two", "", "", "user@example.test"
        };

        assertTrue(session.registerAccount("fullflow01", "secret1", "secret1", profile));
        assertTrue(session.changePassword("fullflow01", "secret1", "newpass1", "newpass1"));
        assertFalse(session.submitLogin("fullflow01", "secret1"));
        assertTrue(session.submitLogin("fullflow01", "newpass1"));
        assertEquals(Mir2MockLoginSession.Stage.SERVER_SELECT, session.stage());
        assertTrue(session.selectServer(0));
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
        assertTrue(session.characters().isEmpty());

        Mir2MockLoginSession.CharacterInfo first = session.createCharacter(
                "FirstHero", Mir2MockLoginSession.Job.WARRIOR, Mir2MockLoginSession.Gender.MALE);
        Mir2MockLoginSession.CharacterInfo second = session.createCharacter(
                "SecondHero", Mir2MockLoginSession.Job.TAOIST, Mir2MockLoginSession.Gender.FEMALE);
        assertEquals(2, session.characters().size());
        assertTrue(session.deleteCharacter(first.id));
        assertEquals(1, session.characters().size());
        assertTrue(session.selectCharacter(second.id));
        assertTrue(session.enterWorld());

        assertEquals(Mir2MockLoginSession.Stage.WORLD, session.stage());
        assertEquals("Biqi", session.worldMapName());
        assertEquals(Mir2MockLoginSession.Job.TAOIST.ordinal(), session.worldJob());
        assertEquals(1, session.worldGender());
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_2003")));
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_101")));
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_102")));
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("RAW_RUN_LOGIN")));
    }

    @Test public void supportsCreateDeleteSelectAndEnterWorld() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        assertEquals(1, session.characters().size());
        Mir2MockLoginSession.CharacterInfo created = session.createCharacter(
                "测试角色", Mir2MockLoginSession.Job.MAGE, Mir2MockLoginSession.Gender.FEMALE);
        assertEquals(2, session.characters().size());
        assertEquals(Mir2MockLoginSession.Job.MAGE, session.characters().get(1).job);
        assertEquals(Mir2MockLoginSession.Gender.FEMALE, session.characters().get(1).gender);
        assertTrue(session.protocolTrace().stream().anyMatch(line -> line.contains("CM_101 111111/测试角色/0/1/1 -> SM_521")));
        assertTrue(session.selectCharacter(created.id));
        assertTrue(session.enterWorld());
        assertEquals(Mir2MockLoginSession.Stage.WORLD, session.stage());
        assertEquals("Biqi", session.worldMapName());
        assertEquals(2, session.worldSpawnX());
        assertEquals(2, session.worldSpawnY());
        assertEquals(4, session.worldDirection());
        assertEquals(Mir2MockLoginSession.Job.MAGE.ordinal(), session.worldJob());
        assertEquals(0, session.worldDress());
        assertEquals(0, session.worldHair());
        assertEquals(0, session.worldWeapon());
        assertEquals(1, session.worldGender());
        assertTrace(session, "#2 CM_2001", "SM_529");
        assertTrace(session, "#3 CM_104", "SM_530");
        assertTrace(session, "GATE_RECONNECT", "SelGate:7100");
        assertTrace(session, "#1 CM_2000", "no response (protocol negotiation)");
        assertEquals(1L, session.protocolTrace().stream().filter(line -> line.contains("CM_2001")).count());
        assertTrace(session, "#1 CM_100", "SM_520");
        assertTrace(session, "CM_103", "SM_525");
        assertTrace(session, "#1 RAW_RUN_LOGIN", "SM_SENDNOTICE");
        assertTrace(session, "#2 CM_1018", "SM_NEWMAP + SM_LOGON");
        assertTrace(session, "SM_NEWMAP map=Biqi x=2 y=2", "SM_LOGON actor=1 x=2 y=2 direction=4");
    }

    @Test public void rejectsCharacterNamesThatBreakTheSlashDelimitedProtocol() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        assertTrue(session.submitLogin("111111", "111111"));
        assertTrue(session.selectServer(0));
        try {
            session.createCharacter("bad/name", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("slash-delimited protocol names must be rejected");
        } catch (IllegalArgumentException expected) { }
        try {
            session.createCharacter("123456789012345", Mir2MockLoginSession.Job.WARRIOR,
                    Mir2MockLoginSession.Gender.MALE);
            fail("names longer than fourteen characters must be rejected");
        } catch (IllegalArgumentException expected) { }
        assertEquals("only the seeded character remains", 1, session.characters().size());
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


    @Test public void rejectsMalformedCharacterCreationFieldsInsteadOfSilentlyDefaulting() {
        Mir2LocalProtocolServer server = connectedCharacterGate();
        assertEquals(522, server.exchange(Mir2LocalProtocolServer.CM_NEW_CHR,
                "111111/BadHair/not-a-number/0/0").ident);
        assertEquals(522, server.exchange(Mir2LocalProtocolServer.CM_NEW_CHR,
                "111111/NegativeHair/-1/0/0").ident);
        assertEquals(521, server.exchange(Mir2LocalProtocolServer.CM_NEW_CHR,
                "111111/Valid/0/0/0").ident);
    }

    @Test public void rejectsCharacterSelectionPacketsWithUnexpectedFields() {
        Mir2LocalProtocolServer server = connectedCharacterGate();
        try {
            server.exchange(Mir2LocalProtocolServer.CM_SEL_CHR, "111111/Hero/extra");
            fail("CM_SELCHR must contain exactly account and character name");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void malformedRunGateLogonDoesNotAdvanceSessionIntoWorld() {
        Mir2SessionBackend backend = new Mir2SessionBackend() {
            @Override public Mir2SessionResponse exchange(int id, String body) {
                if (id == Mir2LocalProtocolServer.CM_ID_PASSWORD)
                    return response(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER, "");
                if (id == Mir2LocalProtocolServer.CM_SELECT_SERVER)
                    return response(Mir2LocalProtocolServer.SM_SELECT_SERVER_OK, "127.0.0.1/7000/1");
                if (id == Mir2LocalProtocolServer.CM_QUERY_CHR)
                    return response(Mir2LocalProtocolServer.SM_QUERY_CHR, "*Hero/0/0/1/0");
                if (id == Mir2LocalProtocolServer.CM_SEL_CHR)
                    return response(Mir2LocalProtocolServer.SM_START_PLAY, "127.0.0.1/7200");
                return response(0, "");
            }
            @Override public Mir2SessionResponse exchange(int id, int recog, String body) {
                return response(0, "");
            }
            @Override public void reconnectAfterServerSelect() { }
            @Override public int certification() { return 1; }
            @Override public void setSpawn(int x, int y) { }
            @Override public Mir2SessionResponse runLogin(String raw) {
                return response(Mir2LocalProtocolServer.SM_SEND_NOTICE, "");
            }
            @Override public Mir2SessionResponse[] acknowledgeLoginNotice() {
                return new Mir2SessionResponse[]{
                        response(Mir2LocalProtocolServer.SM_NEW_MAP, "Biqi"),
                        new Mir2SessionResponse(Mir2LocalProtocolServer.SM_LOGON, 0, 2, 2, 4, "short")
                };
            }
            @Override public Mir2SessionResponse move(int direction, boolean run, Mir2MapCollision collision) {
                return response(Mir2LocalProtocolServer.SM_MOVE_FAIL, "");
            }
            @Override public void storeRegistrationProfile(String account, String[] fields) { }
            @Override public String[] registrationProfile(String account) { return null; }
            @Override public java.util.List<String> trace() { return java.util.Collections.emptyList(); }
            private Mir2SessionResponse response(int ident, String body) {
                return new Mir2SessionResponse(ident, 0, 0, 0, 0, body);
            }
        };
        Mir2MockLoginSession session = new Mir2MockLoginSession(backend);
        assertTrue(session.submitLogin("account", "password"));
        assertTrue(session.selectServer(0));
        assertTrue(session.selectCharacter(session.characters().get(0).id));
        assertFalse(session.enterWorld());
        assertEquals(Mir2MockLoginSession.Stage.CHARACTER_SELECT, session.stage());
        assertNull(session.worldMapName());
    }

    private static Mir2LocalProtocolServer connectedCharacterGate() {
        Mir2LocalProtocolServer server = new Mir2LocalProtocolServer();
        assertEquals(0, server.exchange(Mir2LocalProtocolServer.CM_PROTOCOL,
                120040918, "").ident);
        assertEquals(Mir2LocalProtocolServer.SM_PASS_OK_SELECT_SERVER,
                server.exchange(Mir2LocalProtocolServer.CM_ID_PASSWORD, "111111/111111").ident);
        assertEquals(Mir2LocalProtocolServer.SM_SELECT_SERVER_OK,
                server.exchange(Mir2LocalProtocolServer.CM_SELECT_SERVER, "本地模拟区").ident);
        server.reconnectAfterServerSelect();
        return server;
    }


    @Test public void malformedCharacterQueryDoesNotEraseLastKnownGoodSlots() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        session.refreshCharacterList("*Hero/0/0/1/0");
        String originalId = session.characters().get(0).id;
        for (String malformed : new String[]{
                "Hero/0/0/1/0",
                "*Broken/0/0",
                "*Hero/9/0/1/0",
                "*Hero/0/not-a-number/1/0",
                "*Hero/0/0/0/0",
                "*Hero/0/0/1/0/Hero/1/0/1/1"
        }) {
            try {
                session.refreshCharacterList(malformed);
                fail("malformed CM_QUERYCHR payload should be rejected: " + malformed);
            } catch (IllegalArgumentException expected) { }
            assertEquals(1, session.characters().size());
            assertEquals("Hero", session.characters().get(0).name);
            assertEquals(originalId, session.characters().get(0).id);
        }
    }

    @Test public void validEmptyCharacterQueryClearsCharacterSlots() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        session.refreshCharacterList("*Hero/0/0/1/0");
        session.refreshCharacterList("*");
        assertTrue(session.characters().isEmpty());
    }


    @Test public void rejectedCharacterQueryDoesNotConsumeLocalCharacterIds() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        session.refreshCharacterList("*Hero/0/0/1/0");
        try {
            session.refreshCharacterList("*Hero/0/0/1/0/NewHero/1/0/1/2");
            fail("invalid second record should reject the complete list");
        } catch (IllegalArgumentException expected) { }
        session.refreshCharacterList("*Hero/0/0/1/0/NewHero/1/0/1/0");
        assertEquals("mock-2", session.characters().get(1).id);
    }

    private static void assertTrace(Mir2MockLoginSession session, String first, String second) {
        assertTrue("Missing protocol trace: " + first,
                session.protocolTrace().stream().anyMatch(line -> line.contains(first)));
        assertTrue("Missing protocol trace: " + second,
                session.protocolTrace().stream().anyMatch(line -> line.contains(second)));
    }

    @Test(expected = IllegalStateException.class)
    public void serverRejectsPasswordBeforeProtocolNegotiation() {
        new Mir2LocalProtocolServer().exchange(
                Mir2LocalProtocolServer.CM_ID_PASSWORD, "111111/111111");
    }

    @Test public void deletingSelectedCharacterClearsSelection() {
        Mir2MockLoginSession session = new Mir2MockLoginSession();
        session.submitLogin("111111", "111111");
        session.selectServer(0);
        Mir2MockLoginSession.CharacterInfo character = session.characters().get(0);
        assertTrue(session.deleteCharacter(character.id));
        assertNull(session.selectedCharacterId());
        assertFalse(session.enterWorld());
    }
}
