package com.mir2.android.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Deterministic four-pass scene pipeline.
 * Scene drawing uses logical coordinates; only world passes receive CameraSystem.
 * UI/overlay is deliberately drawn last without a camera transform.
 */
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
    }

    public static final class RenderContext {
        public final RenderTarget target;
        public final CameraSystem camera;
        public final Pass pass;

        private RenderContext(RenderTarget target, CameraSystem camera, Pass pass) {
            this.target = target;
            this.camera = camera;
            this.pass = pass;
        }

        /** Overlay coordinates are already logical UI coordinates and cannot use the world camera. */
        public CameraSystem.Point worldToLogical(float x, float y) {
            if (pass == Pass.OVERLAY) {
                throw new IllegalStateException("Camera transform is forbidden in the UI overlay pass");
            }
            return camera.worldToLogical(x, y);
        }
    }

    private static final Pass[] ORDER = {
            Pass.GROUND, Pass.DECOR, Pass.OBJECT, Pass.OVERLAY
    };

    public void render(List<DrawCommand> commands, CameraSystem camera, RenderTarget target) {
        if (commands == null || camera == null || target == null) {
            throw new IllegalArgumentException("commands, camera and target are required");
        }
        for (Pass pass : ORDER) {
            target.beginPass(pass);
            if (pass == Pass.OVERLAY) {
                target.clearCamera();
            } else {
                target.applyCamera(camera);
            }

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
        target.clearCamera();
    }
}
