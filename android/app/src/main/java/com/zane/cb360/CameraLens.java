package com.zane.cb360;

/** Explicit requested phone lens; absence must never select the other facing. */
public enum CameraLens {
    BACK("后置摄像头",1),FRONT("前置摄像头",0);
    public final String label;
    // CameraCharacteristics.LENS_FACING values, kept here without an Android dependency.
    final int facing;
    CameraLens(String label,int facing) { this.label=label;this.facing=facing; }
}
