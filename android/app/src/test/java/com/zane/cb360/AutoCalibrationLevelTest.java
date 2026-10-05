package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AutoCalibrationLevelTest {
    @Test public void storedSelectionRoundTripsAndUnknownValuesReturnToDefault() {
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values())
            assertSame(level,AutoCalibrationLevel.fromPreference(level.name()));
        for(String value:new String[]{null,"","high","removed-level","高频"})
            assertSame(AutoCalibrationLevel.DEFAULT,AutoCalibrationLevel.fromPreference(value));
        assertEquals("高频",AutoCalibrationLevel.HIGH.label);
        assertEquals("默认",AutoCalibrationLevel.DEFAULT.label);
        assertEquals("低频",AutoCalibrationLevel.LOW.label);
    }

    @Test public void highDefaultAndLowRequireDifferentPersistentFaults() {
        assertFirstRequestAt(AutoCalibrationLevel.HIGH,1000);
        assertFirstRequestAt(AutoCalibrationLevel.DEFAULT,2000);
        assertFirstRequestAt(AutoCalibrationLevel.LOW,5000);
    }

    @Test public void highStillRequiresFiveFreshFramesAndDuplicateTimesDoNotCount() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); policy.setLevel(AutoCalibrationLevel.HIGH);
        fault(policy,0);
        for(int i=0;i<10;i++) assertFalse(fault(policy,0).requestCorrection);
        assertFalse(fault(policy,1000).requestCorrection);
        assertFalse(fault(policy,1001).requestCorrection);
        assertFalse(fault(policy,1002).requestCorrection);
        assertTrue(fault(policy,1003).requestCorrection);
    }

    @Test public void changingLevelCancelsPendingAnomalyButPreservesRetryBudgetAndQuietInterval() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        assertSame(AutoCalibrationLevel.DEFAULT,policy.level());
        faults(policy,0,2000); policy.correctionStarted(2000,true);
        assertTrue(faults(policy,2250,12000).requestCorrection); policy.correctionStarted(12000,true);
        assertEquals(2,policy.snapshot().attempts);
        policy.setLevel(AutoCalibrationLevel.HIGH);
        assertEquals(2,policy.snapshot().attempts);
        assertFalse(policy.correctionAllowed(41999));
        assertTrue(faults(policy,12250,42000).requestCorrection);
        policy.setLevel(AutoCalibrationLevel.LOW);
        assertFalse(policy.snapshot().requestCorrection);
        assertNull(policy.snapshot().correctionReason);
        assertEquals(2,policy.snapshot().attempts);
        assertFalse(faults(policy,42250,47000).requestCorrection);
        assertTrue(fault(policy,47250).requestCorrection);
        policy.correctionStarted(47250,true);
        policy.setLevel(AutoCalibrationLevel.HIGH);
        assertEquals(3,policy.snapshot().attempts);
        assertFalse(policy.correctionAllowed(107249));
        assertTrue(policy.correctionAllowed(107250));
        assertFalse(faults(policy,47500,120000).requestCorrection);
    }

    @Test public void selectingCurrentLevelDoesNotRepeatedlyEraseAnomalyEvidence() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        for(long now=0;now<=2000;now+=250) {
            policy.setLevel(AutoCalibrationLevel.DEFAULT);
            assertEquals(now==2000,fault(policy,now).requestCorrection);
        }
    }

    @Test public void changingLevelDoesNotHideValidMeasurementsOrRelaxRecovery() {
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) {
            AutoCapturePolicy policy=new AutoCapturePolicy(); policy.setLevel(level);
            for(long now=0;now<1000;now+=250)
                assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,now).mode);
            assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,1000).mode);
            for(AutoCalibrationLevel next:AutoCalibrationLevel.values()) {
                policy.setLevel(next);
                assertEquals(AutoCapturePolicy.Mode.MEASURING,policy.snapshot().mode);
            }
        }
    }

    @Test public void allLevelsKeepReferenceAndHardwareGatesAndManualQuietInterval() {
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) {
            AutoCapturePolicy policy=new AutoCapturePolicy(); policy.setLevel(level);
            for(long now=0;now<=6000;now+=250) {
                AutoCapturePolicy.Snapshot unavailable=policy.update(now,0,false,true,false,false,
                        Cb360PointTemperature.Problem.REFERENCE,false,true);
                assertEquals(AutoCapturePolicy.Mode.RECOVERING,unavailable.mode);
                assertFalse(unavailable.requestCorrection);
            }
            policy.correctionStarted(6000,false);
            assertFalse(policy.correctionAllowed(15999));
            assertTrue(policy.correctionAllowed(16000));
            assertEquals(0,policy.snapshot().attempts);
        }
    }

    @Test public void resetPreservesSelectionButNewSessionRestoresRetryAllowance() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); policy.setLevel(AutoCalibrationLevel.LOW);
        faults(policy,0,5000); policy.correctionStarted(5000,true); policy.reset();
        assertSame(AutoCalibrationLevel.LOW,policy.level());
        assertEquals(0,policy.snapshot().attempts); assertTrue(policy.correctionAllowed(0));
        assertThrows(IllegalArgumentException.class,()->policy.setLevel(null));
    }

    private static void assertFirstRequestAt(AutoCalibrationLevel level,long firstAt) {
        AutoCapturePolicy policy=new AutoCapturePolicy(); policy.setLevel(level);
        for(long now=0;now<firstAt;now+=250) assertFalse(level+" at "+now,fault(policy,now).requestCorrection);
        assertTrue(level+" at "+firstAt,fault(policy,firstAt).requestCorrection);
    }
    private static AutoCapturePolicy.Snapshot fault(AutoCapturePolicy policy,long now) {
        return policy.update(now,0,true,true,false,false,Cb360PointTemperature.Problem.SATURATED,false,true);
    }
    private static AutoCapturePolicy.Snapshot faults(AutoCapturePolicy policy,long start,long end) {
        AutoCapturePolicy.Snapshot result=null;
        for(long now=start;now<=end;now+=250) result=fault(policy,now);
        return result;
    }
    private static AutoCapturePolicy.Snapshot valid(AutoCapturePolicy policy,long now) {
        return policy.update(now,0,true,true,false,false,Cb360PointTemperature.Problem.NONE,true,false);
    }
}
