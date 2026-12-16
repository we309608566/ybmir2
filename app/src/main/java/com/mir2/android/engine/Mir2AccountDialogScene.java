package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Original-artwork account registration/password dialog layered over the login scene. */
public final class Mir2AccountDialogScene {
    public enum Mode { REGISTER, CHANGE_PASSWORD }
    public enum Action {
        NONE, ACCOUNT, PASSWORD, CONFIRM, OLD_PASSWORD, NEW_PASSWORD,
        NAME, ID_NUMBER, BIRTH, QUESTION1, ANSWER1, QUESTION2, ANSWER2,
        PHONE, MOBILE, EMAIL, SUBMIT, CANCEL, CLOSE
    }

    private static final float SCALE = CanvasViewport.LOGICAL_WIDTH
            / (float) Mir2OriginalUiManifest.REFERENCE_WIDTH;
    private static final int[] REGISTER_FIELD_X = {
            241, 241, 241, 241, 241, 241, 241, 241, 241, 241, 241, 241, 241
    };
    private static final int[] REGISTER_FIELD_Y = {
            180, 201, 222, 251, 272, 293, 320, 340, 361, 381, 411, 432, 452
    };
    private static final int[] REGISTER_FIELD_W = {
            117, 117, 117, 117, 117, 117, 164, 164, 164, 164, 117, 117, 166
    };
    private static final int[] REGISTER_FIELD_H = {
            16, 16, 16, 16, 16, 16, 16, 16, 16, 16, 16, 16, 16
    };
    private static final int[] REGISTER_MAX_LENGTH = {
            16, 32, 32, 20, 14, 10, 20, 12, 20, 12, 14, 13, 40
    };
    private static final int[] CHANGE_FIELD_X = {429, 429, 429, 429};
    private static final int[] CHANGE_FIELD_Y = {268, 300, 327, 358};
    private static final int[] CHANGE_FIELD_W = {137, 137, 137, 137};
    private static final int[] CHANGE_FIELD_H = {16, 16, 16, 16};
    private static final int[] CHANGE_MAX_LENGTH = {16, 32, 32, 32};

    private final Mir2MapScene.FrameProvider frames;
    private final Mode mode;
    private final String[] fields;
    private Action pressedAction = Action.NONE;

    /** Compatibility constructor for the account/password core fields. */
    public Mir2AccountDialogScene(Mir2MapScene.FrameProvider frames, Mode mode,
                                  String account, String firstSecret,
                                  String secondSecret, String thirdSecret) {
        this(frames, mode, legacyFields(mode, account, firstSecret, secondSecret, thirdSecret));
    }

    /** Fields are ordered as the original 13-field registration form or 4-field password form. */
    public Mir2AccountDialogScene(Mir2MapScene.FrameProvider frames, Mode mode, String[] fields) {
        if (frames == null || mode == null || fields == null) {
            throw new IllegalArgumentException("frame provider, mode and fields are required");
        }
        int expected = mode == Mode.REGISTER ? 13 : 4;
        if (fields.length != expected) throw new IllegalArgumentException("expected " + expected + " dialog fields");
        this.frames = frames;
        this.mode = mode;
        this.fields = new String[expected];
        for (int i = 0; i < expected; i++) this.fields[i] = safe(fields[i]);
    }

    private static String[] legacyFields(Mode mode, String account, String first, String second, String third) {
        if (mode == Mode.CHANGE_PASSWORD) return new String[]{safe(account), safe(first), safe(second), safe(third)};
        String[] values = new String[13];
        values[0] = safe(account);
        values[1] = safe(first);
        values[2] = safe(second);
        return values;
    }

    public List<SceneRenderer.DrawCommand> buildCommands() throws IOException {
        final WzlWzxLibrary.Frame panel = required(
                mode == Mode.REGISTER ? Mir2OriginalUiManifest.REGISTER_PANEL_FRAME
                        : Mir2OriginalUiManifest.CHANGE_PASSWORD_PANEL_FRAME);
        final float left = (CanvasViewport.LOGICAL_WIDTH - panel.width * SCALE) / 2f;
        final float top = (CanvasViewport.LOGICAL_HEIGHT - panel.height * SCALE) / 2f;
        final float anchorX = left - panel.offsetX * SCALE;
        final float anchorY = top - panel.offsetY * SCALE;
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        commands.add(command(context -> context.surface().drawFrameScaled(
                panel, anchorX, anchorY, SCALE, SCALE)));

        int[] xs = mode == Mode.REGISTER ? REGISTER_FIELD_X : CHANGE_FIELD_X;
        int[] ys = mode == Mode.REGISTER ? REGISTER_FIELD_Y : CHANGE_FIELD_Y;
        for (int i = 0; i < fields.length; i++) {
            final int index = i;
            final String shown = isPasswordField(i) ? mask(fields[i]) : fields[i];
            final float x = (xs[i] + 2f) * SCALE;
            final float y = (ys[i] + 13f) * SCALE;
            commands.add(command(context -> context.surface().text(
                    shown, x, y, 11f * SCALE, 0xff050505)));
        }

        if (pressedAction == Action.SUBMIT || pressedAction == Action.CANCEL || pressedAction == Action.CLOSE) {
            int buttonFrame = pressedButtonFrame(pressedAction);
            if (buttonFrame >= 0) {
                WzlWzxLibrary.Frame button = required(buttonFrame);
                float[] pos = pressedButtonPosition(pressedAction);
                float buttonX = pos[0] * SCALE - button.offsetX * SCALE;
                float buttonY = pos[1] * SCALE - button.offsetY * SCALE;
                commands.add(command(context -> context.surface().drawFrameScaled(
                        button, buttonX, buttonY, SCALE, SCALE)));
            }
        }
        return Collections.unmodifiableList(commands);
    }

