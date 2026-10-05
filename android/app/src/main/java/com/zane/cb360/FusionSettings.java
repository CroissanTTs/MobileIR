package com.zane.cb360;

/** Display registration in the phone's natural orientation; never a measurement calibration. */
public final class FusionSettings {
    public enum Mode {
        THERMAL("纯热像"),EDGES("RGB 边缘辅助"),BLEND("RGB 透明叠加");
        public final String label;
        Mode(String label) { this.label=label; }
    }
    public final Mode mode;
    public final int mix,extraRotation;
    public final float offsetX,offsetY,scale;
    public final boolean mirror,aligned;
    public final ThermalFacing facing;
    public FusionSettings() { this(Mode.THERMAL,55,0,0,1,0,false,false,ThermalFacing.OUTWARD); }
    private FusionSettings(Mode mode,int mix,float x,float y,float scale,int rotation,boolean mirror,boolean aligned,ThermalFacing facing) {
        if(facing==null || mode==null || mix<0 || mix>100 || !finite(x) || !finite(y) || Math.abs(x)>.5f || Math.abs(y)>.5f
                || !finite(scale) || scale<.5f || scale>4 || (rotation!=0 && rotation!=90 && rotation!=180 && rotation!=270))
            throw new IllegalArgumentException("融合显示设置无效");
        this.mode=mode; this.mix=mix; offsetX=x; offsetY=y; this.scale=scale; extraRotation=rotation; this.mirror=mirror; this.aligned=aligned; this.facing=facing;
    }
    private static boolean finite(float n) { return !Float.isNaN(n) && !Float.isInfinite(n); }
    public FusionSettings withMode(Mode value) { return new FusionSettings(value,mix,offsetX,offsetY,scale,extraRotation,mirror,aligned,facing); }
    public FusionSettings withMix(int value) { return new FusionSettings(mode,value,offsetX,offsetY,scale,extraRotation,mirror,aligned,facing); }
    public FusionSettings withAlignment(float x,float y,float zoom,int rotation,boolean flip) {
        return new FusionSettings(mode,mix,x,y,zoom,rotation,flip,false,facing);
    }
    public FusionSettings withFacing(ThermalFacing value) { return new FusionSettings(mode,mix,offsetX,offsetY,scale,extraRotation,mirror,aligned,value); }
    public FusionSettings confirmed(boolean value) { return new FusionSettings(mode,mix,offsetX,offsetY,scale,extraRotation,mirror,value,facing); }
}
