package com.dongyimanhuang.mir2;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;

final class LocalGameStore extends SQLiteOpenHelper {
    private static final String DB_NAME = "dongyi_mir2_save.db";
    private static final int DB_VERSION = 1;

    static final class Player {
        String name, mapName;
        int level, exp, hp, mp, maxHp, maxMp;
        float x, y;
        Player() {
            name = "勇士"; mapName = "0";
            level = 1; exp = 0; hp = 100; mp = 50; maxHp = 100; maxMp = 50;
            x = 20; y = 20;
        }
    }

    LocalGameStore(Context context) { super(context, DB_NAME, null, DB_VERSION); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE player (id INTEGER PRIMARY KEY CHECK(id=1), name TEXT NOT NULL, level INTEGER NOT NULL, exp INTEGER NOT NULL, hp INTEGER NOT NULL, mp INTEGER NOT NULL, max_hp INTEGER NOT NULL, max_mp INTEGER NOT NULL, map_name TEXT NOT NULL, x REAL NOT NULL, y REAL NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE inventory (slot INTEGER PRIMARY KEY, item_id INTEGER NOT NULL, item_name TEXT NOT NULL, count INTEGER NOT NULL CHECK(count>=0))");
        db.execSQL("CREATE TABLE world_state (key TEXT PRIMARY KEY, value TEXT NOT NULL)");
        db.execSQL("CREATE TABLE event_log (id INTEGER PRIMARY KEY AUTOINCREMENT, event TEXT NOT NULL, created_at INTEGER NOT NULL)");
        Player p = new Player();
        savePlayer(db, p);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Forward-only migrations are added here; never discard a player's save.
    }

    synchronized void savePlayer(Player p) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try { savePlayer(db, p); db.setTransactionSuccessful(); }
        finally { db.endTransaction(); }
    }

    private static void savePlayer(SQLiteDatabase db, Player p) {
        ContentValues v = new ContentValues();
        v.put("id", 1); v.put("name", p.name); v.put("level", Math.max(1,p.level));
        v.put("exp", Math.max(0,p.exp)); v.put("hp", Math.max(0,Math.min(p.maxHp,p.hp)));
        v.put("mp", Math.max(0,Math.min(p.maxMp,p.mp))); v.put("max_hp", Math.max(1,p.maxHp));
        v.put("max_mp", Math.max(0,p.maxMp)); v.put("map_name", p.mapName);
        v.put("x", p.x); v.put("y", p.y); v.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict("player", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    synchronized Player loadPlayer() {
        Player p = new Player();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT name,level,exp,hp,mp,max_hp,max_mp,map_name,x,y FROM player WHERE id=1", null)) {
            if (c.moveToFirst()) {
                p.name=c.getString(0); p.level=c.getInt(1); p.exp=c.getInt(2);
                p.hp=c.getInt(3); p.mp=c.getInt(4); p.maxHp=c.getInt(5); p.maxMp=c.getInt(6);
                p.mapName=c.getString(7); p.x=c.getFloat(8); p.y=c.getFloat(9);
            }
        } catch (RuntimeException ignored) { /* corrupt save: use safe defaults */ }
        p.level=Math.max(1,p.level); p.maxHp=Math.max(1,p.maxHp); p.hp=Math.max(0,Math.min(p.maxHp,p.hp));
        p.maxMp=Math.max(0,p.maxMp); p.mp=Math.max(0,Math.min(p.maxMp,p.mp));
        return p;
    }

    synchronized void addItem(int itemId, String name, int amount) {
        SQLiteDatabase db=getWritableDatabase(); db.beginTransaction();
        try {
            int slot=-1,count=0;
            try(Cursor c=db.rawQuery("SELECT slot,count FROM inventory WHERE item_id=? LIMIT 1",new String[]{String.valueOf(itemId)})) {
                if(c.moveToFirst()){slot=c.getInt(0);count=c.getInt(1);}
            }
            if(slot>=0) {
                ContentValues v=new ContentValues();v.put("count",count+Math.max(1,amount));
                db.update("inventory",v,"slot=?",new String[]{String.valueOf(slot)});
            } else {
                try(Cursor c=db.rawQuery("SELECT COALESCE(MAX(slot),-1)+1 FROM inventory",null)){if(c.moveToFirst())slot=c.getInt(0);}
                ContentValues v=new ContentValues();v.put("slot",slot);v.put("item_id",itemId);v.put("item_name",name);v.put("count",Math.max(1,amount));
                db.insert("inventory",null,v);
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    synchronized int getInventoryCount() {
        try(Cursor c=getReadableDatabase().rawQuery("SELECT COALESCE(SUM(count),0) FROM inventory",null)) {
            return c.moveToFirst()?c.getInt(0):0;
        } catch(RuntimeException ignored) { return 0; }
    }

    synchronized void putInventory(int slot, int itemId, String name, int count) {
        ContentValues v=new ContentValues(); v.put("slot",slot); v.put("item_id",itemId);
        v.put("item_name",name); v.put("count",Math.max(0,count));
        getWritableDatabase().insertWithOnConflict("inventory",null,v,SQLiteDatabase.CONFLICT_REPLACE);
    }

    synchronized ArrayList<String> getRecentEvents(int limit) {
        ArrayList<String> out=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT event,created_at FROM event_log ORDER BY id DESC LIMIT ?",new String[]{String.valueOf(Math.max(1,limit))})) {
            while(c.moveToNext())out.add(c.getLong(1)+"  "+c.getString(0));
        } catch(RuntimeException ignored) {}
        java.util.Collections.reverse(out);
        return out;
    }

    synchronized void logEvent(String event) {
        ContentValues v=new ContentValues(); v.put("event",event); v.put("created_at",System.currentTimeMillis());
        getWritableDatabase().insert("event_log",null,v);
    }
}
