package com.zane.cb360;

import com.zane.cb360.protocol.SensorCalibrationState;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AutoCalibrationReferenceTest {
    @Test public void highRefreshesEarlyWhileDefaultAndLowRetainTheThirtySecondBoundary() {
        Cb360Reference reference=ready(); SensorCalibrationState p=parameters();
        assertFalse(reference.refreshDue(p,20199,AutoCalibrationLevel.HIGH));
        assertTrue(reference.refreshDue(p,20200,AutoCalibrationLevel.HIGH));
        for(AutoCalibrationLevel level:new AutoCalibrationLevel[]{AutoCalibrationLevel.DEFAULT,AutoCalibrationLevel.LOW}) {
            assertFalse(reference.refreshDue(p,20200,level));
            assertFalse(reference.refreshDue(p,30199,level));
            assertTrue(reference.refreshDue(p,30200,level));
        }
        assertEquals(Cb360ShutterCycle.Mode.REFERENCE_ONLY,reference.correctionMode(p,20200,false));
    }

    @Test public void lowCannotTurnAnExpiredOrDriftingReferenceIntoUsableTemperatureEvidence() {
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) {
            Cb360Reference reference=ready(); SensorCalibrationState p=parameters();
            assertTrue(reference.valid(p,30200));
            assertFalse(reference.valid(p,30201));
            assertFalse(reference.refreshDue(p,30201,level));
            p.fRealTimeFocusTemp+=1.5f;
            assertFalse(reference.valid(p,1000));
            assertTrue(reference.needsFullNuc(p,1000));
            assertFalse(reference.refreshDue(p,1000,level));
        }
    }

    @Test public void earlyRefreshNeverSubstitutesForMandatoryReferenceAndHardwareChecks() {
        SensorCalibrationState p=parameters();
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) {
            assertFalse(new Cb360Reference().refreshDue(p,25000,level));
            Cb360Reference reference=ready();
            assertFalse(reference.refreshDue(null,25000,level));
            assertFalse(reference.refreshDue(p,199,level));
            reference.beginCycle(Cb360ShutterCycle.Mode.REFERENCE_ONLY);
            reference.observe(p,true,1000); reference.observe(p,true,1200);
            assertFalse(reference.refreshDue(p,25000,level));
        }
    }

    private static Cb360Reference ready() {
        Cb360Reference reference=new Cb360Reference(); SensorCalibrationState p=parameters();
        reference.beginCycle(); reference.observe(p,true,0); reference.observe(p,true,200);
        reference.completeCycle(Cb360ShutterCycle.Mode.FULL_NUC);
        reference.observe(p,false,300); return reference;
    }
    private static SensorCalibrationState parameters() {
        SensorCalibrationState p=new SensorCalibrationState();
        p.fRealTimeShutterTemp=25; p.fRealTimeLensTemp=24; p.fRealTimeFocusTemp=23;
        return p;
    }
}
