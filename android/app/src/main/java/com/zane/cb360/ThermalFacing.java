package com.zane.cb360;

/** Physical direction of the USB thermal lens, independent of the optional phone camera. */
public enum ThermalFacing {
    OUTWARD("朝外"),SELFIE("朝自己");

    public final String label;
    ThermalFacing(String label) { this.label=label; }
    public static ThermalFacing fromPreference(String value) {
        for(ThermalFacing facing:values()) if(facing.name().equals(value)) return facing;
        return OUTWARD;
    }
}
