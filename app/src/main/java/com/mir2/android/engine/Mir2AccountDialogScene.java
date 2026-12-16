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
        final float left = (CanvasViewport.LOGICAL_WIDTH - panel.width * SCALE) / 2f
                - panel.offsetX * SCALE;
        final float top = (CanvasViewport.LOGICAL_HEIGHT - panel.height * SCALE) / 2f
                - panel.offsetY * SCALE;
        final float x = left;
        final float y = top;
        final float w = panel.width * SCALE;
        final float h = panel.height * SCALE;
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        commands.add(command(context -> context.surface().drawFrameScaled(panel, x, y, SCALE, SCALE)));
        if (submit != null) {
            commands.add(command(context -> context.surface().drawFrameScaled(submit,
                    x + w * 0.5f - submit.width * SCALE * 0.5f - submit.offsetX * SCALE,
                    y + h - submit.height * SCALE - 8f - submit.offsetY * SCALE, SCALE, SCALE)));
        }
        float line = Math.max(24f, h / (mode == Mode.REGISTER ? 5.5f : 6.5f));
        float textX = x + 24f;
        float textY = y + Math.max(34f, h * 0.34f);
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

    public Action hit(float px, float py) {
        Mir2OriginalUiManifest.Rect panel = dialogBounds();
        if (!panel.contains(px, py)) return Action.CANCEL;
        float relativeY = (py - panel.y) / panel.height;
        if (relativeY > 0.78f) return Action.SUBMIT;
        if (relativeY < 0.40f) return Action.ACCOUNT;
        if (mode == Mode.REGISTER) {
            if (relativeY < 0.61f) return Action.PASSWORD;
            return Action.CONFIRM;
        }
        if (relativeY < 0.55f) return Action.OLD_PASSWORD;
        if (relativeY < 0.72f) return Action.NEW_PASSWORD;
        return Action.CONFIRM;
    }

    public Mir2OriginalUiManifest.Rect dialogBounds() {
        // The frame's actual dimensions are used when rendering. This conservative
        // logical hit rectangle keeps the modal centered and scales with the canvas.
        return new Mir2OriginalUiManifest.Rect(
                CanvasViewport.LOGICAL_WIDTH * 0.25f,
                CanvasViewport.LOGICAL_HEIGHT * 0.20f,
                CanvasViewport.LOGICAL_WIDTH * 0.50f,
                CanvasViewport.LOGICAL_HEIGHT * 0.60f);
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
