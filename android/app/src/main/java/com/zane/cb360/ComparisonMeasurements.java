package com.zane.cb360;

import java.util.Arrays;

/** Full-frame comparison of actual forward conversions, with a bounded factory-call budget. */
public final class ComparisonMeasurements {
    public interface Clock { long now(); }
    public static final class Result {
        public final float[] factoryC,independentC;
        public final int pairedPixels,totalPixels,factorySignals;
        public final float meanAbsoluteC,maxAbsoluteC;
        public final boolean complete;
        private Result(float[] a,float[] b,int paired,int signals,double sum,float max,boolean complete) {
            factoryC=a; independentC=b; pairedPixels=paired; totalPixels=a.length; factorySignals=signals;
            this.complete=complete;
            meanAbsoluteC=complete && paired>0?(float)(sum/paired):Float.NaN;
            maxAbsoluteC=complete && paired>0?max:Float.NaN;
        }
    }
    private ComparisonMeasurements() { }
    public static Result calculate(short[] a,short[] b,ThermalTools.Reader factory,ThermalTools.Reader independent,
                                   int maxSignals,long maxMs,Clock clock) {
        if(a==null || b==null || a.length!=b.length || a.length==0 || maxSignals<1 || maxMs<1)
            throw new IllegalArgumentException("对照数据或预算无效");
        float[] ac=new float[a.length],bc=new float[b.length]; Arrays.fill(ac,Float.NaN); Arrays.fill(bc,Float.NaN);
        SignalCache cacheA=new SignalCache(a),cacheB=new SignalCache(b);
        long start=clock.now(); int paired=0; double sum=0; float max=0; boolean complete=true;
        for(int i=0;i<a.length;i++) {
            boolean newA=!cacheA.has(a[i]),newB=!cacheB.has(b[i]);
            // Check before each conversion and periodically while visiting cached pixels.
            // Per-pixel Android clock JNI calls can consume the entire comparison budget.
            if(((newA || newB || (i&127)==0) && clock.now()-start>=maxMs) || (newA && cacheA.count>=maxSignals)) { complete=false; break; }
            float av=newA?cacheA.put(a[i],validValue(factory.read(a[i]))):cacheA.get(a[i]);
            float bv=newB?cacheB.put(b[i],validValue(independent.read(b[i]))):cacheB.get(b[i]);
            ac[i]=av; bc[i]=bv;
            if(finite(av) && finite(bv)) { float delta=Math.abs(av-bv); sum+=delta; max=Math.max(max,delta); paired++; }
        }
        return new Result(ac,bc,paired,cacheA.count,sum,max,complete);
    }
    private static final class SignalCache {
        final int offset; final float[] values; final boolean[] seen; int count;
        SignalCache(short[] signals) {
            int low=Short.MAX_VALUE,high=Short.MIN_VALUE;
            for(short signal:signals) { low=Math.min(low,signal); high=Math.max(high,signal); }
            offset=low; values=new float[high-low+1]; seen=new boolean[values.length];
        }
        boolean has(short signal) { return seen[signal-offset]; }
        float get(short signal) { return values[signal-offset]; }
        float put(short signal,float value) { int i=signal-offset; seen[i]=true; values[i]=value; count++; return value; }
    }
    private static float validValue(Cb360PointTemperature.Result r) { return r!=null && r.reason==null && finite(r.value)?r.value:Float.NaN; }
    private static boolean finite(float value) { return !Float.isNaN(value) && !Float.isInfinite(value); }
}
