package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original-artwork account registration/password dialog layered over the login scene. */
public final class Mir2AccountDialogScene {
    public enum Mode { REGISTER, CHANGE_PASSWORD }
    public enum Action { NONE, ACCOUNT, PASSWORD, CONFIRM, OLD_PASSWORD, NEW_PASSWORD, SUBMIT, CANCEL }

    private static final float SCALE = CanvasViewport.LOGICAL_WIDTH
            / (float) Mir2OriginalUiManifest.REFERENCE_WIDTH;
    private final Mir2MapScene.FrameProvider frames;
    private final Mode mode;
    private final String account;
    private final String firstSecret;
    private final String secondSecret;
    private final String thirdSecret;

    public Mir2AccountDialogScene(Mir2MapScene.FrameProvider frames, Mode mode,
                                  String account, String firstSecret,
                                  String secondSecret, String thirdSecret) {
        if (frames == null || mode == null) throw new IllegalArgumentException("frame provider and mode are required");
        this.frames = frames;
        this.mode = mode;
        this.account = safe(account);
        this.firstSecret = safe(firstSecret);
        this.secondSecret = safe(secondSecret);
        this.thirdSecret = safe(thirdSecret);
    }

    public List<SceneRenderer.DrawCommand> buildCommands() throws IOException {
        final WzlWzxLibrary.Frame panel = frames.readFrame(Mir2OriginalUiManifest.UI_LIBRARY,
                mode == Mode.REGISTER ? Mir2OriginalUiManifest.REGISTER_PANEL_FRAME
                        : Mir2OriginalUiManifest.CHANGE_PASSWORD_PANEL_FRAME);
        if (panel == null) throw new IOException("original account dialog frame is missing: " + mode);
        final WzlWzxLibrary.Frame submit = frames.readFrame(Mir2OriginalUiManifest.UI_LIBRARY, 62);
        if (submit == null) throw new IOException("original account dialog submit frame is missing");
        // Keep the visible panel rectangle separate from its Delphi frame origin.
        final float left = (CanvasViewport.LOGICAL_WIDTH - panel.width * SCALE) / 2f;
        final float top = (CanvasViewport.LOGICAL_HEIGHT - panel.height * SCALE) / 2f;
        final float anchorX = left - panel.offsetX * SCALE;
        final float anchorY = top - panel.offsetY * SCALE;
        final float w = panel.width * SCALE;
        final float h = panel.height * SCALE;
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        commands.add(command(context -> context.surface().drawFrameScaled(panel,
                anchorX, anchorY, SCALE, SCALE)));
        if (submit != null) {
            commands.add(command(context -> context.surface().drawFrameScaled(submit,
                    left + w * 0.5f - submit.width * SCALE * 0.5f - submit.offsetX * SCALE,
                    top + h - submit.height * SCALE - 8f - submit.offsetY * SCALE, SCALE, SCALE)));
        }
        float line = Math.max(24f, h / (mode == Mode.REGISTER ? 5.5f : 6.5f));
        float textX = left + 24f;
        float textY = top + Math.max(34f, h * 0.34f);
        commands.add(command(context -> {
            SceneRenderer.DrawSurface draw = context.surface();
            draw.text("账号", textX, textY, 12, 0xffffffff);
            draw.text(account, textX + 74f, textY, 12, 0xffffffff);
            if (mode == Mode.REGISTER) {
                draw.text("密码", textX, textY + line, 12, 0xffffffff);
                draw.text(mask(firstSecret), textX + 74f, textY + line, 12, 0xffffffff);
                draw.text("确认密码", textX, textY + line * 2f, 12, 0xffffffff);
                draw.text(mask(secondSecret), textX + 74f, textY + line * 2f, 12, 0xffffffff);
            } else {
                draw.text("旧密码", textX, textY + line, 12, 0xffffffff);
                draw.text(mask(firstSecret), textX + 74f, textY + line, 12, 0xffffffff);
                draw.text("新密码", textX, textY + line * 2f, 12, 0xffffffff);
                draw.text(mask(secondSecret), textX + 74f, textY + line * 2f, 12, 0xffffffff);
                draw.text("确认新密码", textX, textY + line * 3f, 12, 0xffffffff);
                draw.text(mask(thirdSecret), textX + 74f, textY + line * 3f, 12, 0xffffffff);
            }
        }));
        return Collections.unmodifiableList(commands);
    }

    public Action hit(float px, float py) throws IOException {
        WzlWzxLibrary.Frame panel = frames.readFrame(Mir2OriginalUiManifest.UI_LIBRARY,
                mode == Mode.REGISTER ? Mir2OriginalUiManifest.REGISTER_PANEL_FRAME
                        : Mir2OriginalUiManifest.CHANGE_PASSWORD_PANEL_FRAME);
        if (panel == null) throw new IOException("original account dialog frame is missing: " + mode);
        WzlWzxLibrary.Frame submit = frames.readFrame(Mir2OriginalUiManifest.UI_LIBRARY, 62);
        if (submit == null) throw new IOException("original account dialog submit frame is missing");
        float left = (CanvasViewport.LOGICAL_WIDTH - panel.width * SCALE) / 2f;
        float top = (CanvasViewport.LOGICAL_HEIGHT - panel.height * SCALE) / 2f;
        float width = panel.width * SCALE;
        float height = panel.height * SCALE;
        float submitLeft = left + width * 0.5f - submit.width * SCALE * 0.5f;
        float submitTop = top + height - submit.height * SCALE - 8f;
        float submitWidth = submit.width * SCALE;
        float submitHeight = submit.height * SCALE;
        return hitForGeometry(px, py, left, top, width, height,
                submitLeft, submitTop, submitWidth, submitHeight);
    }

    Action hitForGeometry(float px, float py, float left, float top, float width, float height,
                          float submitLeft, float submitTop, float submitWidth, float submitHeight) {
        if (px >= submitLeft && px < submitLeft + submitWidth
                && py >= submitTop && py < submitTop + submitHeight) return Action.SUBMIT;
        if (px < left || px >= left + width || py < top || py >= top + height) return Action.CANCEL;

        float line = Math.max(24f, height / (mode == Mode.REGISTER ? 5.5f : 6.5f));
        float firstRow = top + Math.max(34f, height * 0.34f);
        int row = Math.round((py - firstRow) / line);
        float rowCenter = firstRow + row * line;
        if (row < 0 || row >= (mode == Mode.REGISTER ? 3 : 4)
                || Math.abs(py - rowCenter) > line * 0.48f) return Action.CANCEL;
        if (mode == Mode.REGISTER) {
            return row == 0 ? Action.ACCOUNT : row == 1 ? Action.PASSWORD : Action.CONFIRM;
        }
        switch (row) {
            case 0: return Action.ACCOUNT;
            case 1: return Action.OLD_PASSWORD;
            case 2: return Action.NEW_PASSWORD;
            default: return Action.CONFIRM;
        }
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
