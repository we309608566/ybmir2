package com.dongyimanhuang.mir2;

import android.app.Activity;
import android.os.Bundle;
import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.media.MediaPlayer;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public class GameActivity extends Activity {
    static { System.loadLibrary("mir2engine"); }
    private static native String nativeScan(String root);
    private GameView gameView;
    private MediaPlayer player;
    private LocalGameStore saveStore;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        String root=getIntent().getStringExtra("assetRoot");
        if(root==null) root="/storage/emulated/0/mir2";
        String report=nativeScan(root);
        boolean bgm=getIntent().getBooleanExtra("bgm",true);
        boolean sfx=getIntent().getBooleanExtra("sfx",true);
        saveStore=new LocalGameStore(this);\n        LocalGameStore.Player saved=saveStore.loadPlayer();\n        gameView=new GameView(this,new File(root),report,saved,saveStore);
        FrameLayout frame=new FrameLayout(this);
        frame.addView(gameView,new FrameLayout.LayoutParams(-1,-1));
        Button back=new Button(this); back.setText("返回控制台");
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
        frame.addView(back,bp); back.setOnClickListener(v->finish());
        setContentView(frame);
        if(bgm && sfx) startOptionalWav(new File(root));
    }
    private void startOptionalWav(File root) {
        File dir=findDir(root,"wav"); if(dir==null)return;
        File wav=findFirst(dir,".wav"); if(wav==null)return;
        try { player=new MediaPlayer(); player.setDataSource(wav.getAbsolutePath()); player.setLooping(true); player.setOnPreparedListener(MediaPlayer::start); player.setOnErrorListener((mp,what,extra)->{mp.reset();return true;}); player.prepareAsync(); }
        catch(Exception ignored) { if(player!=null){player.release();player=null;} }
    }
    private static File findDir(File p,String n){File[] a=p.listFiles();if(a==null)return null;for(File f:a)if(f.isDirectory()&&f.getName().equalsIgnoreCase(n))return f;return null;}
    private static File findFirst(File d,String ext){File[] a=d.listFiles();if(a==null)return null;Arrays.sort(a,(x,y)->x.getName().compareToIgnoreCase(y.getName()));for(File f:a){if(f.isDirectory()){File q=findFirst(f,ext);if(q!=null)return q;}else if(f.getName().toLowerCase(Locale.ROOT).endsWith(ext))return f;}return null;}
    @Override protected void onDestroy(){if(gameView!=null)gameView.saveNow();if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();player=null;}if(saveStore!=null)saveStore.close();super.onDestroy();}

    private static class LocalSimDriver {
        static class Msg { final String type; final float x,y; final int dir,action; Msg(String t,float a,float b,int d,int ac){type=t;x=a;y=b;dir=d;action=ac;} }
        final Queue<Msg> inbound=new ConcurrentLinkedQueue<>(), outbound=new ConcurrentLinkedQueue<>();
        float x=20,y=20; int dir=0,action=0; boolean entered=false;
        void send(Msg m){outbound.offer(m);pump();}
        void pump(){Msg m;while((m=outbound.poll())!=null){if(m.type.equals("LOGIN")){inbound.offer(new Msg("LOGIN_OK",x,y,dir,0));}else if(m.type.equals("ENTER_MAP")){entered=true;inbound.offer(new Msg("MAP_ENTER_OK",x,y,dir,0));}else if(m.type.equals("MOVE")){x=m.x;y=m.y;dir=m.dir;action=m.action;inbound.offer(new Msg("MOVE_ACK",x,y,dir,action));}}}
        void drain(){Msg m;while((m=inbound.poll())!=null){x=m.x;y=m.y;dir=m.dir;action=m.action;}}
    }

    private static class MapData {
        int width,height; short[] ground,objects; String name,error;
        static MapData load(File root) {
            MapData best=null; File mapDir=findDir(root,"map"); if(mapDir==null)return null;
            ArrayList<File> files=new ArrayList<>(); collectMaps(mapDir,files);
            files.sort((a,b)->Long.compare(b.length(),a.length()));
            String last="未找到 .map 文件";
            for(File f:files){try{
                if(f.length()<52)throw new IOException("文件不足52字节");
                RandomAccessFile in=new RandomAccessFile(f,"r");
                int w=readU16(in),h=readU16(in);
                long cells=(long)w*h;
                if(w<1||h<1||w>4096||h>4096||cells>2000000||52L+cells*12L>in.length())throw new IOException("宽高或12字节瓦片区长度异常");
                in.seek(52); MapData m=new MapData();m.width=w;m.height=h;m.name=f.getName();m.ground=new short[(int)cells];m.objects=new short[(int)cells];
                byte[] rec=new byte[12];
                for(int i=0;i<cells;i++){in.readFully(rec);m.ground[i]=(short)((rec[0]&255)|((rec[1]&255)<<8));m.objects[i]=(short)((rec[4]&255)|((rec[5]&255)<<8));}
                in.close();return m;
            }catch(Exception e){last=f.getName()+": "+e.getMessage();}}
            MapData m=new MapData();m.error=last;return m;
        }
        static int readU16(RandomAccessFile f)throws IOException{return f.readUnsignedByte()|(f.readUnsignedByte()<<8);}
        static void collectMaps(File d,List<File> out){File[] a=d.listFiles();if(a==null)return;for(File f:a){if(f.isDirectory())collectMaps(f,out);else if(f.getName().toLowerCase(Locale.ROOT).endsWith(".map"))out.add(f);}}
    }

    private static class GameView extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); final File root; final String scan;\n        final LocalGameStore store; final LocalGameStore.Player playerState; long lastSave=0;
        final LocalSimDriver sim=new LocalSimDriver(); final MapData map;
        float sx,sy; boolean dragging=false; float worldX=20,worldY=20; long last=System.currentTimeMillis(); int frame=0;
        GameView(android.content.Context c,File r,String report,LocalGameStore.Player saved,LocalGameStore db){super(c);root=r;scan=report;store=db;playerState=saved;map=MapData.load(root);worldX=saved.x;worldY=saved.y;sim.x=worldX;sim.y=worldY;sim.send(new LocalSimDriver.Msg("LOGIN",0,0,0,0));sim.drain();sim.send(new LocalSimDriver.Msg("ENTER_MAP",0,0,0,0));sim.drain();if(map!=null&&map.width>0&&worldX<=0&&worldY<=0){worldX=map.width/2f;worldY=map.height/2f;sim.x=worldX;sim.y=worldY;}setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        void saveNow(){if(store==null||playerState==null)return;playerState.x=worldX;playerState.y=worldY;playerState.mapName=map!=null&&map.name!=null?map.name:"0";store.savePlayer(playerState);}\n        void text(Canvas c,String s,float x,float y,int size,int color){p.setColor(color);p.setTextSize(size);c.drawText(s,x,y,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();c.drawColor(Color.rgb(27,25,23));long now=System.currentTimeMillis();float dt=Math.min(.05f,(now-last)/1000f);last=now;
            if(dragging){float mag=(float)Math.hypot(sx,sy);float speed=mag>.72f?5.2f:2.7f;worldX+=sx*speed*dt;worldY+=sy*speed*dt;int d=direction(sx,sy);sim.send(new LocalSimDriver.Msg("MOVE",worldX,worldY,d,mag>.72f?2:1));}else sim.send(new LocalSimDriver.Msg("MOVE",worldX,worldY,sim.dir,0));
            sim.drain();worldX=sim.x;worldY=sim.y;frame++;\n            if(now-lastSave>3000){saveNow();lastSave=now;}
            if(map!=null&&map.width>0)drawMap(c,w,h);else drawFallback(c,w,h);
            drawActor(c,w/2f,h/2f,sim.dir,sim.action,frame);
            p.setColor(0x88505050);c.drawCircle(76,h-78,55,p);p.setColor(0x99E0C58B);c.drawCircle(76+sx*32,h-78+sy*32,20,p);
            text(c,"东夷蛮荒 · LocalSim / SQLite",18,24,17,Color.WHITE);
            text(c,"通信: LOGIN_OK / MAP_ENTER_OK / MOVE_ACK",18,43,11,Color.WHITE);
            text(c,"MAP: "+(map!=null&&map.width>0?map.name+" "+map.width+"x"+map.height+" tiles="+(map.width*map.height):"未解析 · "+(map==null?"map目录缺失":map.error)),18,59,11,Color.YELLOW);
            text(c,"存档: SQLite自动保存坐标；M2战斗/刷怪核心尚未接入",18,75,11,Color.rgb(255,190,140));
            text(c,"角色: "+(dragging?(sim.action==2?"跑步":"行走"):"站立")+"  坐标:"+String.format(Locale.US,"%.1f,%.1f",worldX,worldY)+"  朝向:"+sim.dir,18,91,11,Color.WHITE);
            int yy=107;for(String line:scan.split("\\n")){if(yy>h-120)break;text(c,line,18,yy,9,0xffd4d4d4);yy+=12;}
            postInvalidateDelayed(33);
        }
        void drawMap(Canvas c,float w,float h){int tile=42;int radiusX=(int)(w/tile)+4,radiusY=(int)(h/tile)+4;int cx=Math.round(worldX),cy=Math.round(worldY);
            for(int y=Math.max(0,cy-radiusY);y<Math.min(map.height,cy+radiusY);y++)for(int x=Math.max(0,cx-radiusX);x<Math.min(map.width,cx+radiusX);x++){
                int idx=y*map.width+x;float px=w/2+(x-worldX-y+worldY)*tile*.5f;float py=h/2+(x-worldX+y-worldY)*tile*.25f;
                int id=map.ground[idx]&0xffff;int shade=70+(id*17%48);p.setColor(Color.rgb(shade,shade+12,shade-8));Path d=new Path();d.moveTo(px,py-tile*.25f);d.lineTo(px+tile*.5f,py);d.lineTo(px,py+tile*.25f);d.lineTo(px-tile*.5f,py);d.close();c.drawPath(d,p);p.setColor(0x55302018);p.setStyle(Paint.Style.STROKE);c.drawPath(d,p);p.setStyle(Paint.Style.FILL);
                if(map.objects[idx]!=0){p.setColor(0xff76513a);c.drawRect(px-6,py-26,px+6,py,p);p.setColor(0xffc49a62);c.drawRect(px-4,py-22,px+4,py-4,p);}
            }
        }
        void drawFallback(Canvas c,float w,float h){p.setColor(0xff4b5944);c.drawRect(0,0,w,h,p);for(int y=0;y<h+48;y+=48)for(int x=0;x<w+48;x+=48){p.setColor(((x+y)/48%2==0)?0xff687451:0xff596746);c.drawRect(x,y,x+46,y+46,p);}}
        void drawActor(Canvas c,float x,float y,int dir,int action,int f){p.setColor(0x66000000);c.drawOval(x-17,y+18,x+17,y+27,p);p.setColor(0xffb88755);c.drawOval(x-10,y-28,x+10,y-7,p);p.setColor(0xff5b3024);c.drawArc(x-11,y-30,x+11,y-8,180,180,true,p);p.setColor(0xffa63f35);c.drawRoundRect(x-13,y-9,x+13,y+20,5,5,p);p.setColor(0xffd7c49a);c.drawLine(x-8,y+1,x-19,y+12,p);c.drawLine(x+8,y+1,x+19,y+12,p);p.setColor(0xff30251e);float leg=action==0?0:(f%12<6?4:-4);c.drawLine(x-6,y+18,x-8+leg,y+31,p);c.drawLine(x+6,y+18,x+8-leg,y+31,p);}
        int direction(float x,float y){if(Math.abs(x)>Math.abs(y))return x>0?2:6;return y>0?4:0;}
        @Override public boolean onTouchEvent(MotionEvent e){float cx=76,cy=getHeight()-78;int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_MOVE){float dx=e.getX()-cx,dy=e.getY()-cy;if(a==MotionEvent.ACTION_DOWN&&Math.hypot(dx,dy)>110)return true;dragging=true;float len=(float)Math.hypot(dx,dy);sx=len<7?0:dx/Math.max(55,len);sy=len<7?0:dy/Math.max(55,len);sx=Math.max(-1,Math.min(1,sx));sy=Math.max(-1,Math.min(1,sy));return true;}if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){dragging=false;sx=sy=0;sim.send(new LocalSimDriver.Msg("MOVE",worldX,worldY,sim.dir,0));return true;}return true;}
    }
}