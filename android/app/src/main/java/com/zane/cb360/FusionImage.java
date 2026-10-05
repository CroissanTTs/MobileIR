package com.zane.cb360;

/** Owned composite of a specific thermal/RGB pair. Safe to retain for freeze and photo. */
public final class FusionImage {
    public final int width,height,rotation;
    public final int[] pixels;
    public final long thermalTime,rgbTime,timeDifferenceMs;
    public final boolean rgbUsed,timestampReliable,aligned;
    public final FusionSettings.Mode mode;
    public final FusionSettings settings;
    public final String status;
    FusionImage(int width,int height,int[] pixels,int rotation,long thermalTime,long rgbTime,
                boolean rgbUsed,boolean timestampReliable,FusionSettings settings,String status) {
        this.width=width; this.height=height; this.pixels=pixels; this.rotation=rotation;
        this.thermalTime=thermalTime; this.rgbTime=rgbTime; this.timeDifferenceMs=rgbUsed?Math.abs(thermalTime-rgbTime):0;
        this.rgbUsed=rgbUsed; this.timestampReliable=timestampReliable; this.aligned=settings.aligned;
        this.mode=settings.mode; this.status=status;
        this.settings=settings;
    }
}
