package com.zane.cb360;

/** Profile-specific fixed display colours; estimates and point measurements remain unchanged. */
public final class TemperatureColourMap {
    public static final float LOWER=10f,EMPHASIS_LOWER=28f,UPPER=45f;
    public static final int LOW_COLOR=0xff082b60,OVER_COLOR=0xffd12aa7,UNKNOWN_COLOR=0xff707070;
    private static final int PIXELS=120*90;
    private static final float[] COLD_T={10,16,22,28};
    private static final int[] COLD_COLORS={LOW_COLOR,0xff135cc0,0xff18b5c4,0xff14b866};
    private static final float[] OBJECT_T={28,30,34,36,38,40};
    private static final int[] OBJECT_COLORS={0xff14b866,0xffffe45c,0xffffb13b,0xffff872b,0xfff55429,0xfff52a35};
    private static final float[] HUMAN_T={28,30,34,35,35.6f,36,37,38,39,40};
    private static final int[] HUMAN_COLORS={0xff14b866,0xffffe45c,0xffffbd47,0xffffa33d,0xffff8b2e,
            0xfff97828,0xfff35f28,0xffd84927,0xffae2e34,0xfff52a35};

    private TemperatureColourMap() { }

    public static int color(float c,ThermalPalette palette) {
        if(palette==null) throw new IllegalArgumentException("显示色板缺失");
        return color(c,TemperatureProfile.OBJECT);
    }

    public static int color(float c,TemperatureProfile profile) {
        if(profile==null) throw new IllegalArgumentException("温度配色场景缺失");
        if(Float.isNaN(c) || Float.isInfinite(c)) return UNKNOWN_COLOR;
        if(c<LOWER) return LOW_COLOR;
        if(c>UPPER) return OVER_COLOR;
        if(c<EMPHASIS_LOWER) {
            for(int i=1;i<COLD_T.length;i++)
                if(c<=COLD_T[i]) return interpolate(COLD_COLORS[i-1],COLD_COLORS[i],(c-COLD_T[i-1])/(COLD_T[i]-COLD_T[i-1]));
        }
        float[] temperatures=profile==TemperatureProfile.HUMAN_SURFACE?HUMAN_T:OBJECT_T;
        int[] colors=profile==TemperatureProfile.HUMAN_SURFACE?HUMAN_COLORS:OBJECT_COLORS;
        for(int i=1;i<temperatures.length;i++)
            if(c<=temperatures[i]) return interpolate(colors[i-1],colors[i],(c-temperatures[i-1])/(temperatures[i]-temperatures[i-1]));
        return colors[colors.length-1]; // 40–45℃ is one red observation band.
    }

    private static int interpolate(int a,int b,float fraction) {
        int color=0xff000000;
        for(int shift=0;shift<=16;shift+=8) {
            int from=(a>>>shift)&255,to=(b>>>shift)&255;
            color|=Math.round(from+(to-from)*fraction)<<shift;
        }
        return color;
    }

    public static Result render(float[] estimatedC,ThermalPalette palette) {
        if(palette==null) throw new IllegalArgumentException("显示色板缺失");
        return render(estimatedC,TemperatureProfile.OBJECT);
    }

    public static Result render(float[] estimatedC,TemperatureProfile profile) {
        if(estimatedC==null || estimatedC.length!=PIXELS)
            throw new IllegalArgumentException("温度估算显示帧必须为 120×90");
        if(profile==null) throw new IllegalArgumentException("温度配色场景缺失");
        int[] pixels=new int[PIXELS];
        int valid=0,low=0,over=0,unknown=0;
        for(int i=0;i<PIXELS;i++) {
            float c=estimatedC[i];
            pixels[i]=color(c,profile);
            if(Float.isNaN(c) || Float.isInfinite(c)) unknown++;
            else {
                valid++;
                if(c<LOWER) low++;
                else if(c>UPPER) over++;
            }
        }
        return new Result(pixels,valid,low,over,unknown,profile);
    }

    public static final class Result {
        public final int[] pixels;
        public final int validPixels,lowPixels,overPixels,unknownPixels;
        public final boolean mapped;
        public final TemperatureProfile profile;
        public final String status;

        private Result(int[] pixels,int valid,int low,int over,int unknown,TemperatureProfile profile) {
            // This array is newly allocated for this result and never retained by the mapper.
            this.pixels=pixels;
            validPixels=valid; lowPixels=low; overPixels=over; unknownPixels=unknown;
            mapped=valid>0;
            this.profile=profile;
            status=profile.label+" · "+(mapped?"固定估算温标":"无有效温标")+" · 观察 10–45℃ · 重点 28–45℃ · 精度未核验";
        }
    }
}
