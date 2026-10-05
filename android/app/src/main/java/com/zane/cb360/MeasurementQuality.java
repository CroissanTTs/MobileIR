package com.zane.cb360;

import java.util.ArrayDeque;

/** Signal stability is deliberately separate from absolute temperature accuracy. Worker-only. */
public final class MeasurementQuality {
    public static final long WINDOW_MS=3000;
    public static final float STABLE_RANGE=.3f;
    public static final float STABLE_SLOPE_C_PER_SECOND=.05f;
    public enum State { WAITING, STABLE, UNSTABLE, INVALID }
    public static final class Snapshot {
        public final State state;
        public final int samples;
        public final long continuousMs;
        public final float mean,min,max,standardDeviation,range,slopeCPerSecond;
        public final String accuracy="未核验（缺少参考温度）";
        private Snapshot(State state,int samples,long continuousMs,float mean,float min,float max,float sd,float slope) {
            this.state=state; this.samples=samples; this.continuousMs=continuousMs;
            this.mean=mean; this.min=min; this.max=max; this.standardDeviation=sd; range=max-min; slopeCPerSecond=slope;
        }
    }
    private static final class Sample {
        final long at; final float value;
        Sample(long at,float value) { this.at=at; this.value=value; }
    }
    private final ArrayDeque<Sample> samples=new ArrayDeque<>();
    private long context,lastFrameAt=-1,lastSampleAt=-1,continuousAt=-1;
    public void restart() { reset(); }
    public Snapshot update(long now,float value,long newContext,String error) {
        if(error!=null || Float.isNaN(value) || Float.isInfinite(value)) {
            reset(); return new Snapshot(State.INVALID,0,0,Float.NaN,Float.NaN,Float.NaN,Float.NaN,Float.NaN);
        }
        if(lastFrameAt<0 || context!=newContext || now<lastFrameAt || now-lastFrameAt>1000) reset();
        context=newContext; lastFrameAt=now;
        if(continuousAt<0) continuousAt=now;
        if(lastSampleAt<0 || now-lastSampleAt>=100) {
            samples.addLast(new Sample(now,value)); lastSampleAt=now;
        }
        while(!samples.isEmpty() && samples.peekFirst().at<now-WINDOW_MS) samples.removeFirst();
        int n=samples.size(); float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        long origin=samples.peekFirst().at; double sum=0,timeSum=0;
        for(Sample s:samples) { sum+=s.value; timeSum+=(s.at-origin)/1000.0; min=Math.min(min,s.value); max=Math.max(max,s.value); }
        double mean=sum/n,meanTime=timeSum/n,squares=0,timeSquares=0,covariance=0;
        // Relative, centred timestamps avoid cancellation after a long device uptime.
        for(Sample s:samples) { double deltaValue=s.value-mean,deltaTime=(s.at-origin)/1000.0-meanTime; squares+=deltaValue*deltaValue; timeSquares+=deltaTime*deltaTime; covariance+=deltaTime*deltaValue; }
        float slope=timeSquares>0?(float)(covariance/timeSquares):Float.NaN;
        State state=now-continuousAt<WINDOW_MS || n<15?State.WAITING:
                max-min<=STABLE_RANGE+.00001f && Math.abs(slope)<=STABLE_SLOPE_C_PER_SECOND+.000001f?State.STABLE:State.UNSTABLE;
        return new Snapshot(state,n,now-continuousAt,(float)mean,min,max,(float)Math.sqrt(squares/n),slope);
    }
    private void reset() { samples.clear(); lastFrameAt=-1; lastSampleAt=-1; continuousAt=-1; }
}
