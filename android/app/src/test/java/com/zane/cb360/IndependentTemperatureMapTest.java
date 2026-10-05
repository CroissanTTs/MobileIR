package com.zane.cb360;

import com.zane.cb360.protocol.HostCalibration;
import com.zane.cb360.protocol.SensorCalibrationState;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class IndependentTemperatureMapTest {
    private static IndependentTemperatureCore core() {
        HostCalibration h=new HostCalibration();
        h.ucFocusNum=6; h.usCurveTemperatureNumber=600;
        h.gFocusArray=new float[]{10,20,30,40,50,60};
        short[] curves=new short[7200];
        for(int f=0;f<6;f++) for(int d=0;d<2;d++) for(int i=0;i<600;i++)
            curves[(f*2+d)*600+i]=(short)(1000+i*(10+f+d*10));
        return new IndependentTemperatureCore(curves,6,h);
    }
    private static SensorCalibrationState parameters() {
        SensorCalibrationState p=new SensorCalibrationState();
        p.fRealTimeFocusTemp=25; p.fRealTimeLensTemp=25; p.fRealTimeShutterTemp=20;
        return p;
    }
    private static short[] pixels(short value) {
        short[] y16=new short[10800]; Arrays.fill(y16,value); return y16;
    }

    @Test public void everyPixelUsesTheExactIndependentForwardValue() {
        IndependentTemperatureCore.Evaluator evaluator=core().frame(parameters());
        IndependentTemperatureMap map=new IndependentTemperatureMap(evaluator::value);
        short[] y16=pixels((short)1000); y16[1]=1011; y16[2]=1012;
        float[] temperatures=map.temperatures(y16,(short)1000);
        assertEquals(10800,temperatures.length);
        assertEquals(20.1f,temperatures[0],.00001f);
        assertEquals(20.15f,temperatures[1],.00001f);
        assertEquals(20.2f,temperatures[2],.00001f);
        for(int i=0;i<y16.length;i++) assertEquals(evaluator.value((short)(y16[i]-1000)),temperatures[i],0);
        assertEquals(1011,y16[1]);
        temperatures[1]=99;
        assertEquals(20.15f,map.temperatures(y16,(short)1000)[1],.00001f);
    }

    @Test public void invalidCurveFpaAndSignalWrapStayUnknown() {
        IndependentTemperatureMap map=new IndependentTemperatureMap(core().frame(parameters())::value);
        assertTrue(Float.isNaN(map.temperatures(pixels(Short.MAX_VALUE),(short)0)[0]));
        SensorCalibrationState p=parameters(); p.fRealTimeFocusTemp=9;
        assertTrue(Float.isNaN(new IndependentTemperatureMap(core().frame(p)::value).temperatures(pixels((short)0),(short)0)[0]));
        p=parameters(); p.fCurrentLensTemp=1; p.fLastFocusTemp=25; p.fRealTimeLensTemp=60;
        assertTrue(Float.isNaN(new IndependentTemperatureMap(core().frame(p)::value).temperatures(pixels((short)30000),(short)0)[0]));
    }

    @Test public void relativeSubtractionNeverWrapsAtEitherShortBoundary() {
        int[] calls={0};
        IndependentTemperatureMap map=new IndependentTemperatureMap(signal->{calls[0]++; return signal;});
        assertTrue(Float.isNaN(map.temperatures(pixels(Short.MIN_VALUE),Short.MAX_VALUE)[0]));
        assertTrue(Float.isNaN(map.temperatures(pixels(Short.MAX_VALUE),Short.MIN_VALUE)[0]));
        assertEquals(0,calls[0]);
        assertEquals(Short.MIN_VALUE,map.temperatures(pixels(Short.MIN_VALUE),(short)0)[0],0);
        assertEquals(Short.MAX_VALUE,map.temperatures(pixels(Short.MAX_VALUE),(short)0)[0],0);
        assertEquals(2,calls[0]);
    }

    @Test public void pointAndFullFrameShareFiniteAndUnknownCachedValuesOnlyWithinOneContext() {
        int[] calls={0};
        IndependentTemperatureMap map=new IndependentTemperatureMap(signal->{calls[0]++; return signal==7?Float.NaN:signal==8?Float.POSITIVE_INFINITY:signal+.25f;});
        assertEquals(4.25f,map.evaluate((short)4),0);
        short[] y16=pixels((short)104); y16[1]=107; y16[2]=108;
        float[] temperatures=map.temperatures(y16,(short)100);
        assertEquals(4.25f,temperatures[0],0); assertTrue(Float.isNaN(temperatures[1])); assertTrue(Float.isNaN(temperatures[2]));
        assertTrue(Float.isNaN(map.evaluate((short)7))); assertTrue(Float.isNaN(map.evaluate((short)8)));
        map.temperatures(y16,(short)100); assertEquals(3,calls[0]);
        IndependentTemperatureMap next=new IndependentTemperatureMap(signal->signal+5f);
        assertEquals(9f,next.evaluate((short)4),0);
        assertEquals(4.25f,map.evaluate((short)4),0);
    }

    @Test public void rejectsMissingEvaluatorAndNonVisibleFrameShapes() {
        assertThrows(IllegalArgumentException.class,()->new IndependentTemperatureMap(null));
        IndependentTemperatureMap map=new IndependentTemperatureMap(signal->signal);
        assertThrows(IllegalArgumentException.class,()->map.temperatures(null,(short)0));
        assertThrows(IllegalArgumentException.class,()->map.temperatures(new short[11040],(short)0));
        assertThrows(IllegalArgumentException.class,()->map.temperatures(new short[0],(short)0));
    }
}
