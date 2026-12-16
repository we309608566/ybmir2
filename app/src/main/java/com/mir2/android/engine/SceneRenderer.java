package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Four-pass scene pipeline. Only world passes receive the camera transform. */
public final class SceneRenderer {
    public enum Pass { GROUND, DECOR, OBJECT, OVERLAY }

    /** Rendering primitives exposed to commands without leaking Android Canvas or RenderTarget. */
    public interface DrawSurface {
        void fillRect(float left, float top, float right, float bottom, int color);
        void strokeRect(float left, float top, float right, float bottom, int color, float width);
        void line(float x1, float y1, float x2, float y2, int color, float width);
        void text(String value, float x, float y, float size, int color);
        default void textOutline(String value, float x, float y, float size, int color,
                                 int outlineColor, float outlineWidth) {
            text(value, x, y, size, color);
        }
        default void textBoldOutline(String value, float x, float y, float size, int color,
                                     int outlineColor, float outlineWidth) {
            textOutline(value, x, y, size, color, outlineColor, outlineWidth);
        }
        default float measureText(String value, float size) {
            return value == null ? 0f : value.length() * size * 0.6f;
        }
        default float measureBoldText(String value, float size) {
            return measureText(value, size);
        }
        void circle(float centerX, float centerY, float radius, int color, float strokeWidth);
        void drawFrame(WzlWzxLibrary.Frame frame, float anchorX, float anchorY);
        void drawFrameScaled(WzlWzxLibrary.Frame frame, float anchorX, float anchorY,
                             float scaleX, float scaleY);
        /** Additive blend used by original selection effects and light overlays. */
        default void drawFrameAdditiveScaled(WzlWzxLibrary.Frame frame, float anchorX, float anchorY,
                                             float scaleX, float scaleY) {
            drawFrameScaled(frame, anchorX, anchorY, scaleX, scaleY);
        }
    }

    public interface DrawCommand {
        Pass pass();
        float worldY();
        void draw(RenderContext context);
    }

    public interface RenderTarget {
        void beginPass(Pass pass);
        void applyCamera(CameraSystem camera);
        void clearCamera();
        DrawSurface drawSurface();
        void endFrame();
    }

    public static final class RenderContext {
        public final Pass pass;
        private final CameraSystem worldCamera;
        private final DrawSurface surface;

        private RenderContext(CameraSystem camera, Pass pass, DrawSurface surface) {
            this.worldCamera = camera;
            this.pass = pass;
            this.surface = surface;
        }

        /** Draw through the renderer-owned abstraction, never through a platform Canvas. */
        public DrawSurface surface() { return surface; }

        /** World coordinates to logical coordinates; forbidden for UI commands. */
        public CameraSystem.Point worldToLogical(float x, float y) {
            if (pass == Pass.OVERLAY) {
                throw new IllegalStateException("Camera transform is forbidden in the UI overlay pass");
            }
            return worldCamera.worldToLogical(x, y);
        }
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    private static final Pass[] ORDER = {
            Pass.GROUND, Pass.DECOR, Pass.OBJECT, Pass.OVERLAY
    };

    public void render(List<DrawCommand> commands, CameraSystem camera, RenderTarget target) {
        if (commands == null || camera == null || target == null) {
            throw new IllegalArgumentException("commands, camera and target are required");
        }
        for (DrawCommand command : commands) {
            if (command == null) throw new IllegalArgumentException("null draw command");
            Pass commandPass = command.pass();
            if (commandPass == null) throw new IllegalArgumentException("draw command pass is required");
            if (commandPass == Pass.OBJECT && !isFinite(command.worldY())) {
                throw new IllegalArgumentException("object draw command worldY must be finite");
            }
        }
        DrawSurface surface = target.drawSurface();
        if (surface == null) throw new IllegalArgumentException("render target must provide a draw surface");
        try {
            for (Pass pass : ORDER) {
                target.beginPass(pass);
                if (pass == Pass.OVERLAY) target.clearCamera();
                else target.applyCamera(camera);

                List<DrawCommand> selected = new ArrayList<>();
                for (DrawCommand command : commands) {
                    if (command.pass() == pass) selected.add(command);
                }
                if (pass == Pass.OBJECT) {
                    Collections.sort(selected, Comparator.comparingDouble(DrawCommand::worldY));
                }
                RenderContext context = new RenderContext(camera, pass, surface);
                for (DrawCommand command : selected) command.draw(context);
            }
        } finally {
            target.endFrame();
        }
    }
}
