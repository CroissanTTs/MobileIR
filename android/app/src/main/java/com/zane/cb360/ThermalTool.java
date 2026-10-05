package com.zane.cb360;

/** Measurement modes on the unchanged 120 × 90 sensor grid. */
public enum ThermalTool {
    CENTER("中心"), POINT("单点"), SURROUND("周边"), REGION("区域"), EXTREMES("极值"), FACE("人脸方框均温");

    public final String label;
    ThermalTool(String label) { this.label=label; }
}
