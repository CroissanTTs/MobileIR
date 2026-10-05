package com.zane.cb360;

import com.zane.cb360.protocol.HostCalibration;
import com.zane.cb360.protocol.SensorCalibrationState;
import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;

/** Calibration tables in this file are generated arithmetic ramps, not device data. */
public class IndependentTemperatureCoreTest {
    private static HostCalibration host() {
        HostCalibration h = new HostCalibration();
        h.ucFocusNum = 6; h.usCurveTemperatureNumber = 600;
        h.gFocusArray = new float[] {10, 20, 30, 40, 50, 60};
        return h;
    }
    private static SensorCalibrationState module() {
        SensorCalibrationState p = new SensorCalibrationState();
        p.fRealTimeFocusTemp = 25; p.fRealTimeShutterTemp = 20;
        p.fRealTimeLensTemp = 25;
        return p;
    }
    private static short[] curves() {
        short[] table = new short[7200];
        for (int fpa = 0; fpa < 6; fpa++) for (int d = 0; d < 2; d++)
            for (int i = 0; i < 600; i++) table[(fpa * 2 + d) * 600 + i] = (short) (1000 + i * (10 + fpa + d * 10));
        return table;
    }
    private static IndependentTemperatureCore core() {
        return new IndependentTemperatureCore(curves(), 6, host());
    }

    @Test public void strictlyGreaterCurveEntryPreservesTheTenthDegreeStaircase() {
        IndependentTemperatureCore.Evaluator e = core().frame(module());
        assertEquals(20.1f, e.value((short) 0), .00001f);
        assertEquals(20.15f, e.value((short) 11), .00001f);
        assertEquals(20.2f, e.value((short) 12), .00001f);
    }

    @Test public void switchesDistanceOnlyAboveThresholdAndAppliesSecondaryCoefficients() {
        SensorCalibrationState p = module(); p.fRealDistance = 1.2f;
        assertEquals(21.05f, core().frame(p).value((short) 110), .00001f);
        p.fRealDistance = Math.nextUp(1.2f);
        assertEquals(20.6f, core().frame(p).value((short) 110), .00001f);
        p.fRealDistance = 1; p.fNearKf2 = 2; p.fNearB2 = .5f;
        assertEquals(22.5f, core().frame(p).value((short) 110), .00001f);
    }

    @Test public void zeroReferenceBypassesCorrectionAndPositiveReferencesEnableIt() {
        SensorCalibrationState p = module(); p.fRealTimeLensTemp = 26;
        p.fCurrentLensTemp = 25;
        assertEquals(20.1f, core().frame(p).value((short) 0), .00001f);
        p.fLastFocusTemp = 25;
        assertEquals(25.95f, core().frame(p).value((short) 0), .00001f);
    }

    @Test public void immutableEvaluatorAndCoreOwnTheirCalibrationInputs() {
        HostCalibration h = host(); short[] c = curves(); SensorCalibrationState p = module();
        IndependentTemperatureCore core = new IndependentTemperatureCore(c, 6, h);
        IndependentTemperatureCore.Evaluator e = core.frame(p);
        c[0] = Short.MIN_VALUE; h.gFocusArray[1] = 59; h.gDistanceArray[0] = .01f;
        p.fRealTimeFocusTemp = 50; p.fRealTimeShutterTemp = 50; p.fNearKf = 2;
        assertEquals(20.1f, e.value((short) 0), .00001f);
        assertEquals(20.1f, core.frame(module()).value((short) 0), .00001f);
    }

    @Test public void outsideCurveAndFpaHaveExplicitStatusAndNaNAdapter() {
        SensorCalibrationState p = module();
        IndependentTemperatureCore.Result outside = core().frame(p).evaluate(Short.MAX_VALUE);
        assertFalse(outside.valid); assertEquals(IndependentTemperatureCore.OUTSIDE_CURVE, outside.status);
        assertEquals(60, outside.temperature, .00001f);
        assertTrue(Float.isNaN(core().frame(p).value(Short.MAX_VALUE)));
        p.fRealTimeFocusTemp = 9;
        IndependentTemperatureCore.Result fpa = core().frame(p).evaluate((short) 0);
        assertFalse(fpa.valid); assertEquals(IndependentTemperatureCore.OUTSIDE_FPA, fpa.status);
    }

