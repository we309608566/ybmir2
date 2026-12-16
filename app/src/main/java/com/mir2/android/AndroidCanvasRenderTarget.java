package com.mir2.android;

import android.graphics.Canvas;
import android.graphics.Paint;

import com.mir2.android.engine.CameraSystem;
import com.mir2.android.engine.SceneRenderer;

/** Android Canvas adapter; game commands see only SceneRenderer.DrawSurface. */
public final class AndroidCanvasRenderTarget implements SceneRenderer.RenderTarget, SceneRenderer.DrawSurface {
    private final Canvas canvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int passSaveCount = -1;
    private int cameraSaveCount = -1;

    public AndroidCanvasRenderTarget(Canvas canvas) {
        if (canvas == null) throw new IllegalArgumentException("canvas is required");
        this.canvas = canvas;
    }

    @Override public SceneRenderer.DrawSurface drawSurface() { return this; }

    @Override public void beginPass(SceneRenderer.Pass pass) {
        clearCamera();
        if (passSaveCount >= 0) canvas.restoreToCount(passSaveCount);
        passSaveCount = canvas.save();
    }

    @Override public void applyCamera(CameraSystem camera) {
        if (camera == null) throw new IllegalArgumentException("camera is required");
        clearCamera();
        cameraSaveCount = canvas.save();
        canvas.translate(CameraSystem.VIEW_CENTER_X - camera.centerWorldX(),
                CameraSystem.VIEW_CENTER_Y - camera.centerWorldY());
    }

    @Override public void clearCamera() {
        if (cameraSaveCount >= 0) {
            canvas.restoreToCount(cameraSaveCount);
            cameraSaveCount = -1;
        }
    }

    @Override public void endFrame() {
        clearCamera();
        if (passSaveCount >= 0) {
            canvas.restoreToCount(passSaveCount);
            passSaveCount = -1;
        }
    }

    @Override public void fillRect(float left, float top, float right, float bottom, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawRect(left, top, right, bottom, paint);
    }

    @Override public void strokeRect(float left, float top, float right, float bottom, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override public void line(float x1, float y1, float x2, float y2, int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawLine(x1, y1, x2, y2, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override public void text(String value, float x, float y, float size, int color) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(size);
        paint.setColor(color);
        canvas.drawText(value, x, y, paint);
    }
}
