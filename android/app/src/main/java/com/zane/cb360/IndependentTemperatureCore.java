// SPDX-License-Identifier: MIT
package com.zane.cb360;

import com.zane.cb360.protocol.HostCalibration;
import com.zane.cb360.protocol.SensorCalibrationState;

/**
 * Java port of the project-authored frozen 2026-10-05 Celsius candidate.
 * This version additionally grants MIT; earlier GPL grants remain valid.
 * Provenance and reference attribution: docs/PROVENANCE.md.
 * Developed using blackbox evidence and public method review, not strict clean room.
 * No vendor executable, JNI result, or recorded temperatures enter this runtime.
 *
 * The deliberately narrow supported layout is six FPA contexts, two distance
 * curves per context, and 600 strictly increasing signed samples over 0..60 C.
 * Sensor-state coefficients are estimates; a valid result means calibrated
 * domain coverage, not absolute thermometry accuracy or exact native parity.
 */
public final class IndependentTemperatureCore {
    public static final int OUTSIDE_CURVE = 1, OUTSIDE_FPA = 2, SIGNAL_WRAP = 4;
    private static final int FPA_COUNT = 6, DISTANCES = 2, CURVE_LENGTH = 600;
    private static final float LENS_SIGNAL_PER_C = 679.6f, FPA_SIGNAL_PER_C = 74.2f;
    private final short[][] curves;
    private final float[] knots;
    private final float distanceThreshold;

    public static final class Result {
        /** Endpoint saturation is retained for diagnostics when valid is false. */
        public final float temperature;
        public final boolean valid;
        public final int status;
        private Result(float temperature, int status) {
            this.temperature = temperature; this.status = status; valid = status == 0;
        }
    }

    /** count is the FPA profile count, not the number of shorts or curves. */
    public IndependentTemperatureCore(short[] flatCurves, int count, HostCalibration host) {
        if (host == null) throw new IllegalArgumentException("Host calibration parameters are missing");
        if (count != FPA_COUNT || host.ucFocusNum != FPA_COUNT || host.ucDistanceNum != 1
                || host.usCurveTemperatureNumber != CURVE_LENGTH)
            throw new IllegalArgumentException("Only the captured 6 FPA / 2 distance / 600 point layout is validated");
        finite(host.fMinTemp, host.fMaxTemp, host.fEmissivity, host.fReflectTemp, host.fTransmittance);
        if (host.fMinTemp != 0 || host.fMaxTemp != 60)
            throw new IllegalArgumentException("Only the observed 0..60 Celsius axis is validated");
        if (flatCurves == null || flatCurves.length != FPA_COUNT * DISTANCES * CURVE_LENGTH)
            throw new IllegalArgumentException("Curves require 7200 signed-short calibration samples");
        if (host.gFocusArray == null || host.gFocusArray.length < FPA_COUNT)
            throw new IllegalArgumentException("Host focus array requires six finite knots");
        finite(host.gFocusArray);
        knots = new float[FPA_COUNT];
        for (int i = 0; i < FPA_COUNT; i++) {
            float knot = host.gFocusArray[i];
            if (Math.abs(knot) > Float.MAX_VALUE / 4 || (i > 0 && knot <= knots[i - 1]))
                throw new IllegalArgumentException("FPA knots must be strictly increasing supported float32 values");
            knots[i] = knot;
        }
        if (host.gDistanceArray == null || host.gDistanceArray.length != 1
                || !Float.isFinite(host.gDistanceArray[0]) || host.gDistanceArray[0] <= 0)
            throw new IllegalArgumentException("Host distance array requires one finite positive threshold");
        distanceThreshold = host.gDistanceArray[0];
        curves = new short[FPA_COUNT * DISTANCES][CURVE_LENGTH];
        for (int curve = 0; curve < curves.length; curve++) {
            System.arraycopy(flatCurves, curve * CURVE_LENGTH, curves[curve], 0, CURVE_LENGTH);
            for (int i = 1; i < CURVE_LENGTH; i++) if (curves[curve][i] <= curves[curve][i - 1])
                throw new IllegalArgumentException("Calibration curves must be strictly increasing");
        }
    }

