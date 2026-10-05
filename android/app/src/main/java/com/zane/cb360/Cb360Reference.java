package com.zane.cb360;

import com.zane.cb360.protocol.SensorCalibrationState;

/** Session baseline and two successive shutter references, confined to the USB worker. */
public final class Cb360Reference {
    private float original=Float.NaN,currentShutter,currentLens,currentFpa,lastShutter,lastLens;
    private long referenceAt=-1,closedAt=-1;
    private boolean closed,capturedThisClosure,hasPrevious;
    private boolean fullReady,fullPending;
    private float fullFpa,fullLens;

    /** Context invalidation/legacy callers require a new complete NUC. */
    public void beginCycle() { beginCycle(Cb360ShutterCycle.Mode.FULL_NUC); }
    public void beginCycle(Cb360ShutterCycle.Mode mode) {
        if(mode==null) throw new IllegalArgumentException("快门类型缺失");
        referenceAt=-1; closedAt=-1; capturedThisClosure=false; fullPending=false;
        if(mode==Cb360ShutterCycle.Mode.FULL_NUC) fullReady=false;
    }
    /** A sent On is not yet proof of a fresh, usable reopened frame. */
    public void completeCycle(Cb360ShutterCycle.Mode mode) {
        if(mode==null) throw new IllegalArgumentException("快门类型缺失");
        fullPending=mode==Cb360ShutterCycle.Mode.FULL_NUC;
    }
    public boolean needsFullNuc(SensorCalibrationState p,long now) {
        return !fullReady || !hasReference() || p==null || now<referenceAt
                || !finite(p.fRealTimeShutterTemp) || !finite(p.fRealTimeLensTemp) || !finite(p.fRealTimeFocusTemp)
                || !finite(currentShutter) || !finite(currentLens) || !finite(currentFpa)
                || Math.abs(p.fRealTimeFocusTemp-fullFpa)>=1.5f || Math.abs(p.fRealTimeLensTemp-fullLens)>=1.5f;
    }
    public Cb360ShutterCycle.Mode correctionMode(SensorCalibrationState p,long now,boolean forceFull) {
        return forceFull || needsFullNuc(p,now)?Cb360ShutterCycle.Mode.FULL_NUC:Cb360ShutterCycle.Mode.REFERENCE_ONLY;
    }
    public void sessionBaseline(SensorCalibrationState p) {
        if(Float.isNaN(original)) original=p.fRealTimeShutterTemp;
    }
    /** Returns true only when a closed frame can replace the independent B array. */
    public boolean observe(SensorCalibrationState p,boolean isClosed,long now) {
        sessionBaseline(p);
        closed=isClosed;
        if(!closed) {
            if(fullPending) {
                fullReady=reason(p,now)==null;
                if(fullReady) { fullFpa=currentFpa; fullLens=currentLens; }
                fullPending=false;
            }
            closedAt=-1; capturedThisClosure=false; return false;
        }
        if(closedAt<0) { closedAt=now; referenceAt=-1; }
        if(now-closedAt<200) return false;
        if(!capturedThisClosure) {
            lastShutter=hasPrevious?currentShutter:p.fRealTimeShutterTemp;
            lastLens=hasPrevious?currentLens:p.fRealTimeLensTemp;
            capturedThisClosure=true; hasPrevious=true;
        }
        currentShutter=p.fRealTimeShutterTemp; currentLens=p.fRealTimeLensTemp;
        currentFpa=p.fRealTimeFocusTemp; referenceAt=now; return true;
    }
    public boolean hasReference() { return referenceAt>=0; }
    public boolean valid(SensorCalibrationState p,long now) {
        return reason(p,now)==null;
    }
    /** Optional earlier refresh; invalid references still require the caller's mandatory correction path. */
    public boolean refreshDue(SensorCalibrationState p,long now,AutoCalibrationLevel level) {
        return level!=null && valid(p,now) && now-referenceAt>=level.referenceRefreshMs;
    }
    /** Null means usable. Lens drift supplements the CB360 FPA and reference-age checks. */
    public String reason(SensorCalibrationState p,long now) {
        if(closed) return "快门校正中";
        if(p==null || !finite(p.fRealTimeShutterTemp) || !finite(p.fRealTimeLensTemp) || !finite(p.fRealTimeFocusTemp))
            return "设备温度参数无效，等待有效数据";
        if(!hasReference()) return "等待快门参考，请稍候";
        if(!finite(currentShutter) || !finite(currentLens) || !finite(currentFpa))
            return "快门参考参数无效，需要重新校正";
        if(now<referenceAt) return "快门参考时钟异常，需要重新校正";
        if(now-referenceAt>30000) return "快门参考已超过 30 秒，需要重新校正";
        if(Math.abs(p.fRealTimeFocusTemp-currentFpa)>=1.5f) return "内部 FPA 温漂达到 1.5℃，需要重新校正";
        if(Math.abs(p.fRealTimeLensTemp-currentLens)>=1.5f) return "镜头温漂达到 1.5℃，需要重新校正";
        return null;
    }
    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }
    public void apply(SensorCalibrationState p) {
        p.fOrinalShutterTemp=original;
        p.fCurrentShutterTemp=currentShutter; p.fCurrentLensTemp=currentLens;
        p.fLastShutterTemp=lastShutter; p.fLastLensTemp=lastLens; p.fLastFocusTemp=currentFpa;
    }
}
