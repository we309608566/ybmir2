package com.dongyimanhuang.mir2;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.io.*;
import java.util.*;

/** Read-only classic Mir2 WIL/WIX archive reader.
 * Supports the legacy (56/48 byte) and versioned (60/52 byte) headers.
 * Pixel payloads are 8-bit palette indices with DWORD-aligned rows.
 */
public final class WilArchive implements Closeable {
    public static final class Frame {
        public final int index, width, height, px, py;
        public final Bitmap bitmap;
        Frame(int i,int w,int h,int x,int y,Bitmap b){index=i;width=w;height=h;px=x;py=y;bitmap=b;}
    }
    private final RandomAccessFile wil;
    private final int[] offsets;
    private final int recordHeader, bitCount;
    private final int[] palette = new int[256];
    public final String path;
    public final int frameCount;
    public final boolean legacy;

    private WilArchive(String path,RandomAccessFile f,int[] offsets,int header,boolean old,int bits,int[] colors){
        this.path=path;wil=f;this.offsets=offsets;frameCount=offsets.length;recordHeader=header;legacy=old;bitCount=bits;
        System.arraycopy(colors,0,palette,0,256);
    }
    public static WilArchive open(File wilFile) throws IOException {
        if(wilFile==null||!wilFile.isFile())throw new FileNotFoundException(String.valueOf(wilFile));
        File wixFile=sibling(wilFile,".wix");
        if(wixFile==null)throw new FileNotFoundException("Missing matching WIX for "+wilFile.getName());
        RandomAccessFile f=new RandomAccessFile(wilFile,"r");
        try {
            byte[] wix=readAll(wixFile);
            Candidate old=candidate(f,wix,true), modern=candidate(f,wix,false);
            if(old!=null&&modern!=null)throw new IOException("ambiguous legacy/versioned WIL header");
            Candidate c=modern!=null?modern:old;
            if(c==null)throw new IOException("WIL/WIX header or offsets invalid");
            f.seek(c.paletteOffset);byte[] pal=new byte[1024];f.readFully(pal);
            int[] colors=new int[256];
            for(int i=0;i<256;i++){int b=pal[i*4]&255,g=pal[i*4+1]&255,r=pal[i*4+2]&255;colors[i]=Color.argb(255,r,g,b);}
            return new WilArchive(wilFile.getAbsolutePath(),f,c.offsets,c.recordHeader,c.legacy,c.bitCount,colors);
        }catch(Throwable e){try{f.close();}catch(Exception ignored){}if(e instanceof IOException)throw(IOException)e;throw new IOException(e);}
    }
    public synchronized Frame readFrame(int index) throws IOException {
        if(index<0||index>=frameCount)throw new IndexOutOfBoundsException("frame "+index);
        int off=offsets[index];if(off<=0)return null;
        if((long)off+recordHeader>wil.length())throw new IOException("frame header out of bounds");
        wil.seek(off);int w=wil.readUnsignedShort(),h=wil.readUnsignedShort(),px=wil.readShort(),py=wil.readShort();
        if(w<=0||h<=0||w>8192||h>8192)throw new IOException("invalid dimensions "+w+"x"+h);
        if(recordHeader==12)wil.readInt();
        int bpp=bitCount/8,stride=((w*bpp+3)/4)*4;long bytes=(long)stride*h;
        if(bytes<=0||bytes>64L*1024*1024||bytes>wil.length()-wil.getFilePointer())throw new IOException("truncated/oversized pixel payload");
        byte[] src=new byte[(int)bytes];wil.readFully(src);int[] pixels=new int[w*h];
        for(int y=0;y<h;y++){int sy=h-1-y;for(int x=0;x<w;x++){int color;
            if(bitCount==8){int pi=src[sy*stride+x]&255;color=pi==0?Color.TRANSPARENT:(palette[pi]|0xff000000);}
            else{int at=sy*stride+x*2,rgb=(src[at]&255)|((src[at+1]&255)<<8);if(rgb==0)color=Color.TRANSPARENT;else{int r=(rgb>>>11)&31,g=(rgb>>>5)&63,b=rgb&31;color=Color.rgb((r<<3)|(r>>>2),(g<<2)|(g>>>4),(b<<3)|(b>>>2));}}
            pixels[y*w+x]=color;
        }}
        Bitmap bmp=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        return new Frame(index,w,h,px,py,bmp);
    }
    private static final class Candidate {int[] offsets;int paletteOffset,recordHeader,bitCount;boolean legacy;Candidate(int[] a,int p,int r,boolean l,int bits){offsets=a;paletteOffset=p;recordHeader=r;legacy=l;bitCount=bits;}}
    private static Candidate candidate(RandomAccessFile wil,byte[] wix,boolean legacy)throws IOException{
        int wh=legacy?56:60,xh=legacy?48:52,rec=legacy?8:12;
        if(wil.length()<wh+1024||wix.length<xh)return null;
        byte[] h=new byte[60];wil.seek(0);wil.readFully(h,0,wh);
        int count=i32(h,44), colors=i32(h,48), palSize=i32(h,52), flag=legacy?0:i32(h,56);
        if(legacy){if(wil.length()>=60&&i32At(wil,56)!=0)return null;}else if(flag==0)return null;
        int bits=colors==256?8:(colors==65536?16:0);
        if(count<=0||count>1000000||bits==0||palSize<0||palSize>4096)return null;
        int wixCount=i32(wix,44);if(wixCount<count||wixCount>1000000||(long)xh+(long)wixCount*4>wix.length)return null;
        int[] offsets=new int[count];
        for(int i=0;i<count;i++){int off=i32(wix,xh+i*4);if(off<0||off>=wil.length())return null;offsets[i]=off;}
        for(int off:offsets){if(off==0)continue;if((long)off+rec>wil.length())return null;wil.seek(off);int w=wil.readUnsignedShort(),hh=wil.readUnsignedShort();if(w==0&&hh==0)continue;if(w<=0||hh<=0||w>8192||hh>8192)return null;long stride=((long)w*(bits/8)+3)/4*4,payload=stride*hh;if(payload>64L*1024*1024||(long)off+rec+payload>wil.length())return null;}
        return new Candidate(offsets,wh,rec,legacy,bits);
    }
    private static int i32At(RandomAccessFile f,long p)throws IOException{long old=f.getFilePointer();f.seek(p);int v=Integer.reverseBytes(f.readInt());f.seek(old);return v;}
    private static int i32(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8)|((b[p+2]&255)<<16)|(b[p+3]<<24);}
    private static byte[] readAll(File f)throws IOException{if(f.length()>64L*1024*1024)throw new IOException("WIX too large");byte[] b=new byte[(int)f.length()];try(FileInputStream in=new FileInputStream(f)){int n=0,r;while(n<b.length&&(r=in.read(b,n,b.length-n))>0)n+=r;if(n!=b.length)throw new EOFException();}return b;}
    private static File sibling(File f,String ext){File p=new File(f.getParentFile(),f.getName().substring(0,f.getName().lastIndexOf('.'))+ext);if(p.isFile())return p;File[] a=f.getParentFile().listFiles();if(a!=null)for(File q:a)if(q.isFile()&&q.getName().equalsIgnoreCase(f.getName().substring(0,f.getName().lastIndexOf('.'))+ext))return q;return null;}
    @Override public synchronized void close()throws IOException{wil.close();}
}