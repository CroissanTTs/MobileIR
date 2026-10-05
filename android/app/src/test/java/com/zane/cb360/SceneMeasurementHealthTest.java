package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class SceneMeasurementHealthTest {
    private Cb360PointTemperature.Result result(Cb360PointTemperature.Problem problem) {
        return new Cb360PointTemperature.Result(problem==Cb360PointTemperature.Problem.NONE?25:Float.NaN,
                problem==Cb360PointTemperature.Problem.NONE?null:"invalid",25,24,26,problem);
    }
    @Test public void oneBadSpotDoesNotTriggerSceneCorrection() {
        short[] y16=new short[10800]; y16[15*120+20]=1;
        SceneMeasurementHealth.Report report=SceneMeasurementHealth.check(y16,s->result(s==1?Cb360PointTemperature.Problem.SATURATED:Cb360PointTemperature.Problem.NONE));
        assertEquals(1,report.recoverableFaults); assertEquals(8,report.valid);
        assertFalse(report.widespreadSensorFault());
    }
    @Test public void actualRangeFailuresNeverBecomeRecoverableSensorFaults() {
        SceneMeasurementHealth.Report report=SceneMeasurementHealth.check(new short[10800],s->result(Cb360PointTemperature.Problem.RANGE));
        assertEquals(9,report.outOfRange); assertEquals(0,report.recoverableFaults);
        assertFalse(report.widespreadSensorFault());
    }
    @Test public void majorityOfIndependentGridLocationsRequired() {
        short[] y16=new short[10800]; int n=0;
        for(int y:new int[]{15,45,75}) for(int x:new int[]{20,60,100}) y16[y*120+x]=(short)(n++<5?1:0);
        SceneMeasurementHealth.Report report=SceneMeasurementHealth.check(y16,s->result(s==1?Cb360PointTemperature.Problem.NONFINITE:Cb360PointTemperature.Problem.NONE));
        assertEquals(9,report.probes); assertEquals(5,report.recoverableFaults); assertTrue(report.widespreadSensorFault());
    }
    @Test public void unknownReferenceAndNullResultsCannotRequestSensorRepair() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{Cb360PointTemperature.Problem.UNKNOWN,Cb360PointTemperature.Problem.REFERENCE,Cb360PointTemperature.Problem.SHUTTER})
            assertFalse(SceneMeasurementHealth.check(new short[10800],s->result(problem)).widespreadSensorFault());
        assertFalse(SceneMeasurementHealth.check(new short[10800],s->null).widespreadSensorFault());
    }
    @Test public void nativeLowAndHighScenesCountAsRangeWithoutBecomingSensorRepairEvidence() {
        for(float value:new float[]{0f,46f}) {
            SceneMeasurementHealth.Report report=SceneMeasurementHealth.check(new short[10800],
                    s->Cb360PointTemperature.calculate(s,(short)0,true,false,64,p->value));
            assertEquals(9,report.outOfRange); assertEquals(0,report.valid);
            assertEquals(0,report.recoverableFaults); assertFalse(report.widespreadSensorFault());
        }
    }
    @Test public void mixedRangeTypesRemainSeparateFromRecoverableFaultCount() {
        short[] y16=new short[10800]; int n=0;
        for(int y:new int[]{15,45,75}) for(int x:new int[]{20,60,100}) y16[y*120+x]=(short)n++;
        Cb360PointTemperature.Problem[] problems={Cb360PointTemperature.Problem.RANGE,
                Cb360PointTemperature.Problem.RANGE_LOW,Cb360PointTemperature.Problem.RANGE_HIGH,
                Cb360PointTemperature.Problem.SATURATED,Cb360PointTemperature.Problem.NONFINITE,
                Cb360PointTemperature.Problem.SIGNAL,Cb360PointTemperature.Problem.NONE,
                Cb360PointTemperature.Problem.REFERENCE,Cb360PointTemperature.Problem.UNKNOWN};
        SceneMeasurementHealth.Report report=SceneMeasurementHealth.check(y16,s->result(problems[s]));
        assertEquals(3,report.outOfRange); assertEquals(3,report.recoverableFaults); assertEquals(1,report.valid);
        assertFalse(report.widespreadSensorFault());
        for(Cb360PointTemperature.Problem problem:problems) {
            assertEquals(problem==Cb360PointTemperature.Problem.RANGE || problem==Cb360PointTemperature.Problem.RANGE_LOW
                    || problem==Cb360PointTemperature.Problem.RANGE_HIGH,Cb360PointTemperature.isOutOfRange(problem));
        }
        assertFalse(Cb360PointTemperature.isOutOfRange(null));
    }
}