    /** Validates and snapshots every parameter used by one immutable evaluator. */
    public Evaluator frame(SensorCalibrationState p) {
        validate(p);
        float focus = p.fRealTimeFocusTemp;
        int upper = 1;
        // searchsorted(side=right), clamped to a neighboring pair at endpoints.
        while (upper < FPA_COUNT - 1 && focus >= knots[upper]) upper++;
        int lower = upper - 1;
        float weight = (focus - knots[lower]) / (knots[upper] - knots[lower]);
        weight = Math.max(0f, Math.min(1f, weight));
        boolean outsideFpa = focus < knots[0] || focus > knots[FPA_COUNT - 1];
        boolean far = p.fRealDistance > distanceThreshold;
        float gain = far ? p.fFarKf * p.fFarKf2 : p.fNearKf * p.fNearKf2;
        float offset = far ? p.fFarB + p.fFarB2 : p.fNearB + p.fNearB2;
        int shutterIndex = Math.max(0, Math.min(CURVE_LENGTH - 1, (int) (p.fRealTimeShutterTemp * 10f)));
        boolean correctSignal = p.fCurrentLensTemp != 0 && p.fLastFocusTemp != 0;
        float correction = 0;
        if (correctSignal) {
            float lensDelta = p.fRealTimeLensTemp - p.fCurrentLensTemp;
            float focusDelta = focus - p.fLastFocusTemp;
            correction = LENS_SIGNAL_PER_C * lensDelta + FPA_SIGNAL_PER_C * focusDelta + .5f;
            // Float-to-int conversion saturates before the subsequent short
            // cast. Reject unvalidated magnitudes rather than inventing an
            // integer-width extension of the candidate's signal arithmetic.
            // The full signed-short margin also avoids float32 rounding at
            // Integer.MAX_VALUE when a per-pixel signal is added below.
            if (!Float.isFinite(correction)
                    || Math.abs((double) correction) + 32768.0 > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Signal correction exceeds supported signed-int conversion");
        }
        return new Evaluator(curves[lower * DISTANCES + (far ? 1 : 0)],
                curves[upper * DISTANCES + (far ? 1 : 0)], lower, upper, weight,
                outsideFpa, far, gain, offset, shutterIndex, correctSignal, correction);
    }

    /** The full ABI is checked once per frame, not once per pixel. */
    private static void validate(SensorCalibrationState p) {
        if (p == null) throw new IllegalArgumentException("Module calibration parameters are missing");
        finite(p.fCoefA1, p.fCoefA2, p.fCoefB1, p.fCoefB2, p.fCoefC1, p.fCoefC2,
                p.fCurrentLensTemp, p.fCurrentShutterTemp, p.fHighLensCorrK,
                p.fHighShutterCorrCoff, p.fHighShutterCorrCoff1, p.fHighShutterCorrCoff2,
                p.fInitHighLensCorrK, p.fInitLowLensCorrK, p.fLastFocusTemp,
                p.fLastLensTemp, p.fLastShutterTemp, p.fLowLensCorrK,
                p.fLowShutterCorrCoff, p.fLowShutterCorrCoff1, p.fLowShutterCorrCoff2,
                p.fOrinalShutterTemp, p.fRealTimeFocusTemp, p.fRealTimeLensTemp,
                p.fRealTimeShutterTemp, p.fNearKf, p.fNearB, p.fFarKf, p.fFarB,
                p.fNearKf2, p.fNearB2, p.fFarKf2, p.fFarB2, p.fRealDistance,
                p.fEmissivity, p.fTransmittance, p.fReflectivity, p.fMinTemp, p.fMaxTemp);
        if (p.fMinTemp != 0 || p.fMaxTemp != 60)
            throw new IllegalArgumentException("Only the observed 0..60 Celsius axis is validated");
        if (p.bDistanceCompensate != 1 || p.bLensCorrection != 1 || p.ucMtVersion != 1
                || p.bEmissCorrection != 0 || p.bTranssCorrection != 0 || p.bShutterCorrection != 0
                || p.bOrdinaryShutter != 0 || p.bNucShutterFlag != 0 || p.bChangeRangeFlag != 0)
            throw new IllegalArgumentException("Module correction flags select an unvalidated branch");
        if (p.bKjCalc != 0 && p.bKjCalc != 1000 && p.bKjCalc != 9000 && p.bKjCalc != 10000 && p.bKjCalc != 11000)
            throw new IllegalArgumentException("bKjCalc is outside the tested inactive values");
        referenceTemperature(p.fRealTimeLensTemp); referenceTemperature(p.fCurrentLensTemp);
        referenceTemperature(p.fLastFocusTemp);
        if (p.fRealTimeShutterTemp < 0 || p.fRealTimeShutterTemp >= 60)
            throw new IllegalArgumentException("Shutter baseline must lie inside the 0..60 axis");
        if (p.fLowLensCorrK != 0 || p.fHighLensCorrK != 0 || p.fInitLowLensCorrK != 0 || p.fInitHighLensCorrK != 0
                || p.fLowShutterCorrCoff != 0 || p.fHighShutterCorrCoff != 0
                || p.fLowShutterCorrCoff1 != 0 || p.fLowShutterCorrCoff2 != 0
                || p.fHighShutterCorrCoff1 != 0 || p.fHighShutterCorrCoff2 != 0
                || p.fCoefA1 != 0 || p.fCoefB1 != 0 || p.fCoefC1 != 0
                || p.fCoefA2 != 0 || p.fCoefB2 != 0 || p.fCoefC2 != 0)
            throw new IllegalArgumentException("Nonzero lens/shutter/polynomial coefficients are not validated");
        distanceCoefficients(p.fNearKf, p.fNearKf2, p.fNearB, p.fNearB2);
        distanceCoefficients(p.fFarKf, p.fFarKf2, p.fFarB, p.fFarB2);
    }

    private static void finite(float... values) {
        for (float value : values) if (!Float.isFinite(value))
            throw new IllegalArgumentException("Calibration parameters must be finite float32 values");
    }

    private static void referenceTemperature(float value) {
        if (value < 0 || value > 60)
            throw new IllegalArgumentException("Lens/FPA reference temperature leaves the tested 0..60 range");
    }

    private static void distanceCoefficients(float first, float second, float b, float b2) {
        float gain = first * second;
        double gain64 = (double) first * second, offset64 = (double) b + b2;
        if (first <= 0 || second <= 0 || !Float.isFinite(gain) || gain <= 0
                || gain64 > (double) Float.MAX_VALUE / 65536 || Math.abs(offset64) > (double) Float.MAX_VALUE / 2)
            throw new IllegalArgumentException("Distance coefficients exceed supported positive float32 arithmetic");
    }

    public static final class Evaluator {
        public final int lowerFpaIndex, upperFpaIndex;
        public final float fpaWeight, signalCorrection;
        public final boolean farDistance;
        private final short[] lowerCurve, upperCurve;
        private final float gain, offset, lowerBaseline, upperBaseline;
        private final boolean outsideFpa, correctSignal;

        private Evaluator(short[] lowerCurve, short[] upperCurve, int lower, int upper,
                float weight, boolean outsideFpa, boolean far, float gain, float offset,
                int shutterIndex, boolean correctSignal, float correction) {
            this.lowerCurve = lowerCurve; this.upperCurve = upperCurve;
            lowerFpaIndex = lower; upperFpaIndex = upper; fpaWeight = weight;
            this.outsideFpa = outsideFpa; farDistance = far; this.gain = gain; this.offset = offset;
            lowerBaseline = lowerCurve[shutterIndex]; upperBaseline = upperCurve[shutterIndex];
            this.correctSignal = correctSignal; signalCorrection = correction;
        }

        public Result evaluate(short signal) {
            long packed = packed(signal);
            return new Result(Float.intBitsToFloat((int) (packed >>> 32)), (int) packed);
        }

        /** Allocation-free display/measurement adapter; invalid domain is unknown. */
        public float value(short signal) {
            long packed = packed(signal);
            return (int) packed == 0 ? Float.intBitsToFloat((int) (packed >>> 32)) : Float.NaN;
        }

        private long packed(short signal) {
            int status = outsideFpa ? OUTSIDE_FPA : 0;
            float value = signal;
            if (correctSignal) {
                // The candidate's pre-inversion sensor-state approximation has
                // explicit signed-short wrap detection; wrap never becomes valid.
                int corrected = (int) (value + signalCorrection);
                if (corrected < Short.MIN_VALUE || corrected > Short.MAX_VALUE) status |= SIGNAL_WRAP;
                value = (short) corrected;
            }
            float lowerQuery = value * gain + lowerBaseline;
            float upperQuery = value * gain + upperBaseline;
            boolean lowerInside = lowerQuery >= lowerCurve[0] && lowerQuery <= lowerCurve[CURVE_LENGTH - 1];
            boolean upperInside = upperQuery >= upperCurve[0] && upperQuery <= upperCurve[CURVE_LENGTH - 1];
            if (!(lowerInside || fpaWeight == 1) || !(upperInside || fpaWeight == 0)) status |= OUTSIDE_CURVE;
            float lowerTemperature = upperBound(lowerCurve, lowerQuery) / 10f + offset;
            float upperTemperature = upperBound(upperCurve, upperQuery) / 10f + offset;
            float temperature = lowerTemperature * (1f - fpaWeight) + upperTemperature * fpaWeight;
            return ((long) Float.floatToIntBits(temperature) << 32) | status;
        }

        private static int upperBound(short[] curve, float query) {
            int lower = 0, upper = CURVE_LENGTH;
            while (lower < upper) {
                int middle = (lower + upper) >>> 1;
                if (curve[middle] <= query) lower = middle + 1; else upper = middle;
            }
            return lower;
        }
    }
}
