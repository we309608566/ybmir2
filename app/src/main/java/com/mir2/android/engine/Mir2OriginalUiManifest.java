package com.mir2.android.engine;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Original pre-game UI asset identifiers and login geometry.
 * Source measurements are authored in the original 800x600 client space and
 * mapped uniformly into this project's fixed 640x480 logical canvas.
 */
public final class Mir2OriginalUiManifest {
    public static final String CHARACTER_SELECT_LIBRARY = "ChrSel.wzl";
    public static final String UI_LIBRARY = "Prguse.wzl";
    public static final String SERVER_UI_LIBRARY = "Prguse2.wzl";

    public static final int LOGIN_BACKGROUND_FRAME = 22;
    public static final int LOGIN_DOOR_FIRST_FRAME = 23;
    public static final int LOGIN_DOOR_FRAME_COUNT = 10;
    public static final int LOGIN_PANEL_FRAME = 60;
    public static final int CHANGE_PASSWORD_PANEL_FRAME = 50;
    public static final int REGISTER_PANEL_FRAME = 63;
    public static final int CREATE_WARRIOR_FRAME = 74;
    public static final int CREATE_MAGE_FRAME = 75;
    public static final int CREATE_TAOIST_FRAME = 76;
    public static final int CREATE_MALE_FRAME = 77;
    public static final int CREATE_FEMALE_FRAME = 78;
    public static final int CREATE_AGREE_FRAME = 81;
    public static final int CREATE_WARRIOR_HIGHLIGHT_FRAME = 55;
    public static final int CREATE_MAGE_HIGHLIGHT_FRAME = 56;
    public static final int CREATE_TAOIST_HIGHLIGHT_FRAME = 57;
    public static final int CREATE_MALE_HIGHLIGHT_FRAME = 58;
    public static final int CREATE_FEMALE_HIGHLIGHT_FRAME = 59;
    public static final int SELECT_FIRST_FRAME = 66;
    public static final int SELECT_SECOND_FRAME = 67;
    public static final int SELECT_START_FRAME = 68;
    public static final int SELECT_CREATE_FRAME = 69;
    public static final int SELECT_DELETE_FRAME = 70;
    public static final int SELECT_EXIT_FRAME = 72;

    public static final int REFERENCE_WIDTH = 800;
    public static final int REFERENCE_HEIGHT = 600;

    private static final float SCALE_X = CanvasViewport.LOGICAL_WIDTH / (float) REFERENCE_WIDTH;
    private static final float SCALE_Y = CanvasViewport.LOGICAL_HEIGHT / (float) REFERENCE_HEIGHT;

    private Mir2OriginalUiManifest() { }

    public static Rect loginPanel() {
        return scaled((REFERENCE_WIDTH - 296f) / 2f, (REFERENCE_HEIGHT - 254f) / 2f, 296, 254);
    }

    public static Rect accountField() {
        // Screenshot-aligned full-screen 800x600 client coordinates. The edits
        // are stacked vertically inside the visible stone panel.
        return scaled(348, 255, 112, 19);
    }

    public static Rect passwordField() {
        return scaled(348, 284, 112, 19);
    }

    /** Hit zones aligned with the visible login controls; order: submit, change, register, close. */
    public static List<Rect> loginButtonHitZones() {
        return Collections.unmodifiableList(Arrays.asList(
                scaled(418, 334, 58, 30),
                scaled(395, 375, 82, 30),
                scaled(268, 375, 82, 30),
                scaled(503, 200, 16, 23)));
    }

    private static float panelReferenceX() { return (REFERENCE_WIDTH - 296f) / 2f; }
    private static float panelReferenceY() { return (REFERENCE_HEIGHT - 254f) / 2f; }

    private static Rect scaled(float x, float y, float width, float height) {
        return new Rect(x * SCALE_X, y * SCALE_Y, width * SCALE_X, height * SCALE_Y);
    }

    public static final class Rect {
        public final float x, y, width, height;
        private Rect(float x, float y, float width, float height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
        public boolean contains(float px, float py) {
            return px >= x && py >= y && px < x + width && py < y + height;
        }
    }
}
