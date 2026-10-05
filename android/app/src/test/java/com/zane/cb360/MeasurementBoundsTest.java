package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class MeasurementBoundsTest {
    private static final int CENTER=45*120+60;
    private static final int[] SURROUND={37*120+60,53*120+60,45*120+68,45*120+52};
    private static short[] signals(int value) {
        short[] frame=new short[10800]; Arrays.fill(frame,(short)value); return frame;
    }
    private static Cb360PointTemperature.Result reading(float value) {
        return new Cb360PointTemperature.Result(value,null,value,value-1,value+1);
    }
    @Test public void surroundMeanIncludesDisplayEndpointsAndExcludesOutOfRangeSamples() {
        short[] frame=signals(35);
        frame[SURROUND[0]]=28; frame[SURROUND[1]]=40; frame[SURROUND[2]]=27; frame[SURROUND[3]]=41;
        ThermalTools.Summary summary=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,s->reading(s));
        assertEquals(2,summary.surroundValid); assertEquals(34,summary.surroundMean,0);
        assertEquals(34,summary.primaryValue,0); assertNull(summary.primaryReason);
        assertEquals(Cb360PointTemperature.Problem.NONE,summary.primaryProblem);
        assertEquals(41,summary.hot.value,0); assertEquals(27,summary.cold.value,0);
    }
    @Test public void partialMeanSkipsNonfiniteAndNativeRangeFailures() {
        short[] frame=signals(35); frame[SURROUND[0]]=1; frame[SURROUND[1]]=2; frame[SURROUND[2]]=3;
        ThermalTools.Summary summary=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,s->
                s==1?reading(Float.POSITIVE_INFINITY):s==2?new Cb360PointTemperature.Result(Float.NaN,"native high",46,0,0,Cb360PointTemperature.Problem.RANGE_HIGH):
                s==3?null:reading(s));
        assertEquals(1,summary.surroundValid); assertEquals(35,summary.primaryValue,0);
        assertNull(summary.primaryReason); assertEquals(Cb360PointTemperature.Problem.NONE,summary.primaryProblem);
    }
    @Test public void zeroEligibleSamplesHaveNoInventedAverage() {
        ThermalTools.Summary summary=ThermalTools.calculate(signals(27),CENTER,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,s->reading(s));
        assertEquals(0,summary.surroundValid); assertTrue(Float.isNaN(summary.primaryValue));
        assertNotNull(summary.primaryReason); assertTrue(summary.primaryReason.contains("0/4"));
    }
    @Test public void invalidCenterDoesNotChangeIndependentMeansAndExtrema() {
        short[] frame=signals(35); frame[CENTER]=50; frame[0]=28;
        ThermalTools.Summary summary=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,s->
                s==50?new Cb360PointTemperature.Result(Float.NaN,"native high",50,0,0,Cb360PointTemperature.Problem.RANGE_HIGH):reading(s));
        assertEquals(4,summary.surroundValid); assertEquals(35,summary.surroundMean,0);
        assertEquals(Cb360PointTemperature.Problem.RANGE_HIGH,summary.primaryProblem);
        assertEquals(Cb360PointTemperature.Problem.RANGE_HIGH,summary.hot.problem);
        assertEquals(28,summary.cold.value,0);
    }
    @Test public void humanSurfaceOnlyFiltersSurroundAverageAndKeepsFortyInclusive() {
        short[] frame=signals(28);
        frame[SURROUND[0]]=28; frame[SURROUND[1]]=30; frame[SURROUND[2]]=31; frame[SURROUND[3]]=40;
        ThermalTools.Summary body=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,
                TemperatureProfile.HUMAN_SURFACE,s->reading(s));
        assertEquals(2,body.surroundValid); assertEquals(35.5f,body.primaryValue,0);
        assertEquals(28,body.center.value,0); assertEquals(28,body.cold.value,0); assertEquals(40,body.hot.value,0);
        ThermalTools.Summary region=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.REGION,
                TemperatureProfile.HUMAN_SURFACE,s->reading(s));
        assertEquals(9,region.regionValid); assertEquals(28,region.primaryValue,0);
        ThermalTools.Summary empty=ThermalTools.calculate(signals(30),CENTER,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,
                TemperatureProfile.HUMAN_SURFACE,s->reading(s));
        assertEquals(0,empty.surroundValid); assertTrue(Float.isNaN(empty.primaryValue));
    }
    @Test public void independentValidSamplesOrDirectedRangeEvidenceCanQualifyAFrame() {
        short[] frame=signals(35); frame[CENTER]=1;
        ThermalTools.Summary mixed=ThermalTools.calculate(frame,CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,s->
                s==1?new Cb360PointTemperature.Result(Float.NaN,"signal",0,0,0,Cb360PointTemperature.Problem.SIGNAL):reading(s));
        assertTrue(mixed.hasMeasurementEvidence()); assertTrue(mixed.hasRecoverableProblem());
        for(Cb360PointTemperature.Problem p:Cb360PointTemperature.Problem.values()) {
            ThermalTools.Summary invalid=ThermalTools.calculate(signals(1),CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,s->
                    new Cb360PointTemperature.Result(Float.NaN,"invalid",Float.NaN,Float.NaN,Float.NaN,p));
            assertEquals(p==Cb360PointTemperature.Problem.RANGE_LOW || p==Cb360PointTemperature.Problem.RANGE_HIGH,
                    invalid.hasMeasurementEvidence());
        }
    }

    @Test public void regionNineUsesOnlyFiniteInRangePointsAndNeverUsesBodyThreshold() {
        short[] frame=signals(35);
        MeasurementRegion region=new MeasurementRegion(10,10,14,14);
        int[] positions={10*120+10,10*120+12,10*120+14,12*120+10,12*120+12,12*120+14,14*120+10,14*120+12,14*120+14};
        short[] values={28,40,29,27,41,1,2,3,4};
        for(int i=0;i<positions.length;i++) frame[positions[i]]=values[i];
        ThermalTools.Summary summary=ThermalTools.calculate(frame,region.centerPoint(),region,ThermalTool.REGION,
                TemperatureProfile.HUMAN_SURFACE,s->s<=4?reading(Float.NaN):reading(s));
        assertEquals(3,summary.regionValid); assertEquals(97f/3,summary.regionMean,.00001f);
        assertEquals(97f/3,summary.primaryValue,.00001f); assertNull(summary.primaryReason);
        assertEquals(41,summary.hot.value,0); assertEquals(Cb360PointTemperature.Problem.NONFINITE,summary.cold.problem);
        for(int position:positions) frame[position]=27;
        ThermalTools.Summary empty=ThermalTools.calculate(frame,region.centerPoint(),region,ThermalTool.REGION,s->reading(s));
        assertEquals(0,empty.regionValid); assertTrue(Float.isNaN(empty.primaryValue));
        assertTrue(empty.primaryReason.contains("0/9"));
    }

}
