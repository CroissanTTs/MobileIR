package com.zane.cb360;

/** Worker-only observation and bounded scene-repair policy; it never estimates target distance. */
public final class AutoCapturePolicy {
    public enum Mode { RECOVERING, OBSERVING, MEASURING }
    public static final class Snapshot {
        public final Mode mode;
        public final String message,statusLabel,correctionReason;
        public final Cb360PointTemperature.Problem primaryProblem;
        public final boolean requestCorrection;
        public final int attempts;
        private Snapshot(Mode mode,String message,String statusLabel,Cb360PointTemperature.Problem primaryProblem,
                         boolean requestCorrection,String correctionReason,int attempts) {
            this.mode=mode; this.message=message; this.statusLabel=statusLabel; this.primaryProblem=primaryProblem;
            this.requestCorrection=requestCorrection;
            this.correctionReason=correctionReason; this.attempts=attempts;
        }
    }

    private static final long RECOVERY_MS=1000,HEALTHY_RESET_MS=5000,FRAME_GAP_MS=1000;
    private static final int MIN_FRAMES=5,MAX_ATTEMPTS=3;
    private static final String CORRECTION_REASON="持续大范围测温信号异常，尝试自动快门校正";
    private long lastAt=-1,generation=-1,validAt=-1,faultAt=-1,healthyAt=-1,nextCorrectionAt;
    private int validFrames,faultFrames,attempts;
    private boolean pending;
    private Snapshot latest;
    private Cb360PointTemperature.Problem latestProblem;
    private AutoCalibrationLevel level=AutoCalibrationLevel.DEFAULT;

    public AutoCapturePolicy() { reset(); }
    public Snapshot snapshot() { return latest; }
    public AutoCalibrationLevel level() { return level; }
    /** A cadence change restarts anomaly evidence without releasing any retry/backoff safety limit. */
    public void setLevel(AutoCalibrationLevel level) {
        if(level==null) throw new IllegalArgumentException("自动校正档位缺失");
        if(this.level==level) return;
        this.level=level;
        faultAt=-1; faultFrames=0; pending=false;
        publish(latest.mode,latest.message,latest.statusLabel);
    }

    /** Quiet interval only; callers must separately verify fresh hardware/reference eligibility. */
    public boolean correctionAllowed(long now) {
        if(now<0) throw new IllegalArgumentException("校正查询时间无效");
        return now>=nextCorrectionAt;
    }

    /** Call once per fresh processed frame; eligibility must include open shutter and matching active K. */
    public Snapshot update(long now,long measurementGeneration,boolean referenceReady,boolean hardwareRecoverable,
                           boolean forceObservation,boolean distanceDeclaredBeyondRange,
                           Cb360PointTemperature.Problem primaryProblem,boolean primaryValid,boolean widespreadSensorFault) {
        if(now<0 || measurementGeneration<0 || primaryProblem==null)
            throw new IllegalArgumentException("自动观察输入无效");
        boolean fresh=lastAt<0 || now!=lastAt;
        if(generation!=measurementGeneration || (lastAt>=0 && (now<lastAt || now-lastAt>FRAME_GAP_MS)))
            clearContinuity();
        generation=measurementGeneration; lastAt=now; latestProblem=primaryProblem;

        if(forceObservation || distanceDeclaredBeyondRange) {
            clearContinuity();
            return publish(Mode.OBSERVING,distanceDeclaredBeyondRange?
                    "远景或距离未确认，仅观察相对冷暖":"观察模式，仅显示相对冷暖","观察温差");
        }
        if(!referenceReady || !hardwareRecoverable || primaryProblem==Cb360PointTemperature.Problem.SHUTTER
                || primaryProblem==Cb360PointTemperature.Problem.REFERENCE) {
            clearContinuity();
            return publish(Mode.RECOVERING,primaryProblem==Cb360PointTemperature.Problem.SHUTTER?
                    "快门校正中，暂时观察相对冷暖":"等待有效设备数据与校正参考，暂时观察相对冷暖",
                    primaryProblem==Cb360PointTemperature.Problem.SHUTTER?"校正中":"等待测温");
        }
        if(primaryValid) {
            pending=false; faultAt=-1; faultFrames=0;
            if(fresh) {
                if(validAt<0) validAt=now;
                validFrames=Math.min(MIN_FRAMES,validFrames+1);
            }
            if(widespreadSensorFault) healthyAt=-1;
            else if(fresh) {
                if(healthyAt<0) healthyAt=now;
                if(now-healthyAt>=HEALTHY_RESET_MS && validFrames>=MIN_FRAMES) attempts=0;
            }
            if(validAt>=0 && now-validAt>=RECOVERY_MS && validFrames>=MIN_FRAMES)
                return publish(Mode.MEASURING,"实验表面温度，绝对精度未核验","表面温度");
            return publish(Mode.RECOVERING,"正在检查连续有效测温数据，暂时观察相对冷暖","等待测温");
        }

        validAt=healthyAt=-1; validFrames=0;
        boolean repairable=primaryProblem==Cb360PointTemperature.Problem.SIGNAL
                || primaryProblem==Cb360PointTemperature.Problem.SATURATED
                || primaryProblem==Cb360PointTemperature.Problem.NONFINITE;
        if(!repairable || !widespreadSensorFault) {
            pending=false; faultAt=-1; faultFrames=0;
        } else {
            if(fresh) {
                if(faultAt<0) faultAt=now;
                faultFrames=Math.min(MIN_FRAMES,faultFrames+1);
            }
            if(faultAt>=0 && now-faultAt>=level.sceneFaultPersistenceMs && faultFrames>=MIN_FRAMES
                    && attempts<MAX_ATTEMPTS && correctionAllowed(now)) pending=true;
        }
        return publish(Mode.OBSERVING,observationMessage(primaryProblem),observationLabel(primaryProblem));
    }

