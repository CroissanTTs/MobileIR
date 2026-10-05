package com.zane.cb360;

import com.zane.cb360.protocol.Cb360Calibration;
import com.zane.cb360.protocol.SensorCalibrationState;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic B/K inputs; exercises the real shutter/reference and image state together. */
public class IndependentReferenceRecoveryTest {
    private static short[] raw(int value) {
        short[] samples=new short[11040]; Arrays.fill(samples,(short)value); return samples;
    }
    private static ThermalProcessor processor() throws Exception {
        short[] k=new short[6*11040]; Arrays.fill(k,(short)8192);
        short[] curves=new short[7200];
        for(int i=0;i<curves.length;i++) curves[i]=(short)(1000+i%600*10);
        ThermalProcessor p=new ThermalProcessor(new Cb360Calibration(new short[]{1000,2000,3000,4000,5000,6000},k,curves),new DiagnosticLog("synthetic rejected B"),null);
        set(p,"kIndex",2); set(p,"requiredIndex",2); set(p,"activeIndex",2); set(p,"parametersValid",true);
        return p;
    }
    private static SensorCalibrationState parameters() {
        SensorCalibrationState p=new SensorCalibrationState();
        p.fRealTimeFocusTemp=25; p.fRealTimeLensTemp=25; p.fRealTimeShutterTemp=20;
        return p;
    }
    private static void update(ThermalProcessor p,short[] b) throws Exception {
        Method update=ThermalProcessor.class.getDeclaredMethod("updateIndependentReference",short[].class);
        update.setAccessible(true); update.invoke(p,(Object)b);
    }
    private static Object get(ThermalProcessor p,String name) throws Exception {
        Field f=ThermalProcessor.class.getDeclaredField(name); f.setAccessible(true); return f.get(p);
    }
    private static void set(ThermalProcessor p,String name,Object value) throws Exception {
        Field f=ThermalProcessor.class.getDeclaredField(name); f.setAccessible(true); f.set(p,value);
    }

    @Test public void rejectedLastClosedBRequiresFullRetryAndPreservesValidatedBAndRawHistory() throws Exception {
        ThermalProcessor p=processor(); SensorCalibrationState parameters=parameters();
        Cb360Reference reference=(Cb360Reference)get(p,"reference");
        set(p,"latestParameters",parameters);
        p.beginCorrection(Cb360ShutterCycle.Mode.FULL_NUC); p.correctionStarted(0,false);
        assertFalse(reference.observe(parameters,true,100));
        assertTrue(reference.observe(parameters,true,300)); update(p,raw(1000));
        IndependentImageCore image=(IndependentImageCore)get(p,"independentImage");
        image.process(raw(1000));
        short[] rejected=raw(900); rejected[1]=-1;
        assertTrue(reference.observe(parameters,true,2400)); update(p,rejected);
        assertFalse("Rejected B must invalidate the just-observed reference metadata",p.hasShutterReference());
        assertArrayEquals("Rejected B cannot replace the last validated B",raw(1000),(short[])get(p,"independentReference"));
        assertSame(image,get(p,"independentImage"));
        assertEquals(1000,image.process(raw(1001)).y16[0]);
        p.correctionFinished(Cb360ShutterCycle.Mode.FULL_NUC);
        assertFalse(reference.observe(parameters,false,2450));
        assertFalse(p.hasShutterReference());
        assertTrue(p.canStartCorrection());
        assertTrue("Retry is due after the existing quiet interval, not reference expiry",p.wantsShutter(12000,p.settings));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,p.correctionMode(12000,p.settings,false));
        assertNotNull(get(p,"independentFailure"));
        p.beginCorrection(Cb360ShutterCycle.Mode.FULL_NUC);
        assertFalse(reference.observe(parameters,true,12100));
        assertTrue(reference.observe(parameters,true,12350)); update(p,raw(900));
        p.correctionFinished(Cb360ShutterCycle.Mode.FULL_NUC);
        assertFalse(reference.observe(parameters,false,12400));
        assertTrue(p.hasShutterReference()); assertNull(get(p,"independentFailure"));
        assertSame(image,get(p,"independentImage"));
        assertArrayEquals(raw(900),(short[])get(p,"independentReference"));
        assertEquals(1000,image.process(raw(1001)).y16[0]);
        assertEquals(Cb360ShutterCycle.Mode.REFERENCE_ONLY,p.correctionMode(12400,p.settings,false));
    }

    @Test public void rejectedVeryFirstBLeavesNoReferenceAndCanRequestFullRetry() throws Exception {
        ThermalProcessor p=processor(); SensorCalibrationState parameters=parameters();
        set(p,"latestParameters",parameters);
        Cb360Reference reference=(Cb360Reference)get(p,"reference");
        p.beginCorrection(Cb360ShutterCycle.Mode.FULL_NUC); p.correctionStarted(0,false);
        assertFalse(reference.observe(parameters,true,100));
        short[] rejected=raw(1000); rejected[11039]=-1;
        assertTrue(reference.observe(parameters,true,300)); update(p,rejected);
        assertFalse(p.hasShutterReference());
        assertNull(get(p,"independentReference")); assertNull(get(p,"independentImage"));
        p.correctionFinished(Cb360ShutterCycle.Mode.FULL_NUC);
        reference.observe(parameters,false,2450);
        assertTrue(p.wantsShutter(12000,p.settings));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,p.correctionMode(12000,p.settings,false));
    }
}
