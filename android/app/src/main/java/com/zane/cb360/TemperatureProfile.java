package com.zane.cb360;

/** Observation profile and surround-average selection; never a core-body temperature conversion. */
public enum TemperatureProfile {
    OBJECT("物体巡查"),HUMAN_SURFACE("人体表面");

    public final String label;
    TemperatureProfile(String label) { this.label=label; }
}
