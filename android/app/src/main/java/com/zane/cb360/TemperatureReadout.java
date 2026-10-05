package com.zane.cb360;

import java.util.Locale;

/** Pure, per-reading presentation rules. The caller supplies the global readiness gate. */
public final class TemperatureReadout {
    public static final float MIN_C=28f,MAX_C=40f;
    private TemperatureReadout() {}

    public static String format(float value,Cb360PointTemperature.Problem problem,boolean available) {
        if(!available) return "—";
        if(problem==Cb360PointTemperature.Problem.RANGE_LOW) return "<28℃";
        if(problem==Cb360PointTemperature.Problem.RANGE_HIGH) return ">40℃";
        if(problem!=Cb360PointTemperature.Problem.NONE || (Float.isNaN(value) || Float.isInfinite(value))) return "—";
        if(value<MIN_C) return "<28℃";
        if(value>MAX_C) return ">40℃";
        return String.format(Locale.US,"%.1f℃",value);
    }

    public static String format(ThermalTools.Sample sample,boolean available) {
        if(sample==null || (sample.reason!=null && sample.problem==Cb360PointTemperature.Problem.NONE)) return "—";
        return format(sample.value,sample.problem,available);
    }

    public static String average(float value,int count,boolean available) {
        if(count<=0 || (Float.isNaN(value) || Float.isInfinite(value)) || value<MIN_C || value>MAX_C) return "—";
        return format(value,Cb360PointTemperature.Problem.NONE,available);
    }

    public static String primary(ThermalProcessor.Frame frame) {
        if(frame==null || !frame.canShowMeasurements()) return "—";
        ThermalTools.Summary summary=frame.measurements;
        if(summary==null) return frame.reason==null?format(frame.temperature,Cb360PointTemperature.Problem.NONE,true):"—";
        switch(summary.tool) {
            case FACE:
                if(summary.face!=null && summary.face.ready()) return average(summary.face.mean,summary.face.validCount,true);
                return summary.face==null?"—":format(Float.NaN,summary.face.problem,true);
            case SURROUND: return average(summary.surroundMean,summary.surroundValid,true);
            case REGION: return average(summary.regionMean,summary.regionValid,true);
            case POINT: return format(summary.selected,true);
            default: return format(summary.center,true);
        }
    }

    public static String summaryAverage(ThermalTools.Summary summary,boolean available) {
        if(summary==null) return "—";
        return summary.tool==ThermalTool.FACE?summary.face!=null && summary.face.ready()?
                average(summary.face.mean,summary.face.validCount,available):"—":average(summary.surroundMean,summary.surroundValid,available);
    }

    public static String photoPrimary(ThermalProcessor.Frame frame) {
        String reading=primary(frame);
        if(frame.settings.tool==ThermalTool.FACE && (reading.startsWith("<") || reading.startsWith(">")))
            return "框内温度 "+reading+" · 均温不可用";
        return MeasurementChoices.label(frame.settings.tool)+"  "+reading;
    }

    public static String faceNotice(ThermalProcessor.Frame frame) {
        FaceRegionMeasurement.Result face=frame.measurements.face;
        return face.ready()?face.countLabel()+" · 框内表面均温":face.reason;
    }
}
