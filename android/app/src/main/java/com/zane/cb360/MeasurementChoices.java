package com.zane.cb360;

/** Visible measurement choices and migration of legacy persisted center modes. */
public final class MeasurementChoices {
    public static final int CENTER_POINT=45*120+60;
    private MeasurementChoices() {}

    /** Each caller owns its array; there is no mutable shared choice list. */
    public static ThermalTool[] visibleTools() {
        return new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION};
    }

    public static ThermalTool[] visibleTools(TemperatureProfile profile) {
        return profile==TemperatureProfile.HUMAN_SURFACE?
                new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION,ThermalTool.FACE}:visibleTools();
    }

    public static ThermalTool restoreTool(ThermalTool original) {
        return legacyCenter(original)?ThermalTool.POINT:original;
    }

    /** Pass the original persisted tool, before restoreTool discards its center-mode identity. */
    public static int restorePoint(ThermalTool original,int savedPoint) {
        return legacyCenter(original)?CENTER_POINT:Math.max(0,Math.min(10799,savedPoint));
    }

    public static String label(ThermalTool tool) {
        switch(restoreTool(tool)) {
            case FACE:return "人脸方框均温";
            case SURROUND:return "周边 4 点均温";
            case REGION:return "区域 9 点均温";
            default:return "测点";
        }
    }

    private static boolean legacyCenter(ThermalTool tool) {
        return tool==null || tool==ThermalTool.CENTER || tool==ThermalTool.EXTREMES;
    }
}
