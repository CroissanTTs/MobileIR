// SPDX-License-Identifier: MIT
package com.zane.cb360;

/** CB360 internal ADC transfer functions, returning centidegrees (not target temperature). */
public final class SensorTemperature {
    private SensorTemperature() { }
    public static int sensor(short adc) {
        double d=adc;
        return (int)(100*(-4.0235e-11*d*d*d+1.218402729e-6*d*d-0.018218076216914*d+127.361304901973));
    }
    public static int fpa(short adc) {
        return (int)(100*((338180000-adc*18181.804)/1000000));
    }
}
