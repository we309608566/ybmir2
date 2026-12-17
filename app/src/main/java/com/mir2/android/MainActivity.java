package com.mir2.android;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import com.mir2.android.engine.Mir2ResourcePaths;
import com.mir2.android.engine.Mir2ServerConfig;
import com.mir2.android.engine.Mir2TcpSessionBackend;
import com.mir2.android.engine.Mir2MockLoginSession;

import java.io.File;
import java.io.IOException;

public final class MainActivity extends Activity {
    private boolean returningFromStorageSettings;
    private Mir2LoginCanvasView loginView;
    private Mir2AudioEngine audioEngine;
    private boolean sessionConfigured;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        loginView = new Mir2LoginCanvasView(this);
        setContentView(loginView);
        if (!Mir2StorageAccess.hasAccess(this)) {
            returningFromStorageSettings = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R;
            Mir2StorageAccess.request(this);
        } else {
            configureSessionFromFile();
            initializeAudioEngine();
        }
    }

    @Override protected void onPause() {
        // Do not resume a held joystick gesture after a phone call, app switch,
        // permission dialog, or screen lock. The next touch must start movement.
        if (loginView != null) loginView.pauseInput();
        if (audioEngine != null) audioEngine.pause();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (returningFromStorageSettings) {
            returningFromStorageSettings = false;
            if (Mir2StorageAccess.hasAccess(this)) {
                loginView.reloadResources();
                configureSessionFromFile();
                initializeAudioEngine();
            } else {
                Toast.makeText(this, "需要允许访问所有文件，才能读取 /storage/emulated/0/mir2 原始资源。",
                        Toast.LENGTH_LONG).show();
            }
        } else if (audioEngine != null) {
            audioEngine.resume();
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == Mir2StorageAccess.REQUEST_READ_STORAGE) {
            if (Mir2StorageAccess.hasAccess(this)) {
                loginView.reloadResources();
                configureSessionFromFile();
                initializeAudioEngine();
            } else {
                Toast.makeText(this, "需要存储读取权限，才能加载 mir2 原始资源。", Toast.LENGTH_LONG).show();
            }
        }
    }

    /**
     * Optional remote gate configuration. Without server.cfg the deterministic
     * local protocol server remains active. All gate operations are dispatched
     * by Mir2LoginCanvasView's serial worker, never from the Android UI thread.
     */
    private void configureSessionFromFile() {
        if (sessionConfigured || loginView == null) return;
        File configFile = new File(Mir2ResourcePaths.defaultLocation().root(), "server.cfg");
        if (!configFile.isFile()) return;
        try {
            Mir2ServerConfig config = Mir2ServerConfig.read(configFile);
            Mir2TcpSessionBackend backend = new Mir2TcpSessionBackend(
                    config.host, config.port, config.connectTimeoutMs, config.responseTimeoutMs);
            loginView.setSession(new Mir2MockLoginSession(backend, config.serverName));
            sessionConfigured = true;
            Toast.makeText(this, "已加载远程登录区服配置：" + config.serverName,
                    Toast.LENGTH_SHORT).show();
        } catch (IOException | RuntimeException invalidConfig) {
            Toast.makeText(this, "远程区服配置无效，继续使用本地模拟区：" + invalidConfig.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void initializeAudioEngine() {
        if (audioEngine != null) return;
        Mir2ResourcePaths paths = Mir2ResourcePaths.defaultLocation();
        File wavDirectory = paths.wav();
        if (!wavDirectory.isDirectory()) return;
        Mir2AudioEngine created = null;
        try {
            created = new Mir2AudioEngine(this, wavDirectory);
            File soundList = new File(wavDirectory, "sound.lst");
            if (soundList.isFile()) {
                try { created.loadSoundList(soundList); }
                catch (IOException | RuntimeException invalidSoundTable) { }
            }
            audioEngine = created;
            loginView.setAudioEngine(created);
        } catch (IOException | RuntimeException unavailableAudio) {
            if (created != null) created.close();
            // The original client also treats unavailable audio hardware/assets as non-fatal.
        }
    }

    @Override protected void onDestroy() {
        if (loginView != null) {
            loginView.setAudioEngine(null);
            loginView.closeSession();
        }
        if (audioEngine != null) {
            audioEngine.close();
            audioEngine = null;
        }
        super.onDestroy();
    }
}
