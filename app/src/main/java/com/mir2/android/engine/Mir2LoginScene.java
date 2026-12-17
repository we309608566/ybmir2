package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original-asset login scene command builder; it never synthesizes replacement artwork. */
public final class Mir2LoginScene {
    public static final String DEFAULT_ACCOUNT = "111111";
    public static final String DEFAULT_PASSWORD = "111111";
    private static final float ORIGINAL_UI_SCALE = CanvasViewport.LOGICAL_WIDTH
            / (float) Mir2OriginalUiManifest.REFERENCE_WIDTH;

    private final Mir2MapScene.FrameProvider frames;

    public Mir2LoginScene(Mir2MapScene.FrameProvider frames) {
        if (frames == null) throw new IllegalArgumentException("original frame provider is required");
        this.frames = frames;
    }

    public List<SceneRenderer.DrawCommand> buildCommands(String account, String password) throws IOException {
        WzlWzxLibrary.Frame background = readRequiredFrame(
                Mir2OriginalUiManifest.CHARACTER_SELECT_LIBRARY,
                Mir2OriginalUiManifest.LOGIN_BACKGROUND_FRAME, "login background");
        WzlWzxLibrary.Frame panel = readRequiredFrame(
                Mir2OriginalUiManifest.UI_LIBRARY,
                Mir2OriginalUiManifest.LOGIN_PANEL_FRAME, "login panel");

        String shownAccount = account == null || account.isEmpty() ? DEFAULT_ACCOUNT : account;
        String shownPassword = password == null || password.isEmpty() ? DEFAULT_PASSWORD : password;
        Mir2OriginalUiManifest.Rect panelRect = Mir2OriginalUiManifest.loginPanel();
        Mir2OriginalUiManifest.Rect accountRect = Mir2OriginalUiManifest.accountField();
        Mir2OriginalUiManifest.Rect passwordRect = Mir2OriginalUiManifest.passwordField();

        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        commands.add(command(context -> context.surface().drawFrameScaled(
                background, 0, 0, ORIGINAL_UI_SCALE, ORIGINAL_UI_SCALE)));
        commands.add(command(context -> {
            SceneRenderer.DrawSurface draw = context.surface();
            // panelRect describes the intended visible rectangle; compensate
            // for the frame origin so its artwork remains centered there.
            draw.drawFrameScaled(panel,
                    panelRect.x - panel.offsetX * ORIGINAL_UI_SCALE,
                    panelRect.y - panel.offsetY * ORIGINAL_UI_SCALE,
                    ORIGINAL_UI_SCALE, ORIGINAL_UI_SCALE);
            draw.text(shownAccount, accountRect.x, accountRect.y + accountRect.height - 2,
                    11, 0xffffffff);
            draw.text(mask(shownPassword), passwordRect.x, passwordRect.y + passwordRect.height - 2,
                    11, 0xffffffff);
        }));
        return Collections.unmodifiableList(commands);
    }

    private WzlWzxLibrary.Frame readRequiredFrame(String library, int frameIndex, String role)
            throws IOException {
        try {
            WzlWzxLibrary.Frame frame = frames.readFrame(library, frameIndex);
            if (frame == null) {
                throw new IOException("sparse/empty frame (null)");
            }
            return frame;
        } catch (IOException | RuntimeException failure) {
            throw new IOException("Cannot load " + role + " " + library + "[" + frameIndex
                    + "]: " + failure.getMessage(), failure);
        }
    }

    public boolean hitSubmit(float logicalX, float logicalY) {
        return Mir2OriginalUiManifest.loginButtonHitZones().get(0).contains(logicalX, logicalY);
    }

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
