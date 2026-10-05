package com.zane.cb360;

/** Factory full NUC or bounded reference-only timing, advanced while reading USB frames. */
public final class Cb360ShutterCycle {
    public enum Mode { REFERENCE_ONLY,FULL_NUC }
    private long dueAt=-1;
    private long beganAt=-1,referenceAt=-1;
    private Mode mode=Mode.FULL_NUC;
    private boolean nucSent;
    public boolean active() { return dueAt>=0; }
    public void begin(long now) { begin(now,Mode.FULL_NUC); }
    public void begin(long now,Mode mode) {
        if(now<0 || mode==null) throw new IllegalArgumentException("快门启动参数无效");
        if(active()) throw new IllegalStateException("快门流程仍在进行");
        this.mode=mode; beganAt=now; referenceAt=-1;
        dueAt=now+(mode==Mode.REFERENCE_ONLY?300:400); nucSent=false;
    }
    /** Call only after this cycle's stable closed frame has successfully updated native B. */
    public void referenceCaptured(long at) {
        if(!active()) throw new IllegalStateException("快门流程尚未启动或已经结束");
        if(at<beganAt) throw new IllegalArgumentException("快门参考早于本轮启动");
        if(referenceAt<0 || at<referenceAt) referenceAt=at;
    }
    public String next(long now) {
        if(!active() || now<dueAt) return null;
        if(mode==Mode.REFERENCE_ONLY) {
            // Keep the factory 300ms close and require confirmed stable B. Missing frames
            // must not leave the shutter shut indefinitely; the owner retries full NUC.
            if((referenceAt>=beganAt && referenceAt<=now) || now-beganAt>=800) {
                dueAt=-1; return "ShutterOn=1";
            }
            return null;
        }
        if(!nucSent) { nucSent=true; dueAt=now+2000; return "DoNUC=1"; }
        dueAt=-1; return "ShutterOn=1";
    }
    public void afterNucSent(long completedAt) {
        if(!active() || mode!=Mode.FULL_NUC || !nucSent) throw new IllegalStateException("NUC 指令尚未进入发送阶段");
        dueAt=Math.max(dueAt,completedAt+2000);
    }
}
