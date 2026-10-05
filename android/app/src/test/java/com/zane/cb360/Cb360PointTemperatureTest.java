package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;

public class Cb360PointTemperatureTest {
    @Test public void distinguishesPhysicalRangeFromRecoverableSignalAndLifecycleFailures() {
        assertEquals("RANGE_HIGH",Cb360PointTemperature.calculate((short)0,(short)0,true,false,64,s->46).problem.name());
        assertEquals(Cb360PointTemperature.Problem.NONFINITE,Cb360PointTemperature.calculate((short)0,(short)0,true,false,64,s->Float.NaN).problem);
        assertEquals(Cb360PointTemperature.Problem.SATURATED,Cb360PointTemperature.calculate((short)0,(short)0,true,false,64,s->25).problem);
        assertEquals(Cb360PointTemperature.Problem.SIGNAL,Cb360PointTemperature.calculate(Short.MAX_VALUE,(short)0,true,false,64,s->{fail();return 25;}).problem);
        assertEquals(Cb360PointTemperature.Problem.SHUTTER,Cb360PointTemperature.calculate((short)0,(short)0,true,true,64,s->{fail();return 25;}).problem);
        assertEquals(Cb360PointTemperature.Problem.REFERENCE,Cb360PointTemperature.calculate((short)0,(short)0,false,false,64,s->{fail();return 25;}).problem);
    }
    @Test public void passesRelativeSignalToFactorySurfaceTemperatureEntrance() {
        Cb360PointTemperature.Result r=Cb360PointTemperature.calculate((short)8400,(short)8200,true,false,64,
                signal->36.5f+(signal-200)*.01f);
        assertEquals(36.5f,r.value,0); assertNull(r.reason);
    }
    @Test public void waitsForReferenceAndNeverEvaluatesClosedShutter() {
        assertNotNull(Cb360PointTemperature.calculate((short)0,(short)0,false,false,64,s->{ fail(); return 36; }).reason);
        assertNotNull(Cb360PointTemperature.calculate((short)0,(short)0,true,true,64,s->{ fail(); return 36; }).reason);
    }
    @Test public void displaysRoomSurfaceTemperatureButRejectsInvalidAndOverflowedSignals() {
        assertEquals(25f,Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,s->25f+s*.01f).value,0);
        for(float value:new float[]{0f,45.1f,Float.NaN,Float.POSITIVE_INFINITY})
            assertNotNull(Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,s->value).reason);
        assertNotNull(Cb360PointTemperature.calculate(Short.MAX_VALUE,Short.MIN_VALUE,true,false,64,s->{fail();return 36;}).reason);
    }
    @Test public void refusesFactorySaturationEvenWhenItLooksLikeAValidLowTemperature() {
        Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,s->.35f);
        assertNotNull(result.reason); assertTrue(Float.isNaN(result.value));
        assertEquals(.35f,result.nativeValue,0);
        assertNotNull(Cb360PointTemperature.calculate(Short.MAX_VALUE,(short)0,true,false,64,s->{fail();return 36;}).reason);
    }
    @Test public void quantizedPointOneDegreeReadingsAreNotMistakenForSaturation() {
        Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,
                signal->25f+(float)Math.floor(signal/5f)/10f);
        assertEquals(25f,result.value,0); assertNull(result.reason);
        assertTrue(result.below<result.value); assertTrue(result.above>result.value);
    }
    @Test public void refusesUnderflowEvenWhenTheUpperProbeCrossesIntoTheCurve() {
        Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,
                signal->.35f+Math.max(0,signal-20)*.01f);
        assertTrue(Float.isNaN(result.value)); assertNotNull(result.reason);
        assertEquals(.35f,result.nativeValue,0); assertEquals(.35f,result.below,0);
        assertTrue(result.above>result.nativeValue);
    }
    @Test public void nonpositiveNativeValuesAreLowAndRetainedWithoutDisplayingThem() {
        for(float value:new float[]{0f,-0f,-.001f,-100f,-Float.MAX_VALUE}) {
            int[] calls={0};
            Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,
                    s->{ calls[0]++; return value; });
            assertEquals("RANGE_LOW",result.problem.name());
            assertTrue(result.reason.contains("温度过低"));
            assertTrue(Float.isNaN(result.value)); assertEquals(value,result.nativeValue,0);
            assertTrue(Float.isNaN(result.below)); assertTrue(Float.isNaN(result.above));
            assertEquals(1,calls[0]);
        }
    }
    @Test public void valuesAboveFortyFiveAreHighWithoutExtraFactoryProbes() {
        for(float value:new float[]{Math.nextUp(45f),45.1f,100f,Float.MAX_VALUE}) {
            int[] calls={0};
            Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,
                    s->{ calls[0]++; return value; });
            assertEquals("RANGE_HIGH",result.problem.name());
            assertTrue(result.reason.contains("温度过高"));
            assertTrue(Float.isNaN(result.value)); assertEquals(value,result.nativeValue,0);
            assertEquals(1,calls[0]);
        }
    }
    @Test public void acceptedValuesBelowTenAndAtFortyFiveKeepTheirNativeReading() {
        for(float value:new float[]{.01f,9.9f,10f,45f}) {
            Cb360PointTemperature.Result result=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,
                    s->value+s*.01f);
            assertEquals(value,result.value,0); assertNull(result.reason);
            assertEquals(Cb360PointTemperature.Problem.NONE,result.problem);
        }
    }
    @Test public void saturationAndOverflowAreUnavailableWithoutInventingDistanceOrTemperatureDirection() {
        Cb360PointTemperature.Result plateau=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,s->.35f);
        assertEquals(Cb360PointTemperature.Problem.SATURATED,plateau.problem);
        assertTrue(plateau.reason.contains("超出可测量范围"));
        Cb360PointTemperature.Result overflow=Cb360PointTemperature.calculate(Short.MAX_VALUE,(short)0,true,false,64,s->{fail();return 25;});
        assertTrue(overflow.reason.contains("超出信号范围"));
        for(Cb360PointTemperature.Result result:new Cb360PointTemperature.Result[]{plateau,overflow}) {
            assertFalse(result.reason.contains("距离")); assertFalse(result.reason.contains("温度过低"));
            assertFalse(result.reason.contains("温度过高"));
        }
    }
}
