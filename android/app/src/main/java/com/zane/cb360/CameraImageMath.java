package com.zane.cb360;

import java.nio.ByteBuffer;

/** Pure bounded YUV preview conversion; no thermal or camera lifecycle dependencies. */
public final class CameraImageMath {
    private CameraImageMath() {}
    public static final class Plane {
        final ByteBuffer buffer; final int rowStride,pixelStride,offset;
        public Plane(ByteBuffer buffer,int rowStride,int pixelStride) {
            if(buffer==null || rowStride<=0 || pixelStride<=0) throw new IllegalArgumentException("Invalid YUV plane");
            this.buffer=buffer.duplicate(); this.offset=buffer.position(); this.rowStride=rowStride; this.pixelStride=pixelStride;
        }
        int sample(int x,int y) {
            long index=offset+(long)y*rowStride+(long)x*pixelStride;
            if(index<offset || index>=buffer.limit()) throw new IllegalArgumentException("YUV plane is shorter than its mapped pixels");
            return buffer.get((int)index)&255;
        }
    }
    public static final class Pixels {
        public final int width,height; public final int[] argb;
        Pixels(int width,int height,int[] argb) { this.width=width; this.height=height; this.argb=argb; }
    }
    /** Crop bounds are exclusive on right/bottom, like android.graphics.Rect. Plane order is Y,U,V. */
    public static Pixels yuv420(Plane y,Plane u,Plane v,int width,int height,int left,int top,int right,int bottom,int maxLong,int maxShort) {
        if(y==null || u==null || v==null || width<=0 || height<=0 || left<0 || top<0 || right>width || bottom>height || right<=left || bottom<=top)
            throw new IllegalArgumentException("Invalid YUV crop");
        int cropWidth=right-left,cropHeight=bottom-top; int[] size=boundedSize(cropWidth,cropHeight,maxLong,maxShort);
        if((long)size[0]*size[1]>Integer.MAX_VALUE) throw new IllegalArgumentException("RGB output is too large");
        int[] pixels=new int[size[0]*size[1]];
        for(int row=0;row<size[1];row++) {
            int sy=top+(int)((long)row*cropHeight/size[1]);
            for(int column=0;column<size[0];column++) {
                int sx=left+(int)((long)column*cropWidth/size[0]);
                int luminance=y.sample(sx,sy),cb=u.sample(sx/2,sy/2)-128,cr=v.sample(sx/2,sy/2)-128;
                // Camera2's default JFIF/Rec.601 full-range preview; never used for thermal measurements.
                int red=clamp(luminance+((1436*cr+512)>>10)),green=clamp(luminance-((352*cb+731*cr+512)>>10)),blue=clamp(luminance+((1815*cb+512)>>10));
                pixels[row*size[0]+column]=0xff000000|(red<<16)|(green<<8)|blue;
            }
        }
        return new Pixels(size[0],size[1],pixels);
    }
    public static int[] boundedSize(int width,int height,int maxLong,int maxShort) {
        if(width<=0 || height<=0 || maxLong<=0 || maxShort<=0 || maxShort>maxLong) throw new IllegalArgumentException("Invalid image bounds");
        double scale=Math.min(1d,Math.min((double)maxLong/Math.max(width,height),(double)maxShort/Math.min(width,height)));
        return new int[]{Math.max(1,(int)Math.floor(width*scale)),Math.max(1,(int)Math.floor(height*scale))};
    }
    /** Prefer the largest bounded stream; if none exists, sample the smallest supported stream. */
    public static int[] selectStreamSize(int[][] sizes,int maxLong,int maxShort) {
        if(sizes==null || maxLong<=0 || maxShort<=0 || maxShort>maxLong) throw new IllegalArgumentException("Invalid stream bounds");
        int[] bounded=null,smallest=null; long boundedArea=0,smallestArea=Long.MAX_VALUE;
        for(int[] size:sizes) {
            if(size==null || size.length!=2 || size[0]<=0 || size[1]<=0) continue;
            long area=(long)size[0]*size[1];
            if(area<smallestArea) { smallestArea=area; smallest=size; }
            if(Math.max(size[0],size[1])<=maxLong && Math.min(size[0],size[1])<=maxShort && area>boundedArea) { boundedArea=area; bounded=size; }
        }
        int[] selected=bounded==null?smallest:bounded;
        if(selected==null) throw new IllegalArgumentException("No supported YUV stream");
        return selected.clone();
    }
    private static int clamp(int value) { return Math.max(0,Math.min(255,value)); }
    /** Return only an advertised range wholly inside 15–30 fps; null preserves the camera template. */
    public static int[] selectPreviewFps(int[][] ranges) {
        int[] best=null; int score=Integer.MAX_VALUE;
        if(ranges!=null) for(int[] range:ranges) {
            if(range==null || range.length!=2 || range[0]<15 || range[1]>30 || range[1]<range[0]) continue;
            int candidate=2*Math.abs(30-range[1])+Math.abs(15-range[0]);
            if(candidate<score) { score=candidate; best=range; }
        }
        return best==null?null:best.clone();
    }
}
