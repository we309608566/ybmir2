package com.dongyimanhuang.mir2;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.io.*;
import java.util.*;
import java.util.zip.InflaterInputStream;

/** Classic Mir2 WZL/WZX reader: 48-byte WZX header, 16-byte frame header, zlib-compressed 8-bit rows. */
public final class WzlArchive implements Closeable {
    public static final class Frame {
        public final int index,width,height,px,py; public final Bitmap bitmap;
        Frame(int i,int w,int h,int x,int y,Bitmap b){index=i;width=w;height=h;px=x;py=y;bitmap=b;}
    }
    private static final int[] PALETTE={0x000000,0x800000,0x008000,0x808000,0x000080,0x800080,0x008080,0xc0c0c0,0x558097,0x9db9c8,0x7b7373,0x2d2929,0x5a5252,0x635a5a,0x423939,0x1d1818,0x181010,0x291818,0x100808,0xf27971,0xe1675f,0xff5a5a,0xff3131,0xd65a52,0x941000,0x942918,0x390800,0x731000,0xb51800,0xbd6352,0x421810,0xffaa99,0x5a1000,0x733929,0xa54a31,0x947b73,0xbd5231,0x522110,0x7b3118,0x2d1810,0x8c4a31,0x942900,0xbd3100,0xc67352,0x6b3118,0xc66b42,0xce4a00,0xa56339,0x5a3118,0x2a1000,0x150800,0x3a1800,0x080000,0x290000,0x4a0000,0x9d0000,0xdc0000,0xde0000,0xfb0000,0x9c7352,0x946b4a,0x734a29,0x523118,0x8c4a18,0x884411,0x4a2100,0x211810,0xd6945a,0xc66b21,0xef6b00,0xff7700,0xa59484,0x423121,0x181008,0x291808,0x211000,0x392918,0x8c6339,0x422910,0x6b4218,0x7b4a18,0x944a00,0x8c847b,0x6b635a,0x4a4239,0x292118,0x463929,0xb5a594,0x7b6b5a,0xceb194,0xa58c73,0x8c735a,0xb59473,0xd6a573,0xefa54a,0xefc68c,0x7b6342,0x6b5639,0xbd945a,0x633900,0xd6c6ad,0x524229,0x946318,0xefd6ad,0xa58c63,0x635a4a,0xbda57b,0x5a4218,0xbd8c31,0x353129,0x948463,0x7b6b4a,0xa58c5a,0x5a4a29,0x9c7b39,0x423110,0xefad21,0x181000,0x292100,0x9c6b00,0x94845a,0x524218,0x6b5a29,0x7b6321,0x9c7b21,0xdea500,0x5a5239,0x312910,0xcebd7b,0x635a39,0x94844a,0xc6a529,0x109c18,0x428c4a,0x318c42,0x109429,0x081810,0x081818,0x082910,0x184229,0xa5b5ad,0x6b7373,0x182929,0x18424a,0x31424a,0x63c6de,0x44ddff,0x8cd6ef,0x736b39,0xf7de39,0xf7ef8c,0xf7e700,0x6b6b5a,0x5a8ca5,0x39b5ef,0x4a9cce,0x3184b5,0x31526b,0xdeded6,0xbdbdb5,0x8c8c84,0xf7f7de,0x000818,0x081839,0x081029,0x081800,0x082900,0x0052a5,0x007bde,0x10294a,0x10396b,0x10528c,0x215aa5,0x10315a,0x104284,0x315284,0x182131,0x4a5a7b,0x526ba5,0x293963,0x104ade,0x292921,0x4a4a39,0x292918,0x4a4a29,0x7b7b42,0x9c9c4a,0x5a5a29,0x424214,0x393900,0x595900,0xca352c,0x6b7321,0x293100,0x313910,0x313918,0x424a00,0x526318,0x5a7329,0x314a18,0x182100,0x183100,0x183910,0x63844a,0x6bbd4a,0x63b54a,0x63bd4a,0x5a9c4a,0x4a8c39,0x63c64a,0x63d64a,0x52844a,0x317329,0x63c65a,0x52bd4a,0x10ff00,0x182918,0x4a884a,0x4ae74a,0x005a00,0x008800,0x009400,0x00de00,0x00ee00,0x00fb00,0x4a5a94,0x6373b5,0x7b8cd6,0x6b7bd6,0x7788ff,0xc6c6ce,0x94949c,0x9c94c6,0x313139,0x291884,0x180084,0x4a4252,0x52427b,0x635a73,0xceb5f7,0x8c7b9c,0x7722cc,0xddaaff,0xf0b42a,0xdf009f,0xe317b3,0xfffbf0,0xa0a0a4,0x808080,0xff0000,0x00ff00,0xffff00,0x0000ff,0xff00ff,0x00ffff,0xffffff};
    private final RandomAccessFile data; private final int[] offsets; public final int frameCount; public final String path;
    private WzlArchive(File file,RandomAccessFile data,int[] offsets){this.path=file.getAbsolutePath();this.data=data;this.offsets=offsets;this.frameCount=offsets.length;}
    public static WzlArchive open(File file)throws IOException{
        if(file==null||!file.isFile())throw new FileNotFoundException(String.valueOf(file));
        File index=sibling(file,".wzx");if(index==null)throw new FileNotFoundException("Missing matching WZX for "+file.getName());
        try(RandomAccessFile ix=new RandomAccessFile(index,"r")){
            if(ix.length()<48)throw new IOException("WZX header shorter than 48 bytes");
            ix.seek(44);int count=readIntLE(ix);if(count<=0||count>1000000||48L+4L*count>ix.length())throw new IOException("WZX index count/length invalid");
            int[] offsets=new int[count];for(int i=0;i<count;i++){offsets[i]=readIntLE(ix);if(offsets[i]<0||offsets[i]>=file.length())throw new IOException("WZX offset out of bounds at "+i);}
            RandomAccessFile data=new RandomAccessFile(file,"r");
            return new WzlArchive(file,data,offsets);
        }
    }
    public synchronized Frame readFrame(int index)throws IOException{
        if(index<0||index>=frameCount)throw new IndexOutOfBoundsException("frame "+index);
        int off=offsets[index];if(off<=0)return null;
        if((long)off+16>data.length())throw new IOException("WZL frame header out of bounds");
        data.seek(off);data.readUnsignedShort();data.readUnsignedShort();
        int w=data.readUnsignedShort(),h=data.readUnsignedShort(),px=data.readShort(),py=data.readShort(),len=readIntLE(data);
        if(w<=0||h<=0||w>8192||h>8192||len<0||len>16*1024*1024||(long)off+16+len>data.length())throw new IOException("invalid WZL frame dimensions/length "+w+"x"+h+" len="+len);
        int stride=((w+3)/4)*4;byte[] compressed=new byte[len];data.readFully(compressed);byte[] raw=new byte[stride*h];
        if(len>0){try(InflaterInputStream zin=new InflaterInputStream(new ByteArrayInputStream(compressed))){int at=0,n;while((n=zin.read(raw,at,raw.length-at))>0){at+=n;if(at==raw.length){if(zin.read()!=-1)throw new IOException("WZL decompressed data exceeds frame size");break;}}if(at!=raw.length)throw new IOException("WZL decompressed size mismatch: "+at+"/"+raw.length);}catch(IOException e){throw new IOException("WZL zlib decode failed",e);}}
        int[] pixels=new int[w*h];for(int y=0;y<h;y++){int sy=h-1-y;for(int x=0;x<w;x++){int pi=raw[sy*stride+x]&255;pixels[y*w+x]=pi==0?Color.TRANSPARENT:(0xff000000|PALETTE[pi]);}}
        return new Frame(index,w,h,px,py,Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888));
    }
    private static int readIntLE(RandomAccessFile f)throws IOException{return Integer.reverseBytes(f.readInt());}
    private static File sibling(File f,String ext){String stem=f.getName().substring(0,f.getName().lastIndexOf('.'));File[] a=f.getParentFile().listFiles();if(a!=null)for(File q:a)if(q.isFile()&&q.getName().equalsIgnoreCase(stem+ext))return q;return null;}
    @Override public synchronized void close()throws IOException{data.close();}
}
