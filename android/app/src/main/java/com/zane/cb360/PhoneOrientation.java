package com.zane.cb360;

/** Combines the fixed USB camera mounting correction with the actual Android display rotation. */
public final class PhoneOrientation {
    private PhoneOrientation() {}
    public static int displayDegrees(int rotation) {
        if(rotation<0 || rotation>3) throw new IllegalArgumentException("屏幕方向无效");
        return rotation*90;
    }
    public static int thermalRotation(int mountingDegrees,int displayRotation) {
        return thermalRotation(mountingDegrees,displayRotation,ThermalFacing.OUTWARD);
    }
    public static int thermalRotation(int mountingDegrees,int displayRotation,ThermalFacing facing) {
        if(facing==null) throw new IllegalArgumentException("热成像镜头朝向缺失");
        new DisplayOrientation(mountingDegrees);
        // Viewing the same handset turn from opposite lens directions reverses its sign.
        // The two portrait positions stay identical; each landscape differs by 180 degrees.
        int turn=displayDegrees(displayRotation);
        return (mountingDegrees+(facing==ThermalFacing.SELFIE?turn:-turn)+360)%360;
    }
}
