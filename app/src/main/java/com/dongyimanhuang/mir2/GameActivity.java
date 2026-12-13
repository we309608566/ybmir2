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
    private static native void nativeStartWorld(String root,String mapName,float x,float y,int hp,int mp,int exp,int level,int maxHp,int maxMp);
    private static native void nativeMoveWorld(float x,float y,int dir,int action);
    private static native void nativeAttackWorld();
    private static native void nativePickupWorld();
    private static native void nativeSkillWorld();
    private static native String nativePollWorld();
    private static native void nativeStopWorld();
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
        saveStore=new LocalGameStore(this);
        LocalGameStore.Player saved=saveStore.loadPlayer();
        gameView=new GameView(this,new File(root),report,saved,saveStore);
        getSharedPreferences("mir2_launcher_prefs",MODE_PRIVATE).edit().putBoolean("coreRunning",true).apply();
        FrameLayout frame=new FrameLayout(this);
        frame.addView(gameView,new FrameLayout.LayoutParams(-1,-1));
        Button back=new Button(this); back.setText("返回控制台");
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.RIGHT);
        frame.addView(back,bp); back.setOnClickListener(v->finish());
        LinearLayout actions=new LinearLayout(this); actions.setOrientation(LinearLayout.VERTICAL);
        Button attack=new Button(this); attack.setText("攻击"); attack.setOnClickListener(v->nativeAttackWorld());
        Button pickup=new Button(this); pickup.setText("拾取"); pickup.setOnClickListener(v->nativePickupWorld());
        Button skill=new Button(this); skill.setText("施法"); skill.setOnClickListener(v->nativeSkillWorld());
        actions.addView(attack); actions.addView(skill); actions.addView(pickup);
        FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(-2,-2,Gravity.RIGHT|Gravity.BOTTOM); frame.addView(actions,ap);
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
    @Override protected void onDestroy(){if(gameView!=null)gameView.saveNow();nativeStopWorld();getSharedPreferences("mir2_launcher_prefs",MODE_PRIVATE).edit().putBoolean("coreRunning",false).apply();if(player!=null){try{player.stop();}catch(Exception ignored){}player.release();player=null;}if(saveStore!=null)saveStore.close();super.onDestroy();}

    private static class MapData {
        int width,height; int[] ground,middle,objects,objectFiles; boolean[] blocked; String name,error;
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
                if(w<1||h<1||w>4096||h>4096||cells>2000000)throw new IOException("地图宽高异常");
                long payload=in.length()-52;if(payload%cells!=0)throw new IOException("地图瓦片区长度不整除");int recordSize=(int)(payload/cells);if(recordSize!=12&&recordSize!=14)throw new IOException("仅支持12/14字节经典瓦片记录");
                in.seek(52); MapData m=new MapData();m.width=w;m.height=h;m.name=f.getName();m.ground=new int[(int)cells];m.middle=new int[(int)cells];m.objects=new int[(int)cells];m.objectFiles=new int[(int)cells];m.blocked=new boolean[(int)cells];
                byte[] rec=new byte[recordSize];
                for(int x=0;x<w;x++)for(int y=0;y<h;y++){in.readFully(rec);int idx=(h-1-y)*w+x;int b=readU16(rec,0),mid=readU16(rec,2),o=readU16(rec,4);m.ground[idx]=((b&0x7fff)>0?(b&0x7fff)-1:-1);m.middle[idx]=((mid&0x7fff)>0?(mid&0x7fff)-1:-1);m.objects[idx]=((o&0x7fff)>0?(o&0x7fff)-1:-1);m.objectFiles[idx]=rec[10]&255;m.blocked[idx]=((b|o)&0x8000)!=0;}
                in.close();return m;
            }catch(Exception e){last=f.getName()+": "+e.getMessage();}}
            MapData m=new MapData();m.error=last;return m;
        }
        static int readU16(RandomAccessFile f)throws IOException{return f.readUnsignedByte()|(f.readUnsignedByte()<<8);}
        static int readU16(byte[] b,int i){return (b[i]&255)|((b[i+1]&255)<<8);}
        static void collectMaps(File d,List<File> out){File[] a=d.listFiles();if(a==null)return;for(File f:a){if(f.isDirectory())collectMaps(f,out);else if(f.getName().toLowerCase(Locale.ROOT).endsWith(".map"))out.add(f);}}
    }

    private static class GameView extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); final File root; final String scan;
        final LocalGameStore store; final LocalGameStore.Player playerState; long lastSave=0;
        final MapData map; WilArchive tileArchive,objectArchive; WzlArchive tilesWzl,smTilesWzl; final HashMap<Integer,WzlArchive> objectWzls=new HashMap<>(); final HashMap<Integer,WzlArchive.Frame> tilesFrames=new HashMap<>(),smTilesFrames=new HashMap<>(); final HashMap<Integer,HashMap<Integer,WzlArchive.Frame>> objectFramesWzl=new HashMap<>(); String wilReport="WIL未加载",wzlReport="WZL未加载"; final HashMap<Integer,WilArchive.Frame> tileFrames=new HashMap<>(),objectFrames=new HashMap<>(); int currentDir=0,currentAction=0,mobCount=0,lootCount=0,inventoryCount=0; String eventText="M2核心启动中";
        final ArrayList<MobView> mobPositions=new ArrayList<>(); final ArrayList<PointF> lootPositions=new ArrayList<>();
        static class MobView { float x,y; int hp,maxHp; MobView(float x,float y,int hp,int maxHp){this.x=x;this.y=y;this.hp=hp;this.maxHp=Math.max(1,maxHp);} }
        float sx,sy,serverX=20,serverY=20; boolean dragging=false; float worldX=20,worldY=20; long last=System.currentTimeMillis(); int frame=0;
        GameView(android.content.Context c,File r,String report,LocalGameStore.Player saved,LocalGameStore db){super(c);root=r;scan=report;store=db;playerState=saved;map=MapData.load(root);loadWilArchives();loadWzlArchives();worldX=saved.x;worldY=saved.y;if(map!=null&&map.width>0&&(worldX<0||worldY<0||worldX>=map.width||worldY>=map.height)){worldX=map.width/2f;worldY=map.height/2f;}inventoryCount=store.getInventoryCount();nativeStartWorld(root.getAbsolutePath(),map!=null&&map.name!=null?map.name:"",worldX,worldY,saved.hp,saved.mp,saved.exp,saved.level,saved.maxHp,saved.maxMp);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}

        void loadWilArchives(){
            File data=findDir(root,"data");if(data==null){wilReport="data目录缺失";return;}
            ArrayList<File> files=new ArrayList<>();collectWil(data,files);int opened=0,frames=0;StringBuilder errors=new StringBuilder();
            for(File file:files){try{WilArchive a=WilArchive.open(file);opened++;frames+=a.frameCount;String n=file.getName().toLowerCase(Locale.ROOT);
                if(tileArchive==null&&(n.contains("tile")||n.contains("ground")))tileArchive=a;
                else if(objectArchive==null&&(n.contains("object")||n.contains("smobj")))objectArchive=a;
                else a.close();
            }catch(Exception e){if(errors.length()<300)errors.append(file.getName()).append(":").append(e.getMessage()).append("; ");}}
            wilReport="WIL库:"+opened+" 帧:"+frames+" 地表:"+(tileArchive==null?"无":tileArchive.frameCount)+" 物件:"+(objectArchive==null?"无":objectArchive.frameCount)+(errors.length()>0?" 异常:"+errors:"");
        }
        void loadWzlArchives(){
            File data=findDir(root,"data");if(data==null){wzlReport="data目录缺失";return;}
            ArrayList<File> files=new ArrayList<>();collectWzl(data,files);int opened=0,totalFrames=0;StringBuilder errors=new StringBuilder();
            for(File file:files){try{WzlArchive a=WzlArchive.open(file);opened++;totalFrames+=a.frameCount;String n=file.getName().toLowerCase(Locale.ROOT);
                if(n.equalsIgnoreCase("tiles1.wzl"))tilesWzl=a;
                else if(n.equalsIgnoreCase("smtiles1.wzl"))smTilesWzl=a;
                else if(n.matches("objects[0-9]+\\.wzl")){String digits=n.replace("objects","").replace(".wzl","");int k=Integer.parseInt(digits)-1;if(k>=0&&k<16)objectWzls.put(k,a);else a.close();}
                else a.close();
            }catch(Exception e){if(errors.length()<700)errors.append(file.getName()).append(": ").append(e.getMessage()).append("; ");}}
            wzlReport="WZL扫描:"+opened+"库/索引帧:"+totalFrames+" Tiles:"+(tilesWzl==null?"无":new File(tilesWzl.path).getName()+"("+tilesWzl.frameCount+")")+" SmTiles:"+(smTilesWzl==null?"无":new File(smTilesWzl.path).getName()+"("+smTilesWzl.frameCount+")")+" Objects:"+objectWzls.size()+(errors.length()>0?" 失败:"+errors:"");
        }
        static void collectWzl(File d,List<File> out){File[] a=d.listFiles();if(a==null)return;for(File f:a){if(f.isDirectory())collectWzl(f,out);else if(f.getName().toLowerCase(Locale.ROOT).endsWith(".wzl"))out.add(f);}}
        WzlArchive.Frame wzlFrame(WzlArchive archive,HashMap<Integer,WzlArchive.Frame> cache,int id){if(archive==null||id<0||id>=archive.frameCount)return null;WzlArchive.Frame f=cache.get(id);if(f!=null)return f;try{f=archive.readFrame(id);if(f!=null)cache.put(id,f);}catch(Exception e){eventText="WZL帧解码失败 "+new File(archive.path).getName()+"#"+id+": "+e.getMessage();}return f;}
        static void collectWil(File d,List<File> out){File[] a=d.listFiles();if(a==null)return;for(File f:a){if(f.isDirectory())collectWil(f,out);else if(f.getName().toLowerCase(Locale.ROOT).endsWith(".wil"))out.add(f);}}
        WilArchive.Frame frame(WilArchive archive,HashMap<Integer,WilArchive.Frame> cache,int id){if(archive==null||id<0||id>=archive.frameCount)return null;WilArchive.Frame f=cache.get(id);if(f!=null)return f;try{f=archive.readFrame(id);if(f!=null)cache.put(id,f);}catch(Exception e){eventText="帧解码失败 #"+id+": "+e.getMessage();}return f;}
        void saveNow(){if(store==null||playerState==null)return;playerState.x=worldX;playerState.y=worldY;playerState.mapName=map!=null&&map.name!=null?map.name:"0";store.savePlayer(playerState);}
        void updateWorldState(String raw){if(raw==null)return;String[] parts=raw.split("\\|",4);String[] v=parts[0].split(",");try{if(v.length>=10){serverX=Float.parseFloat(v[0]);serverY=Float.parseFloat(v[1]);if(!dragging){worldX=serverX;worldY=serverY;}playerState.hp=Integer.parseInt(v[2]);playerState.mp=Integer.parseInt(v[3]);mobCount=Integer.parseInt(v[4]);lootCount=Integer.parseInt(v[5]);playerState.exp=Integer.parseInt(v[6]);playerState.level=Integer.parseInt(v[7]);playerState.maxHp=Integer.parseInt(v[8]);playerState.maxMp=Integer.parseInt(v[9]);}}catch(Exception ignored){}if(parts.length>1&&!parts[1].isEmpty()){String[] ev=parts[1].split(";");for(String e:ev){eventText=prettyEvent(e);store.logEvent(e);if(e.startsWith("PICKUP:ITEM_1001")){store.addItem(1001,"测试掉落物",1);inventoryCount=store.getInventoryCount();saveNow();}if(e.startsWith("MOVE_REJECT")){worldX=serverX;worldY=serverY;}}}
            parseMobs(parts.length>2?parts[2]:"");parsePositions(parts.length>3?parts[3]:"",lootPositions);}
        String prettyEvent(String e){
            if(e.startsWith("ATTACK_ACTION:")){String mob="目标",damage="?",hp="?";for(String part:e.split(":")){if(part.startsWith("MOB_"))mob="怪物"+part.substring(4);else if(part.startsWith("DAMAGE_"))damage=part.substring(7);else if(part.startsWith("HP_"))hp=part.substring(3);}return "攻击命中："+mob+"，伤害 "+damage+"，剩余HP "+hp;}
            if(e.startsWith("ATTACK_MISS:"))return e.contains("NO_TARGET_IN_FRONT")?"攻击未命中：目标不在当前朝向":"附近无攻击目标";
            if(e.startsWith("MOB_DEAD:"))return "击杀怪物 #"+e.substring("MOB_DEAD:".length());
            if(e.startsWith("DROP:"))return "怪物死亡，掉落测试物品";
            if(e.startsWith("PICKUP:"))return "已拾取 测试掉落物 ×1";
            if(e.startsWith("PICKUP_MISS:"))return "附近无可拾取物品";
            if(e.startsWith("MOVE_REJECT"))return "移动受阻：前方不可通行";
            return e;
        }
        void parseMobs(String raw){mobPositions.clear();if(raw==null||raw.isEmpty())return;for(String item:raw.split(";")){String[] a=item.split(",");try{if(a.length>=4)mobPositions.add(new MobView(Float.parseFloat(a[0]),Float.parseFloat(a[1]),Integer.parseInt(a[2]),Integer.parseInt(a[3])));}catch(Exception ignored){}}}
        void parsePositions(String raw,ArrayList<PointF> out){out.clear();if(raw==null||raw.isEmpty())return;for(String item:raw.split(";")){String[] xy=item.split(",");try{if(xy.length==2)out.add(new PointF(Float.parseFloat(xy[0]),Float.parseFloat(xy[1])));}catch(Exception ignored){}}}
        void text(Canvas c,String s,float x,float y,int size,int color){p.setColor(color);p.setTextSize(size);c.drawText(s,x,y,p);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();c.drawColor(Color.rgb(27,25,23));long now=System.currentTimeMillis();float dt=Math.min(.05f,(now-last)/1000f);last=now;
            if(dragging){float mag=(float)Math.hypot(sx,sy);float speed=mag>.72f?5.2f:2.7f;worldX+=sx*speed*dt;worldY+=sy*speed*dt;currentDir=direction(sx,sy);currentAction=mag>.72f?2:1;nativeMoveWorld(worldX,worldY,currentDir,currentAction);}else{currentAction=0;nativeMoveWorld(worldX,worldY,currentDir,0);}
            updateWorldState(nativePollWorld());frame++;
            if(now-lastSave>3000){saveNow();lastSave=now;}
            if(map!=null&&map.width>0)drawMap(c,w,h);else drawFallback(c,w,h);
            drawActor(c,w/2f,h/2f,currentDir,currentAction,frame);
            p.setColor(0x88505050);c.drawCircle(76,h-78,55,p);p.setColor(0x99E0C58B);c.drawCircle(76+sx*32,h-78+sy*32,20,p);
            text(c,"东夷蛮荒 · C++ M2单机核心 / SQLite",18,24,17,Color.WHITE);
            text(c,"世界线程: 运行中  怪物:"+mobCount+" 地面物品:"+lootCount+"  HP:"+playerState.hp+" MP:"+playerState.mp,18,43,11,Color.WHITE);
            text(c,"MAP: "+(map!=null&&map.width>0?map.name+" "+map.width+"x"+map.height+" 地面/中层/物件/阻挡已解析":"未解析 · "+(map==null?"map目录缺失":map.error)),18,59,11,Color.YELLOW);
            text(c,"最近提示: "+eventText,18,75,11,Color.rgb(255,210,150));
            text(c,"角色: "+(dragging?(currentAction==2?"跑步":"行走"):"站立")+"  坐标:"+String.format(Locale.US,"%.1f,%.1f",worldX,worldY)+"  朝向:"+currentDir+"  EXP:"+playerState.exp+"  背包:"+inventoryCount,18,91,11,Color.WHITE);
            text(c,wilReport,18,107,10,Color.CYAN);
            text(c,wzlReport,18,120,10,0xff8ee6a4);
            int yy=107;for(String line:scan.split("\\n")){if(yy>h-120)break;text(c,line,18,yy,9,0xffd4d4d4);yy+=12;}
            postInvalidateDelayed(33);
        }
        void drawMap(Canvas c,float w,float h){int tileW=48,tileH=32;int radiusX=(int)(w/tileW)+5,radiusY=(int)(h/tileH)+5;int cx=Math.round(worldX),cy=Math.round(worldY);
            int x0=Math.max(0,cx-radiusX),x1=Math.min(map.width,cx+radiusX),y0=Math.max(0,cy-radiusY),y1=Math.min(map.height,cy+radiusY);
            // Pass 1: ground tiles.
            for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int id=map.ground[y*map.width+x];WzlArchive.Frame fr=wzlFrame(tilesWzl,tilesFrames,id);if(fr!=null){float px=w/2+(x-worldX-y+worldY)*tileW*.5f,py=h/2+(x-worldX+y-worldY)*tileH*.5f;c.drawBitmap(fr.bitmap,px,py-fr.height,p);}}
            // Pass 2: middle tiles.
            for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int id=map.middle[y*map.width+x];WzlArchive.Frame fr=wzlFrame(smTilesWzl,smTilesFrames,id);if(fr!=null){float px=w/2+(x-worldX-y+worldY)*tileW*.5f,py=h/2+(x-worldX+y-worldY)*tileH*.5f;c.drawBitmap(fr.bitmap,px,py-fr.height,p);}}
            // Pass 3: object layers, selecting ObjectsN by the MAP record's object-file byte.
            for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int idx=y*map.width+x,id=map.objects[idx],fileIndex=map.objectFiles[idx];WzlArchive ar=objectWzls.get(fileIndex);HashMap<Integer,WzlArchive.Frame> cache=objectFramesWzl.get(fileIndex);if(cache==null){cache=new HashMap<>();objectFramesWzl.put(fileIndex,cache);}WzlArchive.Frame fr=wzlFrame(ar,cache,id);if(fr!=null){float px=w/2+(x-worldX-y+worldY)*tileW*.5f,py=h/2+(x-worldX+y-worldY)*tileH*.5f;c.drawBitmap(fr.bitmap,px-fr.px,py-fr.py-fr.height+tileH,p);}}
            for(MobView m:mobPositions){float mx=w/2+(m.x-worldX-m.y+worldY)*tileW*.5f;float my=h/2+(m.x-worldX+m.y-worldY)*tileH*.5f;p.setColor(0xff9e3d32);c.drawRoundRect(mx-8,my-23,mx+8,my+1,4,4,p);p.setColor(0xff241b18);c.drawRect(mx-12,my-30,mx+12,my-26,p);p.setColor(0xffb52f25);c.drawRect(mx-11,my-29,mx-11+22f*Math.max(0,m.hp)/m.maxHp,my-27,p);}
            for(PointF l:lootPositions){float lx=w/2+(l.x-worldX-l.y+worldY)*tileW*.5f;float ly=h/2+(l.x-worldX+l.y-worldY)*tileH*.5f;p.setColor(0xffffd45a);Path gem=new Path();gem.moveTo(lx,ly-5);gem.lineTo(lx+5,ly);gem.lineTo(lx,ly+5);gem.lineTo(lx-5,ly);gem.close();c.drawPath(gem,p);}
        }
        void drawFallback(Canvas c,float w,float h){p.setColor(0xff4b5944);c.drawRect(0,0,w,h,p);for(int y=0;y<h+48;y+=48)for(int x=0;x<w+48;x+=48){p.setColor(((x+y)/48%2==0)?0xff687451:0xff596746);c.drawRect(x,y,x+46,y+46,p);}}
        void drawActor(Canvas c,float x,float y,int dir,int action,int f){p.setColor(0x66000000);c.drawOval(x-17,y+18,x+17,y+27,p);p.setColor(0xffb88755);c.drawOval(x-10,y-28,x+10,y-7,p);p.setColor(0xff5b3024);c.drawArc(x-11,y-30,x+11,y-8,180,180,true,p);p.setColor(0xffa63f35);c.drawRoundRect(x-13,y-9,x+13,y+20,5,5,p);p.setColor(0xffd7c49a);c.drawLine(x-8,y+1,x-19,y+12,p);c.drawLine(x+8,y+1,x+19,y+12,p);p.setColor(0xff30251e);float leg=action==0?0:(f%12<6?4:-4);c.drawLine(x-6,y+18,x-8+leg,y+31,p);c.drawLine(x+6,y+18,x+8-leg,y+31,p);}
        int direction(float x,float y){if(Math.abs(x)>Math.abs(y))return x>0?2:6;return y>0?4:0;}
        @Override public boolean onTouchEvent(MotionEvent e){float cx=76,cy=getHeight()-78;int a=e.getActionMasked();if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_MOVE){float dx=e.getX()-cx,dy=e.getY()-cy;if(a==MotionEvent.ACTION_DOWN&&Math.hypot(dx,dy)>110)return true;dragging=true;float len=(float)Math.hypot(dx,dy);sx=len<7?0:dx/Math.max(55,len);sy=len<7?0:dy/Math.max(55,len);sx=Math.max(-1,Math.min(1,sx));sy=Math.max(-1,Math.min(1,sy));return true;}if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){dragging=false;sx=sy=0;nativeMoveWorld(worldX,worldY,currentDir,0);return true;}return true;}
    }
}