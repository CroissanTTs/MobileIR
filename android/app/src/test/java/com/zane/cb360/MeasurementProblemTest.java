package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class MeasurementProblemTest {
    private Cb360PointTemperature.Result result(short signal) {
        return signal==1?new Cb360PointTemperature.Result(Float.NaN,"range",46,Float.NaN,Float.NaN,Cb360PointTemperature.Problem.RANGE):
                new Cb360PointTemperature.Result(25,null,25,24,26);
    }
    @Test public void averageRetainsTheCauseOfUnavailableMeasurement() {
        short[] y16=new short[10800]; y16[(45-8)*120+60]=1;
        ThermalTools.Summary summary=ThermalTools.calculate(y16,45*120+60,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,this::result);
        assertEquals(Cb360PointTemperature.Problem.RANGE,summary.primaryProblem);
        assertEquals(Cb360PointTemperature.Problem.RANGE,summary.surrounding[0].problem);
        assertTrue(Float.isNaN(summary.primaryValue));
        assertEquals(Cb360PointTemperature.Problem.NONE,summary.center.problem);
    }
    @Test public void invalidCoordinateIsUnknownAndNeverInventsARecoverableSignalFault() {
        ThermalTools.Summary summary=ThermalTools.calculate(new short[10800],0,MeasurementRegion.DEFAULT,ThermalTool.SURROUND,this::result);
        assertEquals(Cb360PointTemperature.Problem.UNKNOWN,summary.primaryProblem);
    }
    @Test public void nonfiniteReaderValueHasTypedFailureEvenWithoutAReason() {
        ThermalTools.Summary summary=ThermalTools.calculate(new short[10800],100,MeasurementRegion.DEFAULT,ThermalTool.POINT,
                s->new Cb360PointTemperature.Result(Float.POSITIVE_INFINITY,null,0,0,0));
        assertEquals(Cb360PointTemperature.Problem.NONFINITE,summary.primaryProblem);
    }
    @Test public void allMeasurementToolsRetainNativeLowAndHighClassifications() {
        for(float value:new float[]{0f,46f}) for(ThermalTool tool:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION,ThermalTool.EXTREMES}) {
            ThermalTools.Summary summary=ThermalTools.calculate(new short[10800],45*120+60,MeasurementRegion.DEFAULT,tool,
                    s->Cb360PointTemperature.calculate(s,(short)0,true,false,64,p->value));
            assertEquals(value<=0?"RANGE_LOW":"RANGE_HIGH",summary.primaryProblem.name());
            assertTrue(Float.isNaN(summary.primaryValue)); assertTrue(Float.isNaN(summary.surroundMean));
            assertEquals(0,summary.surroundValid);
            assertEquals(summary.primaryProblem,summary.center.problem);
            assertEquals(summary.primaryProblem,summary.hot.problem);
            assertEquals(summary.primaryProblem,summary.cold.problem);
            if(tool==ThermalTool.REGION) {
                assertEquals(0,summary.regionValid); assertTrue(Float.isNaN(summary.regionMean));
                for(ThermalTools.Sample sample:summary.regionSamples) assertEquals(summary.primaryProblem,sample.problem);
            }
        }
    }
}
