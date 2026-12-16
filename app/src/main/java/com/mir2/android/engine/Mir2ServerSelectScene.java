package com.mir2.android.engine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Original Delphi server-selection dialog and its baked button artwork. */
public final class Mir2ServerSelectScene {
    public static final int PANEL_FRAME = 256;
    public static final int BUTTON_NORMAL_FRAME = 286;
    public static final int BUTTON_PRESSED_FRAME = 287;
    public static final int MAX_SERVERS = 6;
    public static final float BUTTON_WIDTH = 180f;
    public static final float BUTTON_HEIGHT = 35f;

    private final Mir2MapScene.FrameProvider frames;
    private final List<Server> servers;

    public Mir2ServerSelectScene(Mir2MapScene.FrameProvider frames, List<Server> servers) {
        if (frames == null || servers == null) throw new IllegalArgumentException("frames and servers are required");
        if (servers.isEmpty() || servers.size() > MAX_SERVERS) throw new IllegalArgumentException("server count must be 1..6");
        this.frames = frames;
        this.servers = Collections.unmodifiableList(new ArrayList<>(servers));
    }

    public List<SceneRenderer.DrawCommand> buildCommands() throws IOException {
        return buildCommands(-1);
    }

    /** Builds the baked normal/pressed button artwork for the currently touched server row. */
    public List<SceneRenderer.DrawCommand> buildCommands(int pressedServerIndex) throws IOException {
        if (pressedServerIndex < -1 || pressedServerIndex >= servers.size()) {
            throw new IllegalArgumentException("pressed server index is outside the server list");
        }
        WzlWzxLibrary.Frame panel = required(PANEL_FRAME, "server selection panel");
        float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
        // Panel artwork is centered by its visible bounds; child controls stay
        // relative to that visible panel rather than its un-offset frame origin.
        float panelLeft = (CanvasViewport.LOGICAL_WIDTH - panel.width * scale) / 2f;
        float panelTop = (CanvasViewport.LOGICAL_HEIGHT - panel.height * scale) / 2f;
        float panelAnchorX = panelLeft - panel.offsetX * scale;
        float panelAnchorY = panelTop - panel.offsetY * scale;
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();
        commands.add(command(context -> context.surface().drawFrameScaled(
                panel, panelAnchorX, panelAnchorY, scale, scale)));
        for (int i = 0; i < servers.size(); i++) {
            final int index = i;
            final WzlWzxLibrary.Frame button = required(
                    index == pressedServerIndex ? BUTTON_PRESSED_FRAME : BUTTON_NORMAL_FRAME,
                    index == pressedServerIndex ? "pressed server button" : "server button");
            float buttonX = panelLeft + (panel.width - button.width) * scale / 2f
                    - button.offsetX * scale;
            float buttonY = panelTop + buttonTop(i, servers.size()) * scale
                    - button.offsetY * scale;
            final float visibleButtonX = buttonX + button.offsetX * scale;
            final float visibleButtonY = buttonY + button.offsetY * scale;
            commands.add(command(context -> {
                SceneRenderer.DrawSurface surface = context.surface();
                surface.drawFrameScaled(button, buttonX, buttonY, scale, scale);
                String label = servers.get(index).name + statusText(servers.get(index).status);
                float textSize = 11f * scale;
                float textWidth = surface.measureText(label, textSize);
                float textX = visibleButtonX + (button.width * scale - textWidth) / 2f;
                surface.text(label, textX, visibleButtonY + 23f * scale,
                        textSize, statusColor(servers.get(index).status));
            }));
        }
        return Collections.unmodifiableList(commands);
    }

    public int hitServer(float logicalX, float logicalY) throws IOException {
        WzlWzxLibrary.Frame panel = required(PANEL_FRAME, "server selection panel");
        float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
        // Center the visible bitmap, not its un-offset Delphi origin.
        float panelLeft = (CanvasViewport.LOGICAL_WIDTH - panel.width * scale) / 2f;
        float panelTop = (CanvasViewport.LOGICAL_HEIGHT - panel.height * scale) / 2f;
        WzlWzxLibrary.Frame button = required(BUTTON_NORMAL_FRAME, "server button");
        float buttonAnchorX = panelLeft + (panel.width - button.width) * scale / 2f
                - button.offsetX * scale;
        float buttonWidth = button.width * scale;
        float buttonHeight = button.height * scale;
        for (int i = 0; i < servers.size(); i++) {
            float buttonAnchorY = panelTop + buttonTop(i, servers.size()) * scale
                    - button.offsetY * scale;
            // drawFrameScaled adds the frame offset; test the resulting visible rectangle.
            float visibleLeft = buttonAnchorX + button.offsetX * scale;
            float visibleTop = buttonAnchorY + button.offsetY * scale;
            if (logicalX >= visibleLeft && logicalX < visibleLeft + buttonWidth
                    && logicalY >= visibleTop && logicalY < visibleTop + buttonHeight) return i;
        }
        return -1;
    }

    /** The close X is baked into frame 256; the original client uses a transparent 24x24 hit zone. */
    public boolean hitClose(float logicalX, float logicalY) throws IOException {
        WzlWzxLibrary.Frame panel = required(PANEL_FRAME, "server selection panel");
        float scale = CanvasViewport.LOGICAL_WIDTH / 800f;
        float panelLeft = (CanvasViewport.LOGICAL_WIDTH - panel.width * scale) / 2f;
        float panelTop = (CanvasViewport.LOGICAL_HEIGHT - panel.height * scale) / 2f;
        float left = panelLeft + 244f * scale;
        float top = panelTop + 26f * scale;
        return logicalX >= left && logicalX < left + 24f * scale
                && logicalY >= top && logicalY < top + 24f * scale;
    }

    private WzlWzxLibrary.Frame required(int index, String label) throws IOException {
        WzlWzxLibrary.Frame frame = frames.readFrame(Mir2OriginalUiManifest.SERVER_UI_LIBRARY, index);
        if (frame == null) throw new IOException("original " + label + " frame is missing: " + index);
        return frame;
    }

    private static float buttonTop(int index, int count) {
        if (count == 1) return 204f;
        if (count == 2) return index == 0 ? 190f : 235f;
        float first = count == 3 ? 155f : 100f;
        return first + index * 45f;
    }

    private static int statusColor(int status) {
        switch (status) {
            case 0: return 0xff404040;
            case 1: return 0xff00ff00;
            case 2: return 0xff008000;
            case 3: return 0xff800000;
            case 4: return 0xffff0000;
            default: return 0xffffff00;
        }
    }

    private static String statusText(int status) {
        switch (status) {
            case 0: return "(维护)";
            case 1: return "(正常)";
            case 2: return "(流畅)";
            case 3: return "(繁忙)";
            case 4: return "(满员)";
            default: return "";
        }
    }

    private interface DrawAction { void draw(SceneRenderer.RenderContext context); }

    private static SceneRenderer.DrawCommand command(DrawAction action) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { action.draw(context); }
        };
    }

    public static final class Server {
        public final String name;
        /** 0 maintenance, 1 normal, 2 smooth, 3 busy, 4 full. */
        public final int status;
        public Server(String name, int status) {
            if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("server name is required");
            this.name = name;
            this.status = status;
        }
    }
}