    @Test public void signalCorrectionWrapIsInvalidEvenIfWrappedValueFallsInsideCurves() {
        SensorCalibrationState p = module();
        p.fCurrentLensTemp = 1; p.fLastFocusTemp = 25; p.fRealTimeLensTemp = 60;
        IndependentTemperatureCore.Result r = core().frame(p).evaluate((short) 30000);
        assertFalse(r.valid); assertTrue((r.status & IndependentTemperatureCore.SIGNAL_WRAP) != 0);
        assertTrue(Float.isNaN(core().frame(p).value((short) 30000)));
    }

    @Test public void rejectsSensorCorrectionBeforeFloatToIntCanClipInsteadOfWrap() {
        for (float focus : new float[] {30000000f, -30000000f, Float.MAX_VALUE}) {
            HostCalibration h = host();
            if (focus == 30000000f) h.gFocusArray = new float[] {1e7f, 2e7f, 3e7f, 4e7f, 5e7f, 6e7f};
            if (focus == -30000000f) h.gFocusArray = new float[] {-6e7f, -5e7f, -4e7f, -3e7f, -2e7f, -1e7f};
            IndependentTemperatureCore core = new IndependentTemperatureCore(curves(), 6, h);
            SensorCalibrationState p = module();
            p.fRealTimeFocusTemp = focus; p.fCurrentLensTemp = 25; p.fLastFocusTemp = 25;
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> core.frame(p));
            assertTrue(error.getMessage().contains("Signal correction"));
        }
    }

    @Test public void hugeFpaKnotsDoNotRequireSignalCorrectionWhenReferenceGateIsOff() {
        HostCalibration h = host(); h.gFocusArray = new float[] {1e7f, 2e7f, 3e7f, 4e7f, 5e7f, 6e7f};
        SensorCalibrationState p = module(); p.fRealTimeFocusTemp = 3e7f; p.fLastFocusTemp = 25;
        // Current lens reference is zero, so the existing observed gate bypasses
        // correction. Domain handling need not be broadened or globally altered.
        assertEquals(20.1f, new IndependentTemperatureCore(curves(), 6, h).frame(p).value((short) 0), .00001f);
    }

    @Test public void zeroWeightNeighborDoesNotConstrainExactKnotDomain() {
        SensorCalibrationState p = module(); p.fRealTimeFocusTemp = 60;
        // Upper curve at the exact knot contains -3000. The lower curve starts
        // at -2800, but its zero interpolation weight cannot invalidate this.
        assertTrue(core().frame(p).evaluate((short) -3000).valid);
        assertFalse(core().frame(p).evaluate((short) -3001).valid);
    }

    @Test public void acceptsOnlyTheRecordedInactiveKjFlags() {
        for (int flag : new int[] {0, 1000, 9000, 10000, 11000}) {
            SensorCalibrationState p = module(); p.bKjCalc = flag;
            assertEquals(20.1f, core().frame(p).value((short) 0), .00001f);
        }
        SensorCalibrationState p = module(); p.bKjCalc = 999;
        assertThrows(IllegalArgumentException.class, () -> core().frame(p));
    }

    @Test public void unsupportedModuleBranchesFailBeforeProducingTemperatures() throws Exception {
        for (String flag : new String[] {"bChangeRangeFlag", "bNucShutterFlag", "bOrdinaryShutter",
                "bShutterCorrection", "bEmissCorrection", "bTranssCorrection"}) {
            SensorCalibrationState p = module(); SensorCalibrationState.class.getField(flag).setInt(p, 1);
            assertThrows(flag, IllegalArgumentException.class, () -> core().frame(p));
        }
        for (String flag : new String[] {"bLensCorrection", "bDistanceCompensate", "ucMtVersion"}) {
            SensorCalibrationState p = module(); SensorCalibrationState.class.getField(flag).setInt(p, 0);
            assertThrows(flag, IllegalArgumentException.class, () -> core().frame(p));
        }
        for (String coefficient : new String[] {"fLowLensCorrK", "fHighLensCorrK", "fInitLowLensCorrK",
                "fInitHighLensCorrK", "fLowShutterCorrCoff", "fHighShutterCorrCoff",
                "fLowShutterCorrCoff1", "fLowShutterCorrCoff2", "fHighShutterCorrCoff1",
                "fHighShutterCorrCoff2", "fCoefA1", "fCoefB1", "fCoefC1", "fCoefA2", "fCoefB2", "fCoefC2"}) {
            SensorCalibrationState p = module(); SensorCalibrationState.class.getField(coefficient).setFloat(p, .1f);
            assertThrows(coefficient, IllegalArgumentException.class, () -> core().frame(p));
        }
    }

    @Test public void rejectsNonfiniteFieldsInvalidGainsAndUnsupportedAxes() throws Exception {
        for (Field field : SensorCalibrationState.class.getFields()) if (field.getType() == float.class) {
            SensorCalibrationState p = module(); field.setFloat(p, Float.NaN);
            assertThrows(field.getName(), IllegalArgumentException.class, () -> core().frame(p));
        }
        for (float value : new float[] {0, -1, Float.POSITIVE_INFINITY, Float.MAX_VALUE, Float.MIN_VALUE}) {
            SensorCalibrationState p = module(); p.fNearKf = value; p.fNearKf2 = value;
            assertThrows(IllegalArgumentException.class, () -> core().frame(p));
        }
        for (float shutter : new float[] {-1, 60}) {
            SensorCalibrationState p = module(); p.fRealTimeShutterTemp = shutter;
            assertThrows(IllegalArgumentException.class, () -> core().frame(p));
        }
        SensorCalibrationState p = module(); p.fMaxTemp = 59;
        assertThrows(IllegalArgumentException.class, () -> core().frame(p));
        assertThrows(IllegalArgumentException.class, () -> core().frame(null));
    }

    @Test public void rejectsMalformedCurvesKnotsLayoutAndHostRange() {
        short[] c = curves(); c[1] = c[0];
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(c, 6, host()));
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(new short[7199], 6, host()));
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 5, host()));
        HostCalibration h = host(); h.gFocusArray[1] = h.gFocusArray[0];
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h));
        HostCalibration h2 = host(); h2.gDistanceArray[0] = 0;
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h2));
        HostCalibration h3 = host(); h3.usCurveTemperatureNumber = 599;
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h3));
        HostCalibration h4 = host(); h4.fMinTemp = -20;
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h4));
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(null, 6, host()));
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, null));
    }

    @Test public void rejectsNonfiniteHostFieldsAndMalformedCalibrationArrays() throws Exception {
        for (Field field : HostCalibration.class.getFields()) if (field.getType() == float.class) {
            HostCalibration h = host(); field.setFloat(h, Float.POSITIVE_INFINITY);
            assertThrows(field.getName(), IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h));
        }
        for (float[] knots : new float[][] {null, new float[5], {10, 20, Float.NaN, 40, 50, 60},
                {10, 20, 30, 40, 50, 60, Float.NaN}, {10, 20, 30, 40, 50, Float.MAX_VALUE}}) {
            HostCalibration h = host(); h.gFocusArray = knots;
            assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h));
        }
        for (float[] distance : new float[][] {null, {}, {1, 2}, {Float.NaN}, {Float.POSITIVE_INFINITY}, {-1}}) {
            HostCalibration h = host(); h.gDistanceArray = distance;
            assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h));
        }
        HostCalibration h = host(); h.ucDistanceNum = 2;
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h));
        HostCalibration h2 = host(); h2.ucFocusNum = 5;
        assertThrows(IllegalArgumentException.class, () -> new IndependentTemperatureCore(curves(), 6, h2));
    }
}
