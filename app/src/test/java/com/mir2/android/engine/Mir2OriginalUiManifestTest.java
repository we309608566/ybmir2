package com.mir2.android.engine;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class Mir2OriginalUiManifestTest {
    @Test public void identifiesOriginalLoginAssetsAndDoorFrames() {
        assertEquals("ChrSel.wzl", Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY);
        assertEquals("Prguse.wzl", Mir2OriginalUiManifest.UI_LIBRARY);
        assertEquals(22, Mir2OriginalUiManifest.LOGIN_BACKGROUND_FRAME);
        assertEquals(23, Mir2OriginalUiManifest.LOGIN_DOOR_FIRST_FRAME);
        assertEquals(10, Mir2OriginalUiManifest.LOGIN_DOOR_FRAME_COUNT);
        assertEquals(60, Mir2OriginalUiManifest.LOGIN_PANEL_FRAME);
    }

    @Test public void scalesLoginPanelAndInputHotZonesInto640By480Contract() {
        Mir2OriginalUiManifest.Rect panel = Mir2OriginalUiManifest.loginPanel();
        assertEquals(201.6f, panel.x, 0.01f);
        assertEquals(138.4f, panel.y, 0.01f);
        assertEquals(236.8f, panel.width, 0.01f);
        assertEquals(203.2f, panel.height, 0.01f);

        Mir2OriginalUiManifest.Rect account = Mir2OriginalUiManifest.accountField();
        Mir2OriginalUiManifest.Rect password = Mir2OriginalUiManifest.passwordField();
        assertEquals(278.4f, account.x, 0.01f);
        assertEquals(204.0f, account.y, 0.01f);
        assertEquals(278.4f, password.x, 0.01f);
        assertEquals(227.2f, password.y, 0.01f);
        assertTrue(account.contains(330f, 212f));
        assertTrue(password.contains(330f, 235f));
        assertFalse(account.contains(330f, 300f));
        assertFalse(password.contains(400f, 235f));
    }

    @Test public void loginButtonsUseOriginalFullScreenDialogCoordinateSpace() {
        List<Mir2OriginalUiManifest.Rect> zones = Mir2OriginalUiManifest.loginButtonHitZones();
        assertEquals(4, zones.size());
        assertEquals(334.4f, zones.get(0).x, 0.01f);
        assertEquals(267.2f, zones.get(0).y, 0.01f);
        assertEquals(214.4f, zones.get(2).x, 0.01f);
        assertEquals(300.0f, zones.get(2).y, 0.01f);
        assertTrue(zones.get(0).contains(365f, 282f));
        assertTrue(zones.get(1).contains(350f, 312f));
        assertTrue(zones.get(2).contains(260f, 312f));
        assertFalse(zones.get(0).contains(260f, 312f));
    }
}
