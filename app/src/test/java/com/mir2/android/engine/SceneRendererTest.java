package com.mir2.android.engine;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class SceneRendererTest {
    private static final class FakeTarget implements SceneRenderer.RenderTarget {
        final List<String> events = new ArrayList<>();
        boolean cameraActive;
        @Override public void beginPass(SceneRenderer.Pass pass) { events.add("pass:" + pass); }
        @Override public void applyCamera(CameraSystem camera) { cameraActive = true; events.add("camera:on"); }
        @Override public void clearCamera() { cameraActive = false; events.add("camera:off"); }
    }

    private static SceneRenderer.DrawCommand command(SceneRenderer.Pass pass, float y, String name,
                                                       List<String> drawn, FakeTarget target) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return pass; }
            @Override public float worldY() { return y; }
            @Override public void draw(SceneRenderer.RenderContext context) {
                if (pass == SceneRenderer.Pass.OVERLAY) {
                    assertFalse(target.cameraActive);
                    try {
                        context.worldToLogical(10, 20);
                        fail("Overlay must not access world camera transforms");
                    } catch (IllegalStateException expected) {
                        // UI coordinates stay in logical space and never pass through Camera.
                    }
                } else {
                    assertTrue(target.cameraActive);
                    assertNotNull(context.worldToLogical(10, 20));
                }
                drawn.add(name);
            }
        };
    }

    @Test public void executesFourPassesInRequiredOrderAndSortsObjectsByY() {
        FakeTarget target = new FakeTarget();
        List<String> drawn = new ArrayList<>();
        List<SceneRenderer.DrawCommand> commands = Arrays.asList(
                command(SceneRenderer.Pass.OVERLAY, 0, "ui", drawn, target),
                command(SceneRenderer.Pass.OBJECT, 80, "upper", drawn, target),
                command(SceneRenderer.Pass.GROUND, 0, "ground", drawn, target),
                command(SceneRenderer.Pass.OBJECT, 20, "lower", drawn, target),
                command(SceneRenderer.Pass.DECOR, 0, "decor", drawn, target));
        new SceneRenderer().render(commands, new CameraSystem(100, 200), target);
        assertEquals(Arrays.asList("ground", "decor", "lower", "upper", "ui"), drawn);
        assertEquals(Arrays.asList(
                "pass:GROUND", "camera:on",
                "pass:DECOR", "camera:on",
                "pass:OBJECT", "camera:on",
                "pass:OVERLAY", "camera:off",
                "camera:off"), target.events);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingCamera() {
        new SceneRenderer().render(new ArrayList<>(), null, new FakeTarget());
    }
}
