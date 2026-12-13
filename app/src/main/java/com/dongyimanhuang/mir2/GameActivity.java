package com.dongyimanhuang.mir2;

import android.app.Activity;
import android.os.Bundle;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;

public class GameActivity extends Activity {
    static { System.loadLibrary("mir2engine"); }
    private static native String nativeScan(String root);
    private GameView gameView;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        String root=getIntent().getStringExtra("assetRoot");
        if(root==null) root="/storage/emulated/0/mir2";
        String report=nativeScan(root);
        gameView=new GameView(this,report);
        FrameLayout frame=new FrameLayout(this);
        frame.addView(gameView,new FrameLayout.LayoutParams(-1,-1));
        Button back=new Button(this); back.setText("返回控制台");
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
        frame.addView(back,bp); back.setOnClickListener(v->finish());
        setContentView(frame);
    }
    private static class GameView extends View {
        private final Paint p=new Paint(3);
        private final String report;
        private float x,y,stickX,stickY;
        private boolean dragging=false;
        private long last=System.currentTimeMillis();
        GameView(android.content.Context context,String r){super(context); report=r; setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float w=getWidth(),h=getHeight();
            c.drawColor(Color.rgb(26,29,24));
            p.setColor(Color.rgb(67,76,54)); c.drawRect(0,0,w,h,p);
            // Neutral test ground grid until a verified MAP decoder supplies tiles.
            p.setColor(Color.rgb(84,91,64)); p.setStrokeWidth(1);
            for(int yy=0;yy<h;yy+=48)c.drawLine(0,yy,w,yy,p);
            for(int xx=0;xx<w;xx+=48)c.drawLine(xx,0,xx,h,p);
            if(x==0){x=w*.5f;y=h*.55f;}
            long now=System.currentTimeMillis(); float dt=Math.min(.05f,(now-last)/1000f);last=now;
            if(dragging){x+=stickX*170*dt;y+=stickY*170*dt;}
            x=Math.max(24,Math.min(w-24,x));y=Math.max(24,Math.min(h-24,y));
            p.setColor(Color.rgb(205,173,105)); c.drawCircle(x,y,15,p);
            p.setColor(Color.rgb(55,35,22)); c.drawRect(x-7,y-25,x+7,y+8,p);
            p.setColor(Color.WHITE);p.setTextSize(16);
            c.drawText("东夷蛮荒 · 本地素材诊断 / 走位输入测试",18,26,p);
            p.setTextSize(11); int yy=48;
            for(String line:report.split("\\n")){c.drawText(line,18,yy,p);yy+=15;if(yy>h-70)break;}
            p.setColor(0x88505050);c.drawCircle(75,h-78,55,p);
            p.setColor(0x99E0C58B);c.drawCircle(75+stickX*32,h-78+stickY*32,20,p);
            p.setColor(Color.WHITE);c.drawText("虚拟摇杆（角色测试点）",145,h-72,p);
            c.postInvalidateDelayed(16);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            float cx=75,cy=getHeight()-78;
            if(e.getAction()==MotionEvent.ACTION_DOWN||e.getAction()==MotionEvent.ACTION_MOVE){
                float dx=e.getX()-cx,dy=e.getY()-cy;
                if(e.getAction()==MotionEvent.ACTION_DOWN && Math.hypot(dx,dy)>100)return true;
                dragging=true; float len=(float)Math.hypot(dx,dy);
                stickX=len<8?0:dx/Math.max(55,len);stickY=len<8?0:dy/Math.max(55,len);
                stickX=Math.max(-1,Math.min(1,stickX));stickY=Math.max(-1,Math.min(1,stickY));return true;
            }
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){
                dragging=false;stickX=stickY=0;return true;
            }
            return true;
        }
    }
}