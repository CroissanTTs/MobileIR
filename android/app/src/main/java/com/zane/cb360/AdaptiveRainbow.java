package com.zane.cb360;

/** Current-frame relative detail with optional, forward-checked temperature guidance.
 * Its colours and legend are adaptive signal observations, never a fixed Celsius scale.
 */
public final class AdaptiveRainbow {
    public enum Mode { GUIDED_RELATIVE,RELATIVE_ONLY }
    private static final int PIXELS=120*90,UNKNOWN_CEILING=192;
    private static final int BRIGHT_RED=0xffff493c,BRIGHT_END=0xffff8470;
    private AdaptiveRainbow() { }

    public static final class Result {
        public final int[] pixels,legendColors;
        public final Mode mode;
        public final int guidedPixels,unknownPixels;
        public final String status;
        private Result(int[] pixels,int[] legend,int guided,int unknown) {
            this.pixels=pixels; legendColors=legend; guidedPixels=guided; unknownPixels=unknown;
            mode=guided>0?Mode.GUIDED_RELATIVE:Mode.RELATIVE_ONLY;
            status="热力彩虹 自动 · 相对冷暖"+(guided>0?" · 暖色按同帧估算温区约束":" · 温标未确认")
                    +(unknown>0?" · 未知温标 "+unknown+"/10800，仅比较温差":" · 精度未核验");
        }
    }

    public static Result render(ThermalRenderer.LevelFrame frame,float[] estimatedC,boolean safeScale) {
        if(frame==null || frame.levels==null || frame.levels.length!=PIXELS)
            throw new IllegalArgumentException("热力彩虹信号帧必须为 120×90");
        if(estimatedC!=null && estimatedC.length!=PIXELS)
            throw new IllegalArgumentException("热力彩虹温标帧必须为 120×90");
        int[] pixels=new int[PIXELS]; int guided=0,unknown=0,legendHigh=0;
        for(int i=0;i<PIXELS;i++) {
            int relative=frame.levels[i];
            if(relative<0 || relative>255) throw new IllegalArgumentException("热力彩虹色阶超出范围");
            float c=safeScale && estimatedC!=null?estimatedC[i]:Float.NaN;
            float floor=0,ceiling=UNKNOWN_CEILING;
            if(!Float.isNaN(c) && !Float.isInfinite(c)) {
                guided++; ceiling=warmCeiling(c);
                floor=c<=38?0:c>=40?208:(c-38)*104;
            } else unknown++;
            // Compress each supported relative range instead of clipping its fine detail.
            int level=Math.round(floor+(ceiling-floor)*relative/255f);
            pixels[i]=color(level); legendHigh=Math.max(legendHigh,Math.round(ceiling));
        }
        int[] legend=new int[256];
        for(int i=0;i<legend.length;i++) legend[i]=color(Math.round(i*legendHigh/255f));
        return new Result(pixels,legend,guided,unknown);
    }
    private static float warmCeiling(float c) {
        if(c<=28) return 144;
        if(c<=30) return 144+(c-28)*8;
        if(c<=34) return 160+(c-30)*8;
        if(c<=40) return 192+(c-34)*(32f/6);
        return 224;
    }
    private static int color(int level) {
        if(level<=192) return ThermalPalette.RAINBOW.color(level);
        if(level<=224) return interpolate(ThermalPalette.RAINBOW.color(192),BRIGHT_RED,(level-192)/32f);
        return interpolate(BRIGHT_RED,BRIGHT_END,(level-224)/31f);
    }
    private static int interpolate(int a,int b,float weight) {
        int color=0xff000000;
        for(int shift=0;shift<=16;shift+=8)
            color|=Math.round(((a>>>shift)&255)*(1-weight)+((b>>>shift)&255)*weight)<<shift;
        return color;
    }
}
