package com.zane.cb360;

/**
 * Exact forward temperatures for one immutable independent frame context.
 * Measurements and display share this cache; construct a new map per frame.
 * No inverse, interpolation, endpoint substitution, or previous-frame values.
 */
final class IndependentTemperatureMap implements Cb360PointTemperature.Evaluator {
    private final TemperatureCallCache cache;
    IndependentTemperatureMap(Cb360PointTemperature.Evaluator evaluator) {
        if(evaluator==null) throw new IllegalArgumentException("独立温度正算入口缺失");
        cache=new TemperatureCallCache(evaluator);
    }
    @Override public float evaluate(short signal) {
        float value=cache.evaluate(signal);
        return Float.isNaN(value) || Float.isInfinite(value)?Float.NaN:value;
    }
    float[] temperatures(short[] corrected,short avgB) {
        if(corrected==null || corrected.length!=10800)
            throw new IllegalArgumentException("独立温度显示帧必须为 120×90");
        float[] output=new float[corrected.length];
        for(int i=0;i<corrected.length;i++) {
            int relative=corrected[i]-avgB;
            output[i]=relative<Short.MIN_VALUE || relative>Short.MAX_VALUE?
                    Float.NaN:evaluate((short)relative);
        }
        return output;
    }
}
