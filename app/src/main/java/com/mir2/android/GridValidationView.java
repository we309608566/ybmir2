package com.mir2.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

import com.mir2.android.engine.CanvasViewport;

/**
 * Step-1 visual smoke test. Draws a logical 640x480 grid through the one
 * viewport transform; it is intentionally not a replacement game UI.
 */
public final class GridValidationView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final CanvasViewport viewport;

    public GridValidationView(Context context) {
        super(context);
        float density = getResources().getDisplayMetrics().density;
        viewport = new CanvasViewport(1, 1, density);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;

        viewport.update(width, height, getResources().getDisplayMetrics().density);
        canvas.drawColor(0xff101820);
        int save = canvas.save();
        canvas.translate(viewport.offsetX(), viewport.offsetY());
        canvas.scale(viewport.scale(), viewport.scale());
        canvas.drawColor(0xff263238);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0xff607d8b);
        for (int x = 0; x <= 640; x += 40) {
            canvas.drawLine(x, 0, x, 480, paint);
        }
        for (int y = 0; y <= 480; y += 40) {
            canvas.drawLine(0, y, 640, y, paint);
        }

        paint.setStrokeWidth(2f);
        paint.setColor(0xffffc107);
        canvas.drawLine(320, 0, 320, 480, paint);
        canvas.drawLine(0, 240, 640, 240, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(14f);
        paint.setColor(0xffffffff);
        canvas.drawText("640 x 480 LOGICAL CANVAS", 16, 24, paint);
        canvas.drawText("CENTER 320,240", 330, 232, paint);
        canvas.restoreToCount(save);
    }
}
