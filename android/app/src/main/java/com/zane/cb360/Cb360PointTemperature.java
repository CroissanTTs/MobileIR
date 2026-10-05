package com.zane.cb360;

/** Applies lifecycle and display checks around the calibrated surface-temperature conversion. */
public final class Cb360PointTemperature {
    public enum Problem { NONE,SHUTTER,REFERENCE,RANGE,RANGE_LOW,RANGE_HIGH,SATURATED,NONFINITE,SIGNAL,UNKNOWN }
    /** Includes legacy undirected range failures; none are evidence for a scene correction. */
    public static boolean isOutOfRange(Problem problem) {
        return problem==Problem.RANGE || problem==Problem.RANGE_LOW || problem==Problem.RANGE_HIGH;
    }
    public interface Evaluator { float evaluate(short relativeSignal); }
    public static final class Result {
        public final float value; public final String reason;
        /** Historical field name; holds the independent forward result in 0.4.0. */
        public final float nativeValue,below,above;
        public final Problem problem;
        public Result(float value,String reason,float nativeValue,float below,float above) {
            this(value,reason,nativeValue,below,above,reason==null?Problem.NONE:Problem.UNKNOWN);
        }
        public Result(float value,String reason,float nativeValue,float below,float above,Problem problem) {
            this.value=value; this.reason=reason; this.nativeValue=nativeValue; this.below=below; this.above=above;
            this.problem=problem;
        }
    }
    private static Result unavailable(Problem problem,String reason) { return unavailable(problem,reason,Float.NaN,Float.NaN,Float.NaN); }
    private static Result unavailable(Problem problem,String reason,float nativeValue,float below,float above) {
        return new Result(Float.NaN,reason,nativeValue,below,above,problem);
    }
    public static Result calculate(short corrected,short avgB,boolean reference,boolean closed,int probeStep,Evaluator evaluator) {
        if(closed) return unavailable(Problem.SHUTTER,"快门校准中");
        if(!reference) return unavailable(Problem.REFERENCE,"等待快门参考，请稍候");
        int signal=corrected-avgB;
        if(probeStep<1 || probeStep>=Short.MAX_VALUE || signal-probeStep<Short.MIN_VALUE || signal+probeStep>Short.MAX_VALUE)
            return unavailable(Problem.SIGNAL,"超出信号范围：探测器差分信号无法安全转换");
        float value=evaluator.evaluate((short)signal);
        if(Float.isNaN(value) || Float.isInfinite(value)) return unavailable(Problem.NONFINITE,"测温算法返回无效数值");
        if(value<=0) return unavailable(Problem.RANGE_LOW,"温度过低：估算结果不在 0–45℃ 实验显示范围内",value,Float.NaN,Float.NaN);
        if(value>45) return unavailable(Problem.RANGE_HIGH,"温度过高：估算结果超出 45℃ 实验显示上限",value,Float.NaN,Float.NaN);
        // The factory clamps out-of-curve signals to an endpoint plus B (e.g. 0.35℃).
        // A finite in-range number alone cannot distinguish that plateau from an actual reading.
        float below=evaluator.evaluate((short)(signal-probeStep)),above=evaluator.evaluate((short)(signal+probeStep));
        if(Float.isNaN(below) || Float.isInfinite(below) || Float.isNaN(above) || Float.isInfinite(above))
            return unavailable(Problem.NONFINITE,"相邻测温信号无效",value,below,above);
        if(Math.abs(value-below)<.00001f || Math.abs(value-above)<.00001f)
            return unavailable(Problem.SATURATED,"超出可测量范围：信号接近曲线边界或饱和，可调整选点或导出诊断",value,below,above);
        return new Result(value,null,value,below,above,Problem.NONE);
    }
}
