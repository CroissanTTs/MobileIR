package com.zane.cb360.protocol;

import java.util.Arrays;

/** Validated device calibration. Public arrays are compatibility snapshots; native callers use copy methods. */
public final class Calibration {
    public final short[] temperatures, k, curves;
    public final int count;
    private static final int K_VALUES_PER_PROFILE = 11040;
    private static final int CURVE_VALUES_PER_PROFILE = 1700;
    private final short[] validatedTemperatures, validatedK, validatedCurves;

    public Calibration(short[] temperatures, short[] k, short[] curves) {
        if (temperatures == null || k == null || curves == null) throw new IllegalArgumentException("校准数据缺失");
        count = checkedCount(temperatures.length);
        if (k.length != count * K_VALUES_PER_PROFILE || curves.length != count * CURVE_VALUES_PER_PROFILE) {
            throw new IllegalArgumentException("校准数据长度不符");
        }
        validatedTemperatures = temperatures.clone();
        validatedK = k.clone();
        validatedCurves = curves.clone();
        for (int i = 0; i < count; i++) {
            int temperature = validatedTemperatures[i];
            if (temperature < -5000 || temperature > 15000
                    || (i > 0 && temperature <= validatedTemperatures[i - 1])) {
                throw new IllegalArgumentException("校准温度表无效");
            }
            boolean allZero = true, allErased = true;
            int kStart = i * K_VALUES_PER_PROFILE;
            for (int j = kStart; j < kStart + K_VALUES_PER_PROFILE; j++) {
                allZero &= validatedK[j] == 0;
                allErased &= validatedK[j] == -1;
            }
            if (allZero || allErased) throw new IllegalArgumentException("K 参数为空白");
            int curveStart = i * CURVE_VALUES_PER_PROFILE;
            if (validatedCurves[curveStart] <= 0) throw new IllegalArgumentException("校准曲线必须为正值");
            // All four supplied MobIR sample curves are strictly increasing, without plateaus.
            for (int j = curveStart + 1; j < curveStart + CURVE_VALUES_PER_PROFILE; j++) {
                if (validatedCurves[j] <= validatedCurves[j - 1]) throw new IllegalArgumentException("设备测温曲线与当前算法不匹配；请导出诊断");
            }
        }
        this.temperatures = validatedTemperatures.clone();
        this.k = validatedK.clone();
        this.curves = validatedCurves.clone();
    }

    public static int checkedCount(int count) {
        if (count < 2 || count > 15) throw new IllegalArgumentException("校准档位数量必须为 2 至 15");
        return count;
    }

    public short[] kFor(int index) {
        if (index < 0 || index >= count) throw new IllegalArgumentException("K 档位超出范围");
        int offset = index * K_VALUES_PER_PROFILE;
        return Arrays.copyOfRange(validatedK, offset, offset + K_VALUES_PER_PROFILE);
    }

    public boolean covers(int centidegrees) {
        return centidegrees >= validatedTemperatures[0] && centidegrees <= validatedTemperatures[count - 1];
    }

    /** Returns a disposable copy of the validated FPA temperature table for native calculation. */
    public short[] temperatureTable() { return validatedTemperatures.clone(); }

    /** Returns a disposable copy of all validated curve profiles for native calculation. */
    public short[] curveTable() { return validatedCurves.clone(); }
}
