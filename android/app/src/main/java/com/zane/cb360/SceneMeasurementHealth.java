package com.zane.cb360;

/** Sparse checks of independent sensor locations; actual out-of-range scenes are never NUC evidence. */
public final class SceneMeasurementHealth {
    private SceneMeasurementHealth() {}
    public static final class Report {
        public final int probes,valid,outOfRange,recoverableFaults;
        private Report(int probes,int valid,int outOfRange,int recoverableFaults) {
            this.probes=probes; this.valid=valid; this.outOfRange=outOfRange; this.recoverableFaults=recoverableFaults;
        }
        public boolean widespreadSensorFault() { return recoverableFaults>=5; }
    }
    public static boolean recoverable(Cb360PointTemperature.Problem problem) {
        return problem==Cb360PointTemperature.Problem.SIGNAL || problem==Cb360PointTemperature.Problem.SATURATED
                || problem==Cb360PointTemperature.Problem.NONFINITE;
    }
    public static Report check(short[] y16,ThermalTools.Reader reader) {
        if(y16==null || y16.length!=10800 || reader==null) throw new IllegalArgumentException("场景检查需要完整传感器帧");
        int valid=0,range=0,faults=0;
        for(int y:new int[]{15,45,75}) for(int x:new int[]{20,60,100}) {
            Cb360PointTemperature.Result result=reader.read(y16[y*120+x]);
            if(result==null) continue;
            if(result.reason==null && !Float.isNaN(result.value) && !Float.isInfinite(result.value)) valid++;
            else if(Cb360PointTemperature.isOutOfRange(result.problem)) range++;
            else if(recoverable(result.problem)) faults++;
        }
        return new Report(9,valid,range,faults);
    }
}