    public Action hit(float px, float py) throws IOException {
        float x = px / SCALE;
        float y = py / SCALE;
        if (mode == Mode.REGISTER) {
            for (int i = 0; i < fields.length; i++) {
                if (inside(x, y, REGISTER_FIELD_X[i], REGISTER_FIELD_Y[i],
                        REGISTER_FIELD_W[i], REGISTER_FIELD_H[i])) return registerFieldAction(i);
            }
            if (inside(x, y, 237, 479, 82, 30)) return Action.SUBMIT;
            if (inside(x, y, 525, 482, 82, 30)) return Action.CANCEL;
            if (inside(x, y, 667, 97, 16, 23)) return Action.CLOSE;
        } else {
            for (int i = 0; i < fields.length; i++) {
                if (inside(x, y, CHANGE_FIELD_X[i], CHANGE_FIELD_Y[i],
                        CHANGE_FIELD_W[i], CHANGE_FIELD_H[i])) return changeFieldAction(i);
            }
            if (inside(x, y, 370, 402, 70, 26)) return Action.SUBMIT;
            if (inside(x, y, 465, 401, 70, 26)) return Action.CANCEL;
        }
        return Action.CANCEL;
    }

    public void setPressedAction(Action action) {
        pressedAction = action == Action.SUBMIT || action == Action.CANCEL || action == Action.CLOSE
                ? action : Action.NONE;
    }

    public int fieldCount() { return fields.length; }
    public String fieldValue(int index) { return index < 0 || index >= fields.length ? "" : fields[index]; }
    public void setFieldValue(int index, String value) {
        if (index < 0 || index >= fields.length) return;
        int max = mode == Mode.REGISTER ? REGISTER_MAX_LENGTH[index] : CHANGE_MAX_LENGTH[index];
        fields[index] = safe(value).length() <= max ? safe(value) : safe(value).substring(0, max);
    }
    public int maxLength(int index) {
        if (index < 0 || index >= fields.length) return 0;
        return mode == Mode.REGISTER ? REGISTER_MAX_LENGTH[index] : CHANGE_MAX_LENGTH[index];
    }
    public boolean isPasswordField(int index) {
        return mode == Mode.REGISTER ? index == 1 || index == 2
                : index == 1 || index == 2 || index == 3;
    }
    public String[] fields() { return Arrays.copyOf(fields, fields.length); }

    /** Package-visible geometry seam for deterministic unit tests. */
    Action hitForGeometry(float px, float py, float left, float top, float width, float height,
                          float submitLeft, float submitTop, float submitWidth, float submitHeight) {
        if (px >= submitLeft && px < submitLeft + submitWidth
                && py >= submitTop && py < submitTop + submitHeight) return Action.SUBMIT;
        if (px < left || px >= left + width || py < top || py >= top + height) return Action.CANCEL;
        float relativeY = (py - top) / height;
        if (mode == Mode.REGISTER) {
            if (relativeY < 0.40f) return Action.ACCOUNT;
            if (relativeY < 0.61f) return Action.PASSWORD;
            return Action.CONFIRM;
        }
        if (relativeY < 0.52f) return Action.ACCOUNT;
        if (relativeY < 0.64f) return Action.OLD_PASSWORD;
        if (relativeY < 0.76f) return Action.NEW_PASSWORD;
        return Action.CONFIRM;
    }

    private int pressedButtonFrame(Action action) {
        if (action == Action.SUBMIT) return mode == Mode.REGISTER ? 62 : 81;
        if (action == Action.CANCEL) return 52;
        if (action == Action.CLOSE && mode == Mode.REGISTER) return 64;
        return -1;
    }

    private float[] pressedButtonPosition(Action action) {
        if (mode == Mode.REGISTER) {
            if (action == Action.SUBMIT) return new float[]{237, 479};
            if (action == Action.CANCEL) return new float[]{525, 482};
            return new float[]{667, 97};
        }
        if (action == Action.SUBMIT) return new float[]{370, 402};
        return new float[]{465, 401};
    }

    private Action registerFieldAction(int index) {
        switch (index) {
            case 0: return Action.ACCOUNT;
            case 1: return Action.PASSWORD;
            case 2: return Action.CONFIRM;
            case 3: return Action.NAME;
            case 4: return Action.ID_NUMBER;
            case 5: return Action.BIRTH;
            case 6: return Action.QUESTION1;
            case 7: return Action.ANSWER1;
            case 8: return Action.QUESTION2;
            case 9: return Action.ANSWER2;
            case 10: return Action.PHONE;
            case 11: return Action.MOBILE;
            default: return Action.EMAIL;
        }
    }

    private Action changeFieldAction(int index) {
        switch (index) {
            case 0: return Action.ACCOUNT;
            case 1: return Action.OLD_PASSWORD;
            case 2: return Action.NEW_PASSWORD;
            default: return Action.CONFIRM;
        }
    }

    private WzlWzxLibrary.Frame required(int index) throws IOException {
        WzlWzxLibrary.Frame frame = frames.readFrame(Mir2OriginalUiManifest.UI_LIBRARY, index);
        if (frame == null) throw new IOException("original account dialog frame is missing: Prguse.wzl#" + index);
        return frame;
    }

    private static boolean inside(float x, float y, float left, float top, float width, float height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
    private static String safe(String value) { return value == null ? "" : value; }
    private static String mask(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) result.append('*');
        return result.toString();
    }
    private interface DrawAction { void draw(SceneRenderer.RenderContext context); }
    private static SceneRenderer.DrawCommand command(DrawAction action) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { action.draw(context); }
        };
    }
}