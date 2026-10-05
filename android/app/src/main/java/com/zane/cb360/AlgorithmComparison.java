package com.zane.cb360;

/** One atomic pair: independent output and actual forward-temperature differences from the same capture. */
public final class AlgorithmComparison {
    public final ThermalProcessor.Frame independent;
    public final ComparisonMeasurements.Result measurements;
    public final String reason;
    public final long processingMs;
    public AlgorithmComparison(ThermalProcessor.Frame independent,ComparisonMeasurements.Result measurements,String reason,long processingMs) {
        this.independent=independent; this.measurements=measurements; this.reason=reason; this.processingMs=processingMs;
    }
    public float delta(ThermalProcessor.Frame factory) {
        return factory!=null && independent!=null && factory.time==independent.time && factory.canShowMeasurements()
                && independent.canShowMeasurements() && factory.reason==null && independent.reason==null?
                independent.temperature-factory.temperature:Float.NaN;
    }
}
