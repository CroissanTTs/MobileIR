package com.zane.cb360;

import java.lang.reflect.Field;
import org.junit.Test;
import static org.junit.Assert.*;

public class IndependentDefaultSettingsTest {
    @Test public void historicalComparisonPreferenceCannotEnableASecondBackend() {
        ThermalProcessor.Settings base=new ThermalProcessor.Settings(1);
        ThermalProcessor.Settings requested=base.withComparison(true);
        assertFalse(requested.comparison);
        assertTrue(base.sameMeasurement(requested));
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],30,null,1,60,45,true,"{}",true,null,base);
        assertTrue(frame.matchesAppearance(requested));
        assertNull(frame.comparison);
        assertFalse(requested.withDistance(.5f,1).withRotation(180).comparison);
    }

    @Test public void synchronizedOpenParametersCanAcquireTheVeryFirstShutterReference() throws Exception {
        ThermalProcessor processor=new ThermalProcessor(null,new DiagnosticLog("synthetic readiness"),null);
        assertFalse(processor.hasShutterReference());
        set(processor,"parametersValid",true);
        set(processor,"requiredIndex",2);
        set(processor,"activeIndex",2);
        assertTrue(processor.canStartCorrection());
        set(processor,"shutterClosed",true);
        assertFalse(processor.canStartCorrection());
        set(processor,"shutterClosed",false);
        set(processor,"activeIndex",1);
        assertFalse(processor.canStartCorrection());
        set(processor,"activeIndex",2);
        set(processor,"parametersValid",false);
        assertFalse(processor.canStartCorrection());
    }

    private static void set(ThermalProcessor processor,String name,Object value) throws Exception {
        Field field=ThermalProcessor.class.getDeclaredField(name);
        field.setAccessible(true); field.set(processor,value);
    }
}
