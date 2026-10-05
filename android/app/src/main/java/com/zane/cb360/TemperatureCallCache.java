package com.zane.cb360;
import java.util.HashMap;
import java.util.Map;

/** Exact forward values for one immutable parameter context; never shared between frames. */
final class TemperatureCallCache implements Cb360PointTemperature.Evaluator {
    private final Cb360PointTemperature.Evaluator source;
    private final Map<Short,Float> values=new HashMap<>();
    TemperatureCallCache(Cb360PointTemperature.Evaluator source) { this.source=source; }
    @Override public float evaluate(short signal) {
        Float value=values.get(signal);
        if(value==null) { value=source.evaluate(signal); values.put(signal,value); }
        return value;
    }
}