    /** Acknowledge an actual shutter start. Manual/reference corrections also impose a quiet interval. */
    public void correctionStarted(long now) { correctionStarted(now,true); }

    /** Explicit manual starts take precedence over a pending automatic scene request. */
    public void correctionStarted(long now,boolean sceneCorrection) {
        if(now<0) throw new IllegalArgumentException("校正时间无效");
        long delay=10000;
        if(sceneCorrection&&pending) {
            attempts++;
            delay=attempts==1?10000:attempts==2?30000:60000;
        }
        long due=now>Long.MAX_VALUE-delay?Long.MAX_VALUE:now+delay;
        nextCorrectionAt=Math.max(nextCorrectionAt,due);
        clearContinuity();
        latestProblem=Cb360PointTemperature.Problem.SHUTTER;
        publish(Mode.RECOVERING,"快门校正中，暂时观察相对冷暖","校正中");
    }

    /** Start a new USB session. Measurement/point changes must use update instead to preserve the retry budget. */
    public void reset() {
        lastAt=generation=-1; nextCorrectionAt=0; attempts=0;
        clearContinuity();
        latestProblem=Cb360PointTemperature.Problem.UNKNOWN;
        publish(Mode.RECOVERING,"等待有效设备数据与校正参考，暂时观察相对冷暖","等待测温");
    }

    private void clearContinuity() {
        validAt=faultAt=healthyAt=-1; validFrames=faultFrames=0; pending=false;
    }
    private Snapshot publish(Mode mode,String message,String statusLabel) {
        latest=new Snapshot(mode,message,statusLabel,latestProblem,pending,pending?CORRECTION_REASON:null,attempts);
        return latest;
    }
    private static String observationLabel(Cb360PointTemperature.Problem problem) {
        switch(problem) {
            case RANGE_LOW: return "温度过低";
            case RANGE_HIGH: return "温度过高";
            case RANGE: case SATURATED: return "超出可测量范围";
            case SIGNAL: return "超出信号范围";
            case NONFINITE: return "读数不可用";
            default: return "测温不可用";
        }
    }
    private String observationMessage(Cb360PointTemperature.Problem problem) {
        if(problem==Cb360PointTemperature.Problem.RANGE_LOW) return "温度过低：估算结果不在 0–45℃ 实验显示范围内，仅观察相对冷暖";
        if(problem==Cb360PointTemperature.Problem.RANGE_HIGH) return "温度过高：估算结果超出 45℃ 实验显示上限，仅观察相对冷暖";
        if(problem==Cb360PointTemperature.Problem.RANGE) return "超出实验测温显示范围，仅观察相对冷暖";
        if(attempts>=MAX_ATTEMPTS) return observationLabel(problem)+"，自动校正已尝试；继续观察相对冷暖或手动校正";
        switch(problem) {
            case SATURATED: return "超出可测量范围：信号接近曲线边界或饱和，仅观察相对冷暖";
            case NONFINITE: return "算法读数暂不可用，仅观察相对冷暖";
            case SIGNAL: return "超出信号范围，仅观察相对冷暖";
            default: return "测温暂不可用，仅观察相对冷暖";
        }
    }
}
