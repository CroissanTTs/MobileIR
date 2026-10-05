package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class ObservationSettingsTest {
    @Test public void staleSceneRequestCannotFollowADistanceDeclarationOrMeasurementChange() {
        ThermalProcessor.Settings analyzed=new ThermalProcessor.Settings(1f,false,90,100,7);
        assertTrue(analyzed.withAppearance(ThermalPalette.IRON,false).permitsSceneCorrection(analyzed));
        assertFalse(analyzed.withObservation(true,true,8).permitsSceneCorrection(analyzed));
        assertFalse(analyzed.withObservation(true,false,7).permitsSceneCorrection(analyzed));
        assertFalse(analyzed.withDistance(.5f,8).permitsSceneCorrection(analyzed));
        assertFalse(analyzed.withTool(ThermalTool.POINT,200,MeasurementRegion.DEFAULT,8).permitsSceneCorrection(analyzed));
        assertFalse(analyzed.permitsSceneCorrection(null));
    }
    @Test public void observationDeclarationSurvivesToolsRotationAndAppearance() {
        ThermalProcessor.Settings far=new ThermalProcessor.Settings(1f).withObservation(true,true,7).withDisplayControls(65,40);
        ThermalProcessor.Settings changed=far.withRotation(270).withAppearance(ThermalPalette.IRON,false)
                .withTool(ThermalTool.REGION,100,MeasurementRegion.DEFAULT,8).withWindowLock(true);
        assertTrue(changed.observationOnly); assertTrue(changed.distanceDeclaredBeyondRange);
        assertEquals(65,changed.brightness); assertEquals(40,changed.contrast);
        assertEquals(1f,changed.distance,0); assertEquals(8,changed.generation);
        assertTrue(changed.withMeasurement(.5f,false,123,9).observationOnly);
    }
    @Test public void explicitNearDistanceClearsDeclarationAndKeepsDisplayControls() {
        ThermalProcessor.Settings near=new ThermalProcessor.Settings(1f).withObservation(true,true,7)
                .withDisplayControls(80,20).withDistance(.5f,8);
        assertFalse(near.observationOnly); assertFalse(near.distanceDeclaredBeyondRange);
        assertEquals(80,near.brightness); assertEquals(20,near.contrast);
    }
    @Test public void observationChangesMeasurementIdentityButBrightnessDoesNot() {
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
        assertFalse(settings.sameMeasurement(settings.withObservation(true,false,0)));
        assertTrue(settings.sameMeasurement(settings.withDisplayControls(60,70)));
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],36,null,100,60,45,true,"{}",true,null,settings);
        assertFalse(frame.matchesAppearance(settings.withDisplayControls(60,70)));
        assertTrue(frame.canShowTemperature());
    }
    @Test public void manuallyDeclaredFarAlwaysImpliesObservation() {
        assertTrue(new ThermalProcessor.Settings(1f).withObservation(false,true,1).observationOnly);
    }
    @Test public void automaticFrameGateHidesValuesUntilRecovered() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],Float.NaN,"waiting",100,60,45,true,"{}",true,null,settings,null,123,policy.snapshot());
        assertFalse(frame.canShowTemperature());
        for(int i=0;i<=5;i++) policy.update(i*250,0,true,true,false,false,Cb360PointTemperature.Problem.NONE,true,false);
        ThermalProcessor.Frame recovered=new ThermalProcessor.Frame(new int[10800],36,null,1300,60,45,true,"{}",true,null,settings,null,123,policy.snapshot());
        assertTrue(recovered.canShowTemperature());
    }
}
