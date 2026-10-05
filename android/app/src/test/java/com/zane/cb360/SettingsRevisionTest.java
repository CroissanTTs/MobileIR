package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class SettingsRevisionTest {
    @Test public void oldDistanceFrameIsRejectedEvenWhenItsTimestampIsNewerThanTheUiChange() {
        ThermalProcessor.Settings old=new ThermalProcessor.Settings(1f,true,90,5460,1);
        ThermalProcessor.Frame late=new ThermalProcessor.Frame(new int[10800],36.5f,null,5000,60,45,true,"{}",true,null,old);
        ThermalProcessor.Settings current=new ThermalProcessor.Settings(.5f,true,90,5460,2);
        assertFalse(late.matchesSettings(current));
    }
    @Test public void rapidChangeAndReturnCannotReuseThePreviouslyStableContext() {
        ThermalProcessor.Settings old=new ThermalProcessor.Settings(1f,false,90,5460,1);
        ThermalProcessor.Settings returned=new ThermalProcessor.Settings(1f,false,90,5460,3);
        assertFalse(old.sameMeasurement(returned));
        MeasurementQuality q=new MeasurementQuality();
        for(int i=0;i<=30;i++) q.update(i*100,36.5f,old.generation,null);
        assertEquals(MeasurementQuality.State.WAITING,q.update(3100,36.5f,returned.generation,null).state);
    }
    @Test public void displayRotationPreservesTheSameMeasurementAndManualPointIsImmutable() {
        ThermalProcessor.Settings old=new ThermalProcessor.Settings(1f,false,90,123,1);
        assertTrue(old.sameMeasurement(new ThermalProcessor.Settings(1f,false,270,123,1)));
        assertFalse(old.sameMeasurement(new ThermalProcessor.Settings(1f,false,90,124,1)));
        assertEquals(5460,new ThermalProcessor.Settings(1f,true,90,123,1).point);
    }
    @Test public void profileChangeRestartsQualityAndGlobalRecoveryWithoutChangingAdaptiveColors() {
        ThermalProcessor.Settings object=new ThermalProcessor.Settings(1f).withAdaptiveRainbow(true);
        AutoCapturePolicy policy=new AutoCapturePolicy(); MeasurementQuality quality=new MeasurementQuality();
        for(int i=0;i<=30;i++) {
            policy.update(i*100,object.generation,true,true,false,false,Cb360PointTemperature.Problem.NONE,true,false);
            quality.update(i*100,35,object.generation,null);
        }
        assertEquals(AutoCapturePolicy.Mode.MEASURING,policy.snapshot().mode);
        ThermalProcessor.Settings body=object.withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        assertTrue(body.adaptiveRainbow); assertEquals(object.fixedTemperature,body.fixedTemperature);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,policy.update(3100,body.generation,true,true,false,false,
                Cb360PointTemperature.Problem.NONE,true,false).mode);
        assertEquals(MeasurementQuality.State.WAITING,quality.update(3100,35,body.generation,null).state);
    }

}
