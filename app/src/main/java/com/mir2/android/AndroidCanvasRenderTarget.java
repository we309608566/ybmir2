package com.mir2.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;

import com.mir2.android.engine.CameraSystem;
import com.mir2.android.engine.SceneRenderer;
import com.mir2.android.engine.WzlWzxLibrary;

/** Android Canvas adapter; game commands see only SceneRenderer.DrawSurface. */
public final class AndroidCanvasRenderTarget implements SceneRenderer.RenderTarget, SceneRenderer.DrawSurface {
    private final Canvas canvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PorterDuffXfermode additiveBlend = new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private final AndroidFrameCache frameCache;
    private int passSaveCount = -1;
    private int cameraSaveCount = -1;

    public AndroidCanvasRenderTarget(Canvas canvas) {
        this(canvas, new AndroidFrameCache(24L * 1024L * 1024L));
    }

    public AndroidCanvasRenderTarget(Canvas canvas, AndroidFrameCache frameCache) {
        if (canvas == null) throw new IllegalArgumentException("canvas is required");
        if (frameCache == null) throw new IllegalArgumentException("frame cache is required");
        this.canvas = canvas;
        this.frameCache = frameCache;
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

    @Override public void textOutline(String value, float x, float y, float size, int color,
                                          int outlineColor, float outlineWidth) {
        if (value == null || value.isEmpty()) return;
        paint.setTextSize(size);
        paint.setStrokeWidth(Math.max(1f, outlineWidth));
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(outlineColor);
        canvas.drawText(value, x, y, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        canvas.drawText(value, x, y, paint);
    }

    @Override public float measureText(String value, float size) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(size);
        return value == null ? 0f : paint.measureText(value);
    }

    @Override public void circle(float centerX, float centerY, float radius, int color, float strokeWidth) {
        paint.setColor(color);
        paint.setStyle(strokeWidth > 0 ? Paint.Style.STROKE : Paint.Style.FILL);
        paint.setStrokeWidth(Math.max(1f, strokeWidth));
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Draws a frame using its original origin offset relative to the supplied logical anchor. */
    @Override public void drawFrame(WzlWzxLibrary.Frame frame, float anchorX, float anchorY) {
        drawFrameScaled(frame, anchorX, anchorY, 1f, 1f);
    }

    @Override public void drawFrameAdditiveScaled(WzlWzxLibrary.Frame frame, float anchorX, float anchorY,
                                                  float scaleX, float scaleY) {
        paint.setXfermode(additiveBlend);
        try {
            drawFrameScaled(frame, anchorX, anchorY, scaleX, scaleY);
        } finally {
            paint.setXfermode(null);
        }
    }

    @Override public void drawFrameScaled(WzlWzxLibrary.Frame frame, float anchorX, float anchorY,
                                          float scaleX, float scaleY) {
        if (frame == null) return;
        if (!(scaleX > 0f) || !(scaleY > 0f)) throw new IllegalArgumentException("frame scales must be positive");
        Bitmap bitmap = frameCache.bitmapFor(frame);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
        paint.setAlpha(255);
        paint.setFilterBitmap(false);
        float left = anchorX + frame.offsetX * scaleX;
        float top = anchorY + frame.offsetY * scaleY;
        RectF destination = new RectF(left, top,
                left + frame.width * scaleX, top + frame.height * scaleY);
        canvas.drawBitmap(bitmap, null, destination, paint);
    }
}
