package com.mir2.android;

import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

import com.mir2.android.engine.CanvasViewport;
import com.mir2.android.engine.Mir2AssetStore;
import com.mir2.android.engine.Mir2LoginScene;
import com.mir2.android.engine.Mir2MockLoginSession;
import com.mir2.android.engine.Mir2ResourcePaths;
import com.mir2.android.engine.Mir2ServerSelectScene;
import com.mir2.android.engine.SceneRenderer;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** Direct-start original-asset login canvas. No launcher or diagnostic shell is shown. */
public final class Mir2LoginCanvasView extends View {
    private final CanvasViewport viewport;
    private final SceneRenderer renderer = new SceneRenderer();
    private AndroidFrameCache frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
    private Mir2AssetStore assets;
    private List<SceneRenderer.DrawCommand> loginCommands = Collections.emptyList();
    private String loadError = "正在检查 /storage/emulated/0/mir2/data 原始素材…";
    private boolean showingServerSelect;
    private String selectedServerName;
    private final Mir2MockLoginSession session = new Mir2MockLoginSession();
    private Mir2ServerSelectScene serverScene;

    public Mir2LoginCanvasView(Context context) {
        super(context);
        viewport = new CanvasViewport(1, 1, getResources().getDisplayMetrics().density);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setFocusable(true);
        reloadResources();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
        }
    }

    /** Re-run after the platform storage permission flow returns. */
    public synchronized void reloadResources() {
        if (frameCache == null || frameCache.isClosed()) {
            frameCache = new AndroidFrameCache(48L * 1024L * 1024L);
        }
        closeAssets();
        loginCommands = Collections.emptyList();
        showingServerSelect = false;
        selectedServerName = null;
        serverScene = null;
        Mir2ResourcePaths paths = Mir2ResourcePaths.defaultLocation();
        if (!paths.data().isDirectory()) {
            loadError = "缺少原始资源目录：/storage/emulated/0/mir2/data";
            invalidate();
            return;
        }
        try {
            assets = new Mir2AssetStore(paths, 4, 192);
            Mir2LoginScene scene = new Mir2LoginScene(assets::readFrame);
            loginCommands = scene.buildCommands(
                    Mir2LoginScene.DEFAULT_ACCOUNT, Mir2LoginScene.DEFAULT_PASSWORD);
            serverScene = new Mir2ServerSelectScene(assets::readFrame,
                    java.util.Collections.singletonList(
                            new Mir2ServerSelectScene.Server("本地模拟区", 1)));
            loadError = null;
        } catch (IOException | RuntimeException error) {
            closeAssets();
            loadError = "原版登录素材加载失败：" + error.getMessage();
        }
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) return;
        viewport.update(width, height, getResources().getDisplayMetrics().density);
        canvas.drawColor(0xff000000);
        int save = canvas.save();
        canvas.translate(viewport.offsetX(), viewport.offsetY());
        canvas.scale(viewport.scale(), viewport.scale());
        canvas.drawColor(0xff000000);
        if (loadError == null && !loginCommands.isEmpty()) {
            renderer.render(loginCommands, new com.mir2.android.engine.CameraSystem(0, 0),
                    new AndroidCanvasRenderTarget(canvas, frameCache));
            if (selectedServerName != null) {
                AndroidCanvasRenderTarget target = new AndroidCanvasRenderTarget(canvas, frameCache);
                target.text("已选择区服：" + selectedServerName, 12, 466, 12, 0xffffffff);
                target.endFrame();
            }
        } else {
            AndroidCanvasRenderTarget target = new AndroidCanvasRenderTarget(canvas, frameCache);
            target.text("MIR2 ORIGINAL CLIENT", 18, 34, 18, 0xffffffff);
            target.text(loadError == null ? "Login assets are unavailable." : loadError,
                    18, 66, 13, 0xffffcc80);
            target.text("Required external assets: /storage/emulated/0/mir2/data",
                    18, 94, 12, 0xffcccccc);
            target.endFrame();
        }
        canvas.restoreToCount(save);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        if (loadError != null || loginCommands.isEmpty()) return true;
        CanvasViewport.Point point = viewport.physicalToLogical(event.getX(), event.getY());
        try {
            if (showingServerSelect) {
                int selected = serverScene.hitServer(point.x, point.y);
                if (selected >= 0) {
                    if (session.selectServer(selected)) {
                        selectedServerName = session.selectedServer();
                        invalidate();
                    }
                }
            } else {
                Mir2LoginScene scene = new Mir2LoginScene(assets::readFrame);
                if (scene.hitSubmit(point.x, point.y)
                        && session.submitLogin(Mir2MockLoginSession.DEFAULT_ACCOUNT,
                                Mir2MockLoginSession.DEFAULT_PASSWORD)) {
                    loginCommands = serverScene.buildCommands();
                    showingServerSelect = true;
                    selectedServerName = null;
                    invalidate();
                }
            }
        } catch (IOException | RuntimeException error) {
            loadError = "原版区服素材加载失败：" + error.getMessage();
            invalidate();
        }
        return true;
    }

    private synchronized void closeAssets() {
        if (assets != null) {
            try { assets.close(); } catch (IOException ignored) { }
            assets = null;
        }
    }

    @Override protected void onDetachedFromWindow() {
        closeAssets();
        if (frameCache != null) frameCache.close();
        super.onDetachedFromWindow();
    }
}
