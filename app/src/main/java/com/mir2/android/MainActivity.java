package com.mir2.android;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private boolean returningFromStorageSettings;
    private Mir2LoginCanvasView loginView;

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
        }
    }

    @Override protected void onPause() {
        // Do not resume a held joystick gesture after a phone call, app switch,
        // permission dialog, or screen lock. The next touch must start movement.
        if (loginView != null) loginView.pauseInput();
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (returningFromStorageSettings) {
            returningFromStorageSettings = false;
            if (Mir2StorageAccess.hasAccess(this)) {
                loginView.reloadResources();
            } else {
                Toast.makeText(this, "需要允许访问所有文件，才能读取 /storage/emulated/0/mir2 原始资源。",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == Mir2StorageAccess.REQUEST_READ_STORAGE) {
            if (Mir2StorageAccess.hasAccess(this)) loginView.reloadResources();
            else Toast.makeText(this, "需要存储读取权限，才能加载 mir2 原始资源。", Toast.LENGTH_LONG).show();
        }
    }
}
