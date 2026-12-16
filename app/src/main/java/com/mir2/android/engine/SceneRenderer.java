package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Four-pass scene pipeline. Only world passes receive the camera transform. */
public final class SceneRenderer {
    public enum Pass { GROUND, DECOR, OBJECT, OVERLAY }

    public interface DrawCommand {
        Pass pass();
        float worldY();
        void draw(RenderContext context);
    }

    public interface RenderTarget {
        void beginPass(Pass pass);
        void applyCamera(CameraSystem camera);
        void clearCamera();
        void endFrame();
    }

    public static final class RenderContext {
        public final RenderTarget target;
        public final Pass pass;

        private final CameraSystem worldCamera;

        private RenderContext(RenderTarget target, CameraSystem camera, Pass pass) {
            this.target = target;
            this.worldCamera = camera;
            this.pass = pass;
        }

        /** World coordinates to logical coordinates; forbidden for UI commands. */
        public CameraSystem.Point worldToLogical(float x, float y) {
            if (pass == Pass.OVERLAY) {
                throw new IllegalStateException("Camera transform is forbidden in the UI overlay pass");
            }
            return worldCamera.worldToLogical(x, y);
        }
    }

    private static final Pass[] ORDER = {
            Pass.GROUND, Pass.DECOR, Pass.OBJECT, Pass.OVERLAY
    };

    public void render(List<DrawCommand> commands, CameraSystem camera, RenderTarget target) {
        if (commands == null || camera == null || target == null) {
            throw new IllegalArgumentException("commands, camera and target are required");
        }
        try {
            for (Pass pass : ORDER) {
                target.beginPass(pass);
                if (pass == Pass.OVERLAY) target.clearCamera();
                else target.applyCamera(camera);

                List<DrawCommand> selected = new ArrayList<>();
                for (DrawCommand command : commands) {
                    if (command == null) throw new IllegalArgumentException("null draw command");
                    if (command.pass() == pass) selected.add(command);
                }
                if (pass == Pass.OBJECT) {
                    Collections.sort(selected, Comparator.comparingDouble(DrawCommand::worldY));
                }
                RenderContext context = new RenderContext(target, camera, pass);
                for (DrawCommand command : selected) command.draw(context);
            }
        } finally {
            target.endFrame();
        }
    }
}
