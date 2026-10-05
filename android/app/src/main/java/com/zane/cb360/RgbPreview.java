package com.zane.cb360;

/** Fresh RGB source pixels for alignment preview; never a thermal pair or measurement. */
final class RgbPreview {
    static final int EMPTY_COLOR=0xff101923;
    static final class Result {
        final int width,height; final int[] pixels;
        Result(int width,int height,int[] pixels) { this.width=width;this.height=height;this.pixels=pixels; }
    }
    private RgbPreview() {}
    static Result render(FusionMath.Rgb rgb,int thermalRotation,int displayDegrees,FusionSettings settings,long now) {
        if(rgb==null || now<rgb.time || now-rgb.time>FusionMath.MAX_RGB_AGE_MS) return null;
        DisplayOrientation orientation=new DisplayOrientation(thermalRotation);
        int width=orientation.width()*4,height=orientation.height()*4;
        int[] pixels=new int[width*height];
        double[] p=FusionMath.displayToRgb(0,0,thermalRotation,displayDegrees,rgb,settings);
        double[] q=FusionMath.displayToRgb(1,0,thermalRotation,displayDegrees,rgb,settings);
        double[] r=FusionMath.displayToRgb(0,1,thermalRotation,displayDegrees,rgb,settings);
        double ax=q[0]-p[0],bx=r[0]-p[0],ay=q[1]-p[1],by=r[1]-p[1];
        for(int y=0;y<height;y++) for(int x=0;x<width;x++) {
            double u=(x+.5)/width,v=(y+.5)/height;
            pixels[y*width+x]=sample(rgb,(p[0]+ax*u+bx*v)*rgb.width-.5,(p[1]+ay*u+by*v)*rgb.height-.5);
        }
        return new Result(width,height,pixels);
    }
    private static int sample(FusionMath.Rgb rgb,double x,double y) {
        if(x<-.5 || y<-.5 || x>rgb.width-.5 || y>rgb.height-.5) return EMPTY_COLOR;
        x=Math.max(0,Math.min(rgb.width-1,x));y=Math.max(0,Math.min(rgb.height-1,y));
        int x0=(int)x,y0=(int)y,x1=Math.min(rgb.width-1,x0+1),y1=Math.min(rgb.height-1,y0+1);
        double dx=x-x0,dy=y-y0;int color=0xff000000;
        int a=rgb.pixels[y0*rgb.width+x0],b=rgb.pixels[y0*rgb.width+x1],c=rgb.pixels[y1*rgb.width+x0],d=rgb.pixels[y1*rgb.width+x1];
        for(int shift=0;shift<=16;shift+=8) {
            double top=((a>>>shift)&255)*(1-dx)+((b>>>shift)&255)*dx;
            double bottom=((c>>>shift)&255)*(1-dx)+((d>>>shift)&255)*dx;
            color|=(int)Math.round(top*(1-dy)+bottom*dy)<<shift;
        }
        return color;
    }
}
