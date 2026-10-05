package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class TemperatureReadoutTest {
    @Test public void individualBoundsAreInclusiveAndComparedBeforeRounding() {
        assertEquals("28.0℃",TemperatureReadout.format(28,Cb360PointTemperature.Problem.NONE,true));
        assertEquals("40.0℃",TemperatureReadout.format(40,Cb360PointTemperature.Problem.NONE,true));
        assertEquals("<28℃",TemperatureReadout.format(27.99f,Cb360PointTemperature.Problem.NONE,true));
        assertEquals(">40℃",TemperatureReadout.format(40.01f,Cb360PointTemperature.Problem.NONE,true));
        assertEquals("35.6℃",TemperatureReadout.format(35.6f,Cb360PointTemperature.Problem.NONE,true));
    }
    @Test public void nativeDirectedRangeProblemsKeepTheirBoundWithoutInventingATemperature() {
        assertEquals("<28℃",TemperatureReadout.format(Float.NaN,Cb360PointTemperature.Problem.RANGE_LOW,true));
        assertEquals(">40℃",TemperatureReadout.format(Float.NaN,Cb360PointTemperature.Problem.RANGE_HIGH,true));
        assertEquals(">40℃",TemperatureReadout.format(35,Cb360PointTemperature.Problem.RANGE_HIGH,true));
        assertEquals("—",TemperatureReadout.format(35,Cb360PointTemperature.Problem.REFERENCE,true));
        assertEquals("—",TemperatureReadout.format(35,null,true));
        assertEquals("—",TemperatureReadout.format(Float.NaN,Cb360PointTemperature.Problem.RANGE,true));
        for(float value:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY})
            assertEquals("—",TemperatureReadout.format(value,Cb360PointTemperature.Problem.NONE,true));
    }
    @Test public void unavailableGlobalStateSuppressesNumericAndBoundReadouts() {
        for(Cb360PointTemperature.Problem problem:Cb360PointTemperature.Problem.values())
            assertEquals("—",TemperatureReadout.format(35,problem,false));
        assertEquals("—",TemperatureReadout.average(35,4,false));
        assertEquals("—",TemperatureReadout.primary(null));
    }
    @Test public void averageRequiresRealEligibleSamplesAndAValidMean() {
        assertEquals("35.0℃",TemperatureReadout.average(35,1,true));
        assertEquals("—",TemperatureReadout.average(35,0,true));
        assertEquals("—",TemperatureReadout.average(41,4,true));
        assertEquals("—",TemperatureReadout.average(Float.NaN,4,true));
    }
    @Test public void sampleReasonOverridesFiniteValueAndMissingSamplesAreUnavailable() {
        ThermalTools.Summary summary=ThermalTools.calculate(new short[10800],5460,MeasurementRegion.DEFAULT,ThermalTool.CENTER,
                s->new Cb360PointTemperature.Result(35,"invalid",35,34,36));
        assertEquals("—",TemperatureReadout.format(summary.center,true));
        assertEquals("—",TemperatureReadout.format(null,true));
    }
    @Test public void unavailableCenterKeepsOtherReadoutsAfterGlobalRecovery() {
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
        short[] y16=new short[10800]; y16[5460]=1;
        ThermalTools.Summary summary=ThermalTools.calculate(y16,5460,MeasurementRegion.DEFAULT,ThermalTool.CENTER,s->
                s==1?new Cb360PointTemperature.Result(Float.NaN,"high",46,0,0,Cb360PointTemperature.Problem.RANGE_HIGH):
                new Cb360PointTemperature.Result(35,null,35,34,36));
        AutoCapturePolicy policy=new AutoCapturePolicy();
        AutoCapturePolicy.Snapshot state=null;
        for(int i=0;i<=10;i++) state=policy.update(i*100,settings.generation,true,true,false,false,
                summary.primaryProblem,summary.hasMeasurementEvidence(),false);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],Float.NaN,"high",1000,60,45,true,"{}",true,null,settings,summary,0,state);
        assertTrue(frame.canShowMeasurements()); assertFalse(frame.canShowTemperature());
        assertEquals(">40℃",TemperatureReadout.primary(frame));
        assertEquals("35.0℃",TemperatureReadout.average(summary.surroundMean,summary.surroundValid,frame.canShowMeasurements()));
        assertEquals("35.0℃",TemperatureReadout.format(summary.cold,frame.canShowMeasurements()));
        AutoCapturePolicy.Snapshot waiting=policy.update(1100,settings.generation,false,true,false,false,Cb360PointTemperature.Problem.REFERENCE,false,false);
        ThermalProcessor.Frame unready=new ThermalProcessor.Frame(new int[10800],35,null,1100,60,45,true,"{}",true,null,settings,summary,0,waiting);
        assertFalse(unready.canShowMeasurements()); assertEquals("—",TemperatureReadout.primary(unready));
    }
    @Test public void correctedDataAndObservationPermissionRemainGlobalRequirements() {
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
        ThermalProcessor.Frame raw=new ThermalProcessor.Frame(new int[10800],35,null,1000,60,45,false,"{}",true,null,settings);
        assertFalse(raw.canShowMeasurements()); assertEquals("—",TemperatureReadout.primary(raw));
        ThermalProcessor.Frame observation=new ThermalProcessor.Frame(new int[10800],35,null,1000,60,45,true,"{}",true,null,
                settings.withObservation(true,false,1));
        assertFalse(observation.canShowMeasurements()); assertEquals("—",TemperatureReadout.primary(observation));
    }

}
