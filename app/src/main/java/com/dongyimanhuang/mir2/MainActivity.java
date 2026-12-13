package com.dongyimanhuang.mir2;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.method.ScrollingMovementMethod;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private static final String PREFS_NAME = "mir2_launcher_prefs";
    private Button btnTabClient, btnTabM2, btnTabService;
    private LinearLayout panelClient, panelM2, panelService;
    private EditText etServerHost, etServerPort, etAssetDir, etGameName, etMapPath;
    private CheckBox cbBgm, cbSfx;
    private TextView tvM2Status, tvServiceList, tvLog, tvBottomStatus;
    private boolean isM2Running = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        bindViews();
        loadPrefs();
        setupEvents();
        tvLog.setMovementMethod(new ScrollingMovementMethod());
        requestStoragePermissionIfNeeded();
        checkMir2Directory(false);
        switchTab(0);
    }

    private void bindViews() {
        btnTabClient=findViewById(R.id.btnTabClient); btnTabM2=findViewById(R.id.btnTabM2);
        btnTabService=findViewById(R.id.btnTabService);
        panelClient=findViewById(R.id.panelClient); panelM2=findViewById(R.id.panelM2);
        panelService=findViewById(R.id.panelService);
        etServerHost=findViewById(R.id.etServerHost); etServerPort=findViewById(R.id.etServerPort);
        etAssetDir=findViewById(R.id.etAssetDir); etGameName=findViewById(R.id.etGameName);
        etMapPath=findViewById(R.id.etMapPath); cbBgm=findViewById(R.id.cbBgm); cbSfx=findViewById(R.id.cbSfx);
        tvM2Status=findViewById(R.id.tvM2Status); tvServiceList=findViewById(R.id.tvServiceList);
        tvLog=findViewById(R.id.tvLog); tvBottomStatus=findViewById(R.id.tvBottomStatus);
    }

    private void setupEvents() {
        btnTabClient.setOnClickListener(v -> switchTab(0));
        btnTabM2.setOnClickListener(v -> switchTab(1));
        btnTabService.setOnClickListener(v -> switchTab(2));
        findViewById(R.id.btnCheckDir).setOnClickListener(v -> { requestStoragePermissionIfNeeded(); checkMir2Directory(true); });
        findViewById(R.id.btnSaveClient).setOnClickListener(v -> {
            savePrefs(); toast("设置已保存"); appendLog("已保存客户端与 M2 设置。");
        });
        findViewById(R.id.btnResetClient).setOnClickListener(v -> {
            etServerHost.setText("127.0.0.1"); etServerPort.setText("7000");
            etAssetDir.setText("/storage/emulated/0/mir2"); etGameName.setText("东夷蛮荒");
            etMapPath.setText("/storage/emulated/0/mir2/map"); cbBgm.setChecked(true); cbSfx.setChecked(true);
            savePrefs(); appendLog("已恢复默认配置。");
        });
        findViewById(R.id.btnStartM2).setOnClickListener(v -> setM2RunningState(true));
        findViewById(R.id.btnStopM2).setOnClickListener(v -> setM2RunningState(false));
        findViewById(R.id.btnRestartM2).setOnClickListener(v -> {
            appendLog("正在重启服务模块（当前为阶段 1 状态演示，尚未启动真实 M2 内核）...");
            setM2RunningState(false); setM2RunningState(true);
        });
        findViewById(R.id.btnClearLog).setOnClickListener(v -> tvLog.setText(""));
        findViewById(R.id.btnEnterGame).setOnClickListener(v -> {
            if (!checkMir2Directory(false)) {
                toastLong("请先确保本地 mir2 目录及 data/map/wav 完整"); switchTab(0); return;
            }
            savePrefs();
            Intent game = new Intent(MainActivity.this, GameActivity.class);
            game.putExtra("assetRoot", etAssetDir.getText().toString().trim());\n            game.putExtra("bgm", cbBgm.isChecked());\n            game.putExtra("sfx", cbSfx.isChecked());
            startActivity(game);
            appendLog("已进入阶段 2 本地模拟画面：尝试读取 MAP 并启动 LOGIN / 进图 / MOVE 本地消息循环。");
        });
    }

    private void switchTab(int index) {
        panelClient.setVisibility(index==0?View.VISIBLE:View.GONE);
        panelM2.setVisibility(index==1?View.VISIBLE:View.GONE);
        panelService.setVisibility(index==2?View.VISIBLE:View.GONE);
        btnTabClient.setBackgroundTintList(getColorStateList(index==0?R.color.tab_selected:R.color.tab_unselected));
        btnTabM2.setBackgroundTintList(getColorStateList(index==1?R.color.tab_selected:R.color.tab_unselected));
        btnTabService.setBackgroundTintList(getColorStateList(index==2?R.color.tab_selected:R.color.tab_unselected));
    }

    private void setM2RunningState(boolean running) {
        isM2Running=running;
        String state=running?"运行中（界面状态模拟，M2 尚未接入）":"已停止";
        tvM2Status.setText("服务状态："+state);
        String s=running?"运行中（模拟）":"已停止";
        tvServiceList.setText("LoginGate (7000): "+s+"\nGameGate (7200): "+s+"\nSelGate (7100): "+s+
                "\nLoginSvr (5500): "+s+"\nGameSvr (5000): "+s+"\nDBSvr (SQLite): "+s);
        appendLog(running?"服务状态切换为运行中（阶段 1 仅为 UI 状态，不代表真实服务已启动）。":"服务状态切换为已停止。");
        updateBottomStatus();
    }

    private boolean checkMir2Directory(boolean showToast) {
        String path=etAssetDir.getText().toString().trim();
        File root=new File(path);
        if (!root.isDirectory()) {
            String m="目录不存在或无权限："+path; appendLog(m);
            if(showToast) toastLong(m); updateBottomStatus(); return false;
        }
        boolean data=findSubDirCaseInsensitive(root,"data")!=null;
        boolean map=findSubDirCaseInsensitive(root,"map")!=null;
        boolean wav=findSubDirCaseInsensitive(root,"wav")!=null;
        String summary="目录检查 ["+path+"] -> data:"+(data?"OK":"缺")+" | map:"+(map?"OK":"缺")+" | wav:"+(wav?"OK":"缺");
        appendLog(summary); if(showToast) toastLong(summary); updateBottomStatus();
        return data&&map&&wav;
    }

    private File findSubDirCaseInsensitive(File parent,String name) {
        File[] files=parent.listFiles(); if(files==null) return null;
        for(File f:files) if(f.isDirectory()&&f.getName().equalsIgnoreCase(name)) return f;
        return null;
    }
    private void updateBottomStatus() {
        tvBottomStatus.setText("状态："+(isM2Running?"运行状态模拟":"待机")+" | 版本：0.0.4");
    }
    private void appendLog(String line) {
        String time=new SimpleDateFormat("HH:mm:ss",Locale.getDefault()).format(new Date());
        tvLog.append("["+time+"] "+line+"\n");
        int scroll=tvLog.getLayout()==null?0:tvLog.getLayout().getLineTop(tvLog.getLineCount())-tvLog.getHeight();
        if(scroll>0) tvLog.scrollTo(0,scroll);
    }
    private void requestStoragePermissionIfNeeded() {
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R&&!Environment.isExternalStorageManager()) {
            appendLog("需要授予“所有文件访问权限”才能读取外部 mir2 素材目录。");
            try {
                Intent i=new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:"+getPackageName())); startActivity(i);
            } catch(Exception e) {
                try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                catch(Exception ignored) { appendLog("无法打开文件访问权限设置页："+e.getMessage()); }
            }
        }
    }
    @Override protected void onResume() {
        super.onResume();
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.R&&Environment.isExternalStorageManager()&&tvLog!=null)
            appendLog("已获得所有文件访问权限。");
    }
    private void savePrefs() {
        getSharedPreferences(PREFS_NAME,MODE_PRIVATE).edit()
            .putString("host",etServerHost.getText().toString()).putString("port",etServerPort.getText().toString())
            .putString("assetDir",etAssetDir.getText().toString()).putString("gameName",etGameName.getText().toString())
            .putString("mapPath",etMapPath.getText().toString()).putBoolean("bgm",cbBgm.isChecked())
            .putBoolean("sfx",cbSfx.isChecked()).apply();
    }
    private void loadPrefs() {
        SharedPreferences p=getSharedPreferences(PREFS_NAME,MODE_PRIVATE);
        etServerHost.setText(p.getString("host","127.0.0.1")); etServerPort.setText(p.getString("port","7000"));
        etAssetDir.setText(p.getString("assetDir","/storage/emulated/0/mir2"));
        etGameName.setText(p.getString("gameName","东夷蛮荒"));
        etMapPath.setText(p.getString("mapPath","/storage/emulated/0/mir2/map"));
        cbBgm.setChecked(p.getBoolean("bgm",true)); cbSfx.setChecked(p.getBoolean("sfx",true));
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void toastLong(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
