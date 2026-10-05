package com.zane.cb360;

/** Bounded display-only registration/composition. No temperature is inferred from RGB. */
public final class FusionMath {
    public static final long MAX_PAIR_DIFFERENCE_MS=200,MAX_RGB_AGE_MS=500;
    private FusionMath() {}
    public static final class Rgb {
        public final int width,height,sensorOrientation;
        public final int[] pixels;
        public final long time;
        public final boolean frontFacing,timestampReliable;
        public Rgb(int width,int height,int[] pixels,long time,int sensorOrientation,boolean frontFacing,boolean timestampReliable) {
            if(width<1 || height<1 || (long)width*height>1024*1024 || pixels==null || pixels.length!=(long)width*height || time<0)
                throw new IllegalArgumentException("RGB 帧尺寸或时间无效");
            new DisplayOrientation(sensorOrientation);
            this.width=width; this.height=height; this.pixels=pixels.clone(); this.time=time;
            this.sensorOrientation=sensorOrientation; this.frontFacing=frontFacing; this.timestampReliable=timestampReliable;
        }
    }
    public static FusionImage compose(int[] thermal,int thermalRotation,int displayDegrees,long thermalTime,Rgb rgb,FusionSettings settings,long now) {
        if(settings==null || thermalTime<0 || now<0) throw new IllegalArgumentException("融合输入无效");
        new DisplayOrientation(displayDegrees);
        DisplayOrientation orientation=new DisplayOrientation(thermalRotation);
        int[] rotated=orientation.rotatePixels(thermal);
        if(settings.mode==FusionSettings.Mode.THERMAL) return fallback(rotated,orientation,thermalRotation,thermalTime,settings,null);
        if(rgb==null) return fallback(rotated,orientation,thermalRotation,thermalTime,settings,"等待手机摄像头，当前显示纯热像");
        if(now<rgb.time || now<thermalTime || now-rgb.time>MAX_RGB_AGE_MS || now-thermalTime>1500
                || Math.abs(thermalTime-rgb.time)>MAX_PAIR_DIFFERENCE_MS)
            return fallback(rotated,orientation,thermalRotation,thermalTime,settings,"RGB 与热像未及时配对，当前显示纯热像");
        int width=orientation.width()==120?480:360,height=orientation.height()==120?480:360;
        int[] base=new int[width*height],camera=new int[base.length];
        // Three basis points give a single affine sampler, without per-pixel coordinate allocations.
        double[] p=map(0,0,thermalRotation,displayDegrees,rgb,settings);
        double[] q=map(1,0,thermalRotation,displayDegrees,rgb,settings);
        double[] r=map(0,1,thermalRotation,displayDegrees,rgb,settings);
        double ax=q[0]-p[0],bx=r[0]-p[0],ay=q[1]-p[1],by=r[1]-p[1];
        for(int y=0;y<height;y++) for(int x=0;x<width;x++) {
            double u=(x+.5)/width,v=(y+.5)/height;
            int i=y*width+x;
            base[i]=sample(rotated,orientation.width(),orientation.height(),u*orientation.width()-.5,v*orientation.height()-.5,false);
            camera[i]=sample(rgb.pixels,rgb.width,rgb.height,p[0]+ax*u+bx*v,p[1]+ay*u+by*v,true);
        }
        int[] output=base.clone();
        if(settings.mode==FusionSettings.Mode.BLEND) {
            for(int i=0;i<output.length;i++) if((camera[i]>>>24)!=0) output[i]=mix(base[i],camera[i],settings.mix/100f);
        } else {
            int[] luma=new int[output.length];
            for(int i=0;i<luma.length;i++) luma[i]=luma(camera[i]);
            for(int y=1;y<height-1;y++) for(int x=1;x<width-1;x++) {
                int i=y*width+x;
                if((camera[i]>>>24)==0 || (camera[i-1]>>>24)==0 || (camera[i+1]>>>24)==0
                        || (camera[i-width]>>>24)==0 || (camera[i+width]>>>24)==0) continue;
                int gradient=Math.abs(luma[i+1]-luma[i-1])+Math.abs(luma[i+width]-luma[i-width]);
                if(gradient>28) output[i]=mix(base[i],0xffffffff,Math.min(1,(gradient-28)/100f)*settings.mix/100f);
            }
        }
        String status="手动对齐参数，换距离需重调 · 温度来自热像";
        if(!rgb.timestampReliable) status+=" · RGB 使用接收时间";
        return new FusionImage(width,height,output,thermalRotation,thermalTime,rgb.time,true,rgb.timestampReliable,settings,status);
    }
    private static FusionImage fallback(int[] pixels,DisplayOrientation o,int rotation,long time,FusionSettings settings,String status) {
        return new FusionImage(o.width(),o.height(),pixels,rotation,time,-1,false,false,settings,status);
    }
    static int naturalDisplayTurn(int displayDegrees,ThermalFacing facing) {
        new DisplayOrientation(displayDegrees);
        if(facing==null)throw new IllegalArgumentException("热像朝向缺失");
        return facing==ThermalFacing.SELFIE?(360-displayDegrees)%360:displayDegrees;
    }
    private static int cameraRotation(Rgb rgb,FusionSettings settings) {
        // SENSOR_ORIENTATION is counterclockwise for front cameras, clockwise for back cameras.
        int natural=rgb.frontFacing?(360-rgb.sensorOrientation)%360:rgb.sensorOrientation;
        return (natural+settings.extraRotation)%360;
    }
    private static double[] map(double u,double v,int thermalRotation,int displayDegrees,Rgb rgb,FusionSettings s) {
        // Undo the phone display turn first; registration persists in its natural orientation.
        int undoDisplay=naturalDisplayTurn(displayDegrees,s.facing);
        double[] natural=turn(u,v,undoDisplay);
        u=(natural[0]-.5-s.offsetX)/s.scale+.5; v=(natural[1]-.5-s.offsetY)/s.scale+.5;
        int rgbRotation=cameraRotation(rgb,s);
        int cameraWidth=rgbRotation%180==0?rgb.width:rgb.height,cameraHeight=rgbRotation%180==0?rgb.height:rgb.width;
        DisplayOrientation mounted=new DisplayOrientation((thermalRotation+naturalDisplayTurn(displayDegrees,s.facing))%360);
        double desired=mounted.width()/(double)mounted.height(),cameraAspect=cameraWidth/(double)cameraHeight;
        // Center-cover crop accounts for image aspect ratio, not optical FOV or scene depth.
        if(cameraAspect>desired) u=.5+(u-.5)*desired/cameraAspect;
        else v=.5+(v-.5)*cameraAspect/desired;
        if(s.mirror) u=1-u;
        double[] raw=turn(u,v,(360-rgbRotation)%360);
        return new double[]{raw[0]*rgb.width-.5,raw[1]*rgb.height-.5};
    }
    /** Coordinates are normalized to the fitted image, excluding letterboxing. */
    public static double[] displayToRgb(double u,double v,int thermalRotation,int displayDegrees,Rgb rgb,FusionSettings settings) {
        validateCoordinates(u,v,thermalRotation,displayDegrees,rgb,settings);
        double[] pixels=map(u,v,thermalRotation,displayDegrees,rgb,settings);
        return new double[]{(pixels[0]+.5)/rgb.width,(pixels[1]+.5)/rgb.height};
    }
    /** Forward inverse of the exact RGB sampler, including crop, scale, offset and display orientation. */
    public static double[] rgbToDisplay(double u,double v,int thermalRotation,int displayDegrees,Rgb rgb,FusionSettings settings) {
        validateCoordinates(u,v,thermalRotation,displayDegrees,rgb,settings);
        int rgbRotation=cameraRotation(rgb,settings);
        double[] upright=turn(u,v,rgbRotation); u=upright[0]; v=upright[1];
        if(settings.mirror) u=1-u;
        int cameraWidth=rgbRotation%180==0?rgb.width:rgb.height,cameraHeight=rgbRotation%180==0?rgb.height:rgb.width;
        DisplayOrientation mounted=new DisplayOrientation((thermalRotation+naturalDisplayTurn(displayDegrees,settings.facing))%360);
        double desired=mounted.width()/(double)mounted.height(),cameraAspect=cameraWidth/(double)cameraHeight;
        if(cameraAspect>desired) u=.5+(u-.5)*cameraAspect/desired; else v=.5+(v-.5)*desired/cameraAspect;
        u=(u-.5)*settings.scale+.5+settings.offsetX; v=(v-.5)*settings.scale+.5+settings.offsetY;
        return turn(u,v,(360-naturalDisplayTurn(displayDegrees,settings.facing))%360);
    }
    /** RGB reference uses the same registration as composition, with neutral pixels outside the camera crop. */
    public static FusionImage rgbReference(int thermalRotation,int displayDegrees,long thermalTime,Rgb rgb,FusionSettings settings,long now) {
        int[] neutral=new int[10800]; java.util.Arrays.fill(neutral,0xff101923);
        return compose(neutral,thermalRotation,displayDegrees,thermalTime,rgb,settings.withMode(FusionSettings.Mode.BLEND).withMix(100),now);
    }
    private static void validateCoordinates(double u,double v,int thermalRotation,int displayDegrees,Rgb rgb,FusionSettings settings) {
        if(Double.isNaN(u) || Double.isInfinite(u) || Double.isNaN(v) || Double.isInfinite(v) || rgb==null || settings==null) throw new IllegalArgumentException("对齐参考坐标无效");
        new DisplayOrientation(thermalRotation); new DisplayOrientation(displayDegrees);
    }
    private static double[] turn(double u,double v,int degrees) {
        switch(degrees) {
            case 90:return new double[]{1-v,u};
            case 180:return new double[]{1-u,1-v};
            case 270:return new double[]{v,1-u};
            default:return new double[]{u,v};
        }
    }
    private static int sample(int[] source,int w,int h,double x,double y,boolean transparentOutside) {
        if(transparentOutside && (x<-.5 || y<-.5 || x>w-.5 || y>h-.5)) return 0;
        x=Math.max(0,Math.min(w-1,x)); y=Math.max(0,Math.min(h-1,y));
        int x0=(int)x,y0=(int)y,x1=Math.min(w-1,x0+1),y1=Math.min(h-1,y0+1);
        double dx=x-x0,dy=y-y0;
        int a=source[y0*w+x0],b=source[y0*w+x1],c=source[y1*w+x0],d=source[y1*w+x1];
        int colour=0xff000000;
        for(int shift=0;shift<=16;shift+=8) {
            double top=((a>>>shift)&255)*(1-dx)+((b>>>shift)&255)*dx;
            double bottom=((c>>>shift)&255)*(1-dx)+((d>>>shift)&255)*dx;
            colour|=(int)Math.round(top*(1-dy)+bottom*dy)<<shift;
        }
        return colour;
    }
    private static int luma(int c) { return (((c>>>16)&255)*77+((c>>>8)&255)*150+(c&255)*29)>>8; }
    private static int mix(int base,int rgb,float amount) {
        int result=0xff000000;
        for(int shift=0;shift<=16;shift+=8) result|=Math.round(((base>>>shift)&255)*(1-amount)+((rgb>>>shift)&255)*amount)<<shift;
        return result;
    }
}
