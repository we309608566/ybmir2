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
        boolean frameEnded;
        @Override public void beginPass(SceneRenderer.Pass pass) { events.add("pass:" + pass); }
        @Override public void applyCamera(CameraSystem camera) { cameraActive = true; events.add("camera:on"); }
        @Override public void clearCamera() { cameraActive = false; events.add("camera:off"); }
        @Override public SceneRenderer.DrawSurface drawSurface() { return new SceneRenderer.DrawSurface() {
            @Override public void fillRect(float l, float t, float r, float b, int c) { }
            @Override public void strokeRect(float l, float t, float r, float b, int c, float w) { }
            @Override public void line(float x1, float y1, float x2, float y2, int c, float w) { }
            @Override public void text(String v, float x, float y, float s, int c) { }
            @Override public void circle(float x, float y, float r, int c, float w) { }
            @Override public void drawFrame(WzlWzxLibrary.Frame frame, float x, float y) { }
            @Override public void drawFrameScaled(WzlWzxLibrary.Frame frame, float x, float y, float sx, float sy) { }
            @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame frame, float x, float y, float sx, float sy) { }
        }; }
        @Override public void endFrame() { frameEnded = true; events.add("frame:end"); }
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
                    } catch (IllegalStateException expected) { }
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
        assertTrue(target.frameEnded);
        assertEquals(Arrays.asList(
                "pass:GROUND", "camera:on",
                "pass:DECOR", "camera:on",
                "pass:OBJECT", "camera:on",
                "pass:OVERLAY", "camera:off",
                "frame:end"), target.events);
    }

    @Test public void overlayContextDoesNotExposeCameraReference() {
        FakeTarget target = new FakeTarget();
        final SceneRenderer.RenderContext[] captured = new SceneRenderer.RenderContext[1];
        List<SceneRenderer.DrawCommand> commands = Arrays.asList(new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OVERLAY; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { captured[0] = context; }
        });
        new SceneRenderer().render(commands, new CameraSystem(0, 0), target);
        for (java.lang.reflect.Field field : captured[0].getClass().getFields()) {
            assertNotEquals("camera", field.getName());
            assertNotEquals("target", field.getName());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingCamera() {
        new SceneRenderer().render(new ArrayList<>(), null, new FakeTarget());
    }

    @Test public void alwaysEndsFrameWhenDrawCommandFails() {
        FakeTarget target = new FakeTarget();
        List<SceneRenderer.DrawCommand> commands = Arrays.asList(new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.GROUND; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { throw new RuntimeException("draw failed"); }
        });
        try {
            new SceneRenderer().render(commands, new CameraSystem(0, 0), target);
            fail("expected draw failure");
        } catch (RuntimeException expected) {
            assertTrue(target.frameEnded);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsDrawCommandWithoutPass() {
        SceneRenderer.DrawCommand invalid = new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return null; }
            @Override public float worldY() { return 0; }
            @Override public void draw(SceneRenderer.RenderContext context) { }
        };
        new SceneRenderer().render(Arrays.asList(invalid), new CameraSystem(0, 0), new FakeTarget());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonFiniteObjectSortCoordinate() {
        SceneRenderer.DrawCommand invalid = new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return SceneRenderer.Pass.OBJECT; }
            @Override public float worldY() { return Float.NaN; }
            @Override public void draw(SceneRenderer.RenderContext context) { }
        };
        new SceneRenderer().render(Arrays.asList(invalid), new CameraSystem(0, 0), new FakeTarget());
    }
}
