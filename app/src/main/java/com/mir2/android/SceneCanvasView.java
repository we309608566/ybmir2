package com.mir2.android;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import com.mir2.android.engine.CameraSystem;
import com.mir2.android.engine.CanvasViewport;
import com.mir2.android.engine.SceneRenderer;

import java.util.ArrayList;
import java.util.List;

/** Android View adapter for the fixed 640x480 logical scene pipeline. */
public final class SceneCanvasView extends View {
    private final CanvasViewport viewport;
    private final CameraSystem camera = new CameraSystem(0f, 0f);
    private final SceneRenderer renderer = new SceneRenderer();
    private AndroidFrameCache frameCache;
    private float lastTouchX;
    private float lastTouchY;
    private boolean dragging;

    public SceneCanvasView(Context context) {
        super(context);
        viewport = new CanvasViewport(1, 1, getResources().getDisplayMetrics().density);
        frameCache = new AndroidFrameCache(32L * 1024L * 1024L);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(32L * 1024L * 1024L);
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (frameCache != null) frameCache.close();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        viewport.update(width, height, getResources().getDisplayMetrics().density);
        canvas.drawColor(0xff101820);
        int viewportSave = canvas.save();
        canvas.translate(viewport.offsetX(), viewport.offsetY());
        canvas.scale(viewport.scale(), viewport.scale());
        canvas.drawColor(0xff263238);

        AndroidCanvasRenderTarget target = new AndroidCanvasRenderTarget(canvas, frameCache);
        renderer.render(buildDiagnosticCommands(), camera, target);
        canvas.restoreToCount(viewportSave);
    }

    private List<SceneRenderer.DrawCommand> buildDiagnosticCommands() {
        List<SceneRenderer.DrawCommand> commands = new ArrayList<>();

        commands.add(command(SceneRenderer.Pass.GROUND, 0f, context -> {
            SceneRenderer.DrawSurface draw = context.surface();
            draw.fillRect(-2000, -2000, 2000, 2000, 0xff263238);
            for (int x = -2000; x <= 2000; x += 80) draw.line(x, -2000, x, 2000, 0xff455a64, 1f);
            for (int y = -2000; y <= 2000; y += 48) draw.line(-2000, y, 2000, y, 0xff455a64, 1f);
        }));
        commands.add(command(SceneRenderer.Pass.DECOR, 0f, context ->
                context.surface().strokeRect(-96, -72, 96, 72, 0xff78909c, 2f)));
        commands.add(command(SceneRenderer.Pass.OBJECT, 0f, context -> {
            CameraSystem.Point center = context.worldToLogical(0f, 0f);
            context.surface().fillRect(center.x - 8, center.y - 12, center.x + 8, center.y + 12, 0xffffc107);
        }));
        commands.add(command(SceneRenderer.Pass.OVERLAY, 0f, context -> {
            SceneRenderer.DrawSurface draw = context.surface();
            draw.fillRect(0, 0, 640, 34, 0xdd101820);
            draw.text("SCENE ENGINE / 640 x 480", 14, 22, 14, 0xffffffff);
            draw.text("Drag to move camera - diagnostic only", 14, 462, 12, 0xffcfd8dc);
            draw.strokeRect(316, 236, 324, 244, 0xffffc107, 1f);
        }));
        return commands;
    }

    private interface DrawAction { void draw(SceneRenderer.RenderContext context); }

    private static SceneRenderer.DrawCommand command(SceneRenderer.Pass pass, float y, DrawAction action) {
        return new SceneRenderer.DrawCommand() {
            @Override public SceneRenderer.Pass pass() { return pass; }
            @Override public float worldY() { return y; }
            @Override public void draw(SceneRenderer.RenderContext context) { action.draw(context); }
        };
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        float y = event.getY();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!viewport.isInsideCanvas(x, y)) return false;
                lastTouchX = x;
                lastTouchY = y;
                dragging = true;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging) return false;
                CanvasViewport.Point previous = viewport.physicalToLogical(lastTouchX, lastTouchY);
                CanvasViewport.Point current = viewport.physicalToLogical(x, y);
                camera.moveBy(previous.x - current.x, previous.y - current.y);
                lastTouchX = x;
                lastTouchY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return dragging;
        }
    }
}
