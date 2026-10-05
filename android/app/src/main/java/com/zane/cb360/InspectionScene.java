package com.zane.cb360;

import java.util.Locale;

/** Declared target and mounting direction; it does not sense physical lens direction or range. */
public enum InspectionScene {
    OBJECT("物体巡查",TemperatureProfile.OBJECT,ThermalFacing.OUTWARD,CameraLens.BACK),
    SELF("测自己",TemperatureProfile.HUMAN_SURFACE,ThermalFacing.SELFIE,CameraLens.FRONT),
    OTHER("测别人",TemperatureProfile.HUMAN_SURFACE,ThermalFacing.OUTWARD,CameraLens.BACK);
    public final String label;
    public final TemperatureProfile profile;
    public final ThermalFacing facing;
    public final CameraLens lens;
    InspectionScene(String label,TemperatureProfile profile,ThermalFacing facing,CameraLens lens) {
        this.label=label;this.profile=profile;this.facing=facing;this.lens=lens;
    }
    public static InspectionScene restore(String saved,TemperatureProfile legacy,ThermalFacing facing) {
        for(InspectionScene scene:values())if(scene.name().equals(saved))return scene;
        return facing==ThermalFacing.SELFIE?SELF:legacy==TemperatureProfile.HUMAN_SURFACE?OTHER:OBJECT;
    }
    public ThermalProcessor.Settings configure(ThermalProcessor.Settings current,float objectDistance) {
        if(current==null || (objectDistance!=.5f && objectDistance!=1))throw new IllegalArgumentException("场景补偿参数无效");
        long generation=current.generation+1;
        ThermalProcessor.Settings next=current.withTemperatureProfile(profile).withDistance(this==OBJECT?objectDistance:.5f,generation);
        return this==OBJECT?next:next.withTool(ThermalTool.FACE,next.point,next.region,generation);
    }
    public String hint(float distance) {
        return (this==SELF?"镜头与前摄同向":"镜头与后摄同向")+String.format(Locale.CHINA," · %.1f m 补偿",distance);
    }
}
