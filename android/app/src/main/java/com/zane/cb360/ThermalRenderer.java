package com.zane.cb360;

import java.util.Arrays;

/** Relative-signal colour/contrast rendering; Celsius mapping lives in TemperatureColourMap. */
public final class ThermalRenderer {
    /** Owned adaptive signal levels from the current frame, before any colour lookup. */
    public static final class LevelFrame {
        public final int[] levels;
        public final float windowLow,windowHigh,noiseSigma,detailWeight;
        public final boolean historyUsed;
        private final int[] mapping;
        private final boolean enhanced,filteredDetail;
        private final int brightness,contrast;
        private LevelFrame(int[] levels,float low,float high,float sigma,float detailWeight,boolean historyUsed,
                           int[] mapping,boolean enhanced,boolean filteredDetail,int brightness,int contrast) {
            this.levels=levels; windowLow=low; windowHigh=high; noiseSigma=sigma;
            this.detailWeight=detailWeight; this.historyUsed=historyUsed;
            this.mapping=mapping; this.enhanced=enhanced; this.filteredDetail=filteredDetail; this.brightness=brightness; this.contrast=contrast;
        }
    }
    private float low,high,sigma,detailWeight;
    private boolean initialized,lastCorrected,lastDetail,historyUsed;
    private boolean stabilizationEnabled=true;
    private long lastAt=-1;
    private final ThermalDisplayFilter filter=new ThermalDisplayFilter();
    public int[] render(short[] y16) {
        return renderFrame(null,y16,ThermalPalette.RAINBOW,true);
    }
    public int[] renderFrame(short[] raw,short[] corrected,ThermalPalette palette,boolean detail) {
        return renderFrame(raw,corrected,palette,detail,lastAt<0?0:lastAt+40);
    }
    public int[] renderFrame(short[] raw,short[] corrected,ThermalPalette palette,boolean detail,long now) {
        return renderFrame(raw,corrected,palette,detail,now,false);
    }
    public int[] renderFrame(short[] raw,short[] corrected,ThermalPalette palette,boolean detail,long now,boolean locked) {
        return renderFrame(raw,corrected,palette,detail,now,locked,50,50);
    }
    public int[] renderFrame(short[] raw,short[] corrected,ThermalPalette palette,boolean detail,long now,boolean locked,
                             int brightness,int contrast) {
        if(brightness<0 || brightness>100 || contrast<0 || contrast>100)
            throw new IllegalArgumentException("显示亮度和对比度必须为 0..100");
        if(palette==null) throw new IllegalArgumentException("显示色板缺失");
        LevelFrame frame=renderLevels(raw,corrected,detail,now,locked,brightness,contrast);
        int[] result=new int[frame.levels.length];
        for(int i=0;i<result.length;i++) result[i]=palette.color(frame.levels[i]);
        return result;
    }
    public LevelFrame renderLevels(short[] raw,short[] corrected,boolean detail,long now,boolean locked,
                                   int brightness,int contrast) {
        if(brightness<0 || brightness>100 || contrast<0 || contrast>100)
            throw new IllegalArgumentException("显示亮度和对比度必须为 0..100");
        boolean calibrated=corrected!=null;
        short[] y16;
        if(calibrated) {
            if(corrected.length!=10800) throw new IllegalArgumentException("校正显示帧尺寸不符");
            y16=corrected;
        } else {
            if(raw==null || raw.length!=11040) throw new IllegalArgumentException("原始显示帧尺寸不符");
            y16=Arrays.copyOfRange(raw,240,11040);
        }
        if(initialized && (lastCorrected!=calibrated || now<=lastAt)) reset();
        if(initialized && now-lastAt>=200) {
            if(locked) filter.reset(); else reset();
        }
        if(initialized && lastDetail!=detail) {
            if(locked) filter.reset(); else reset();
        }
        lastCorrected=calibrated; lastDetail=detail;
        ThermalDisplayFilter.Result filtered=filter.apply(y16,detail,now);
        sigma=filtered.sigma; historyUsed=filtered.historyUsed;
        float[] sorted=filtered.signal.clone(); Arrays.sort(sorted);
        float nextLow=sorted[216],nextHigh=sorted[10583];
        float sceneSpan=nextHigh-nextLow,center=(nextLow+nextHigh)*.5f;
        float noiseFloor=Math.max(8,12*sigma),span=Math.max(sceneSpan,noiseFloor);
        nextLow=center-span*.5f; nextHigh=center+span*.5f;
        float previousSpan=high-low;
        boolean sceneChanged=initialized && (Math.abs(center-(low+high)*.5f)>.6f*Math.max(span,previousSpan)
                || span>3*previousSpan || previousSpan>3*span);
        if(!initialized || (!locked && (sceneChanged || !stabilizationEnabled))) { low=nextLow; high=nextHigh; initialized=true; }
        else if(!locked) {
            float weight=1-(float)Math.exp(-(now-lastAt)/100f);
            low+=weight*(nextLow-low); high+=weight*(nextHigh-high);
        }
        // Interpolating from a quieter frame can leave the actual window narrower than
        // this frame's noise floor. Preserve the smoothed centre while enforcing gain safety.
        if(!locked && high-low<noiseFloor) {
            float smoothedCenter=(low+high)*.5f;
            low=smoothedCenter-noiseFloor*.5f; high=smoothedCenter+noiseFloor*.5f;
            if(high-low<noiseFloor) { low=Math.nextAfter(low,Double.NEGATIVE_INFINITY); high=Math.nextUp(high); }
        }
        lastAt=now;
        // A locked window must also have a fixed level mapping: per-frame CDF remapping
        // would otherwise change a pixel's colour despite unchanged signal limits.
        detailWeight=detail && !locked?.35f*Math.max(0,Math.min(1,(sceneSpan/Math.max(1,sigma)-6)/12)):0;
        // Spatial detail needs neighbourhood support above the estimated noise. Keep it
        // outside history/window statistics and disable it with a locked colour mapping.
        float[] displaySignal=detail && !locked?ThermalDisplayFilter.localContrast(filtered.signal,y16,sigma):filtered.signal;
        int[] levels=new int[y16.length];
        for(int i=0;i<levels.length;i++) levels[i]=Math.max(0,Math.min(255,Math.round((displaySignal[i]-low)*255/(high-low))));
        int[] lookup=detailWeight>0?detailMapping(levels,detailWeight):null;
        float contrastScale=contrast/50f,brightnessOffset=(brightness-50)*2.55f;
        // Controls affect the displayed level after CDF, keeping measurement signal and window bounds unchanged.
        for(int i=0;i<levels.length;i++) {
            int level=lookup!=null?lookup[levels[i]]:levels[i];
            level=Math.max(0,Math.min(255,Math.round((level-128)*contrastScale+128+brightnessOffset)));
            levels[i]=level;
        }
        return new LevelFrame(levels,low,high,sigma,detailWeight,historyUsed,lookup,detail && !locked,detail,brightness,contrast);
    }
    /** Maps an independently computed image with the reference frame's exact window and CDF. */
    public LevelFrame renderSibling(short[] corrected,LevelFrame anchor) {
        if(corrected==null || corrected.length!=10800 || anchor==null)
            throw new IllegalArgumentException("对照显示帧尺寸不符");
        ThermalDisplayFilter.Result filtered=new ThermalDisplayFilter().apply(corrected,anchor.filteredDetail,0);
        float[] signal=anchor.enhanced?ThermalDisplayFilter.localContrast(filtered.signal,corrected,anchor.noiseSigma):filtered.signal;
        int[] levels=new int[10800];
        float contrastScale=anchor.contrast/50f,brightnessOffset=(anchor.brightness-50)*2.55f;
        for(int i=0;i<levels.length;i++) {
            int level=Math.max(0,Math.min(255,Math.round((signal[i]-anchor.windowLow)*255/(anchor.windowHigh-anchor.windowLow))));
            if(anchor.mapping!=null) level=anchor.mapping[level];
            levels[i]=Math.max(0,Math.min(255,Math.round((level-128)*contrastScale+128+brightnessOffset)));
        }
        return new LevelFrame(levels,anchor.windowLow,anchor.windowHigh,anchor.noiseSigma,anchor.detailWeight,false,
                anchor.mapping,anchor.enhanced,anchor.filteredDetail,anchor.brightness,anchor.contrast);
    }
    private static int[] detailMapping(int[] levels,float weight) {
        int[] histogram=new int[256]; for(int level:levels) histogram[level]++;
        int cap=Math.max(1,levels.length*3/256),excess=0;
        for(int i=0;i<256;i++) if(histogram[i]>cap) { excess+=histogram[i]-cap; histogram[i]=cap; }
        for(int i=0;i<256;i++) histogram[i]+=excess/256+(i<excess%256?1:0);
        int[] mapping=new int[256]; int cumulative=0,baseline=histogram[0];
        for(int i=0;i<256;i++) {
            cumulative+=histogram[i];
            float equalized=levels.length==baseline?i:(cumulative-baseline)*255f/(levels.length-baseline);
            mapping[i]=Math.max(0,Math.min(255,Math.round((1-weight)*i+weight*equalized)));
        }
        return mapping;
    }
    public float windowLow() { return low; }
    public float windowHigh() { return high; }
    public float noiseSigma() { return sigma; }
    public float detailWeight() { return detailWeight; }
    public boolean historyUsed() { return historyUsed; }
    /** Smooth colour-window changes only; never blend prior thermal pixels or measurements. */
    public void setStabilizationEnabled(boolean enabled) {
        if(stabilizationEnabled==enabled) return;
        stabilizationEnabled=enabled; reset();
    }
    public void reset() { initialized=false; lastAt=-1; historyUsed=false; filter.reset(); }
}
