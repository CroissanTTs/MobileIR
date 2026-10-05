package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;

public class AppearanceSettingsTest {
    @Test public void profileChangesMeasurementContextAndRejectsOldDisplay() {
        ThermalProcessor.Settings original=new ThermalProcessor.Settings(.5f,false,270,123,7);
        ThermalProcessor.Settings human=original.withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        assertEquals(TemperatureProfile.OBJECT,original.temperatureProfile);
        assertEquals(TemperatureProfile.HUMAN_SURFACE,human.temperatureProfile);
        assertFalse(original.sameMeasurement(human));
        assertEquals(original.generation+1,human.generation);
        assertEquals(human.generation,human.withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE).generation);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],35.6f,null,5000,3,1,true,"{}",false,null,original);
        assertFalse(frame.matchesAppearance(human));
        assertFalse(frame.matchesSettings(human));
        assertEquals(TemperatureProfile.OBJECT,frame.settings.temperatureProfile);
        assertThrows(IllegalArgumentException.class,()->original.withTemperatureProfile(null));
    }
    @Test public void everySettingsChangePreservesTheTemperatureProfile() {
        ThermalProcessor.Settings human=new ThermalProcessor.Settings(1f,false,90,123,7)
                .withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        ThermalProcessor.Settings[] changes={human.withRotation(270),human.withMeasurement(.5f,true,5460,8),
                human.withAppearance(ThermalPalette.IRON,false),human.withTool(ThermalTool.SURROUND,123,MeasurementRegion.DEFAULT,8),
                human.withDistance(.5f,8),human.withWindowLock(true),human.withObservation(true,true,8),
                human.withDisplayControls(10,80),human.withTemperatureScale(false)};
        for(ThermalProcessor.Settings changed:changes)
            assertEquals(TemperatureProfile.HUMAN_SURFACE,changed.temperatureProfile);
    }
    @Test public void rotationsAndMeasurementChangesKeepTheSelectedDisplayAppearance() {
        ThermalProcessor.Settings styled=new ThermalProcessor.Settings(1f,true,90,5460,7)
                .withAppearance(ThermalPalette.IRON,false);
        ThermalProcessor.Settings rotated=styled.withRotation(270);
        ThermalProcessor.Settings measured=rotated.withMeasurement(.5f,false,23,8);
        assertEquals(ThermalPalette.IRON,rotated.palette); assertFalse(rotated.detail);
        assertEquals(ThermalPalette.IRON,measured.palette); assertFalse(measured.detail);
        assertEquals(270,measured.rotation); assertEquals(23,measured.point); assertEquals(8,measured.generation);
    }
    @Test public void changingAppearanceDoesNotChangeMeasurementIdentity() {
        ThermalProcessor.Settings original=new ThermalProcessor.Settings(1f,false,90,123,7);
        ThermalProcessor.Settings styled=original.withAppearance(ThermalPalette.WHITE_HOT,false);
        assertTrue(original.sameMeasurement(styled)); assertEquals(original.generation,styled.generation);
    }
    @Test public void framesRejectOldPaletteOrEnhancementButAcceptDisplayRotation() {
        ThermalProcessor.Settings original=new ThermalProcessor.Settings(1f,true,90,5460,7);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],36.5f,null,5000,60,45,true,"{}",true,null,original);
        assertFalse(frame.matchesAppearance(original.withAppearance(ThermalPalette.IRON,true)));
        assertFalse(frame.matchesAppearance(original.withAppearance(original.palette,false)));
        assertTrue(frame.matchesAppearance(original.withRotation(270)));
        assertTrue(frame.matchesSettings(original.withAppearance(ThermalPalette.IRON,true)));
    }
    @Test public void temperatureScaleRejectsOldDisplayWithoutResettingMeasurement() {
        ThermalProcessor.Settings fixed=new ThermalProcessor.Settings(1f,false,90,123,7);
        assertTrue(fixed.fixedTemperature);
        ThermalProcessor.Settings relative=fixed.withTemperatureScale(false);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],30,null,5000,3,1,true,"{}",false,null,fixed);
        assertFalse(frame.matchesAppearance(relative)); assertTrue(frame.matchesSettings(relative));
        assertTrue(fixed.sameMeasurement(relative));
        assertFalse(relative.withRotation(180).withDistance(.5f,8).withDisplayControls(0,100)
                .withWindowLock(true).withAppearance(ThermalPalette.IRON,false).fixedTemperature);
    }

    @Test public void stabilizationIsAppearanceOnlyAndEveryBuilderRetainsIt() {
        ThermalProcessor.Settings original=new ThermalProcessor.Settings(1f,false,90,123,7);
        assertTrue(original.stabilize);
        ThermalProcessor.Settings unstabilized=original.withStabilization(false);
        assertFalse(unstabilized.stabilize); assertTrue(original.sameMeasurement(unstabilized));
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],35,null,5000,3,1,true,"{}",false,null,original);
        assertFalse(frame.matchesAppearance(unstabilized)); assertTrue(frame.matchesSettings(unstabilized));
        ThermalProcessor.Settings[] changed={unstabilized.withRotation(270),unstabilized.withMeasurement(.5f,true,5460,8),
                unstabilized.withAppearance(ThermalPalette.IRON,false),unstabilized.withTool(ThermalTool.SURROUND,123,MeasurementRegion.DEFAULT,8),
                unstabilized.withDistance(.5f,8),unstabilized.withWindowLock(true),unstabilized.withObservation(true,true,8),
                unstabilized.withDisplayControls(10,80),unstabilized.withTemperatureScale(false),
                unstabilized.withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE),unstabilized.withAdaptiveRainbow(true)};
        for(ThermalProcessor.Settings s:changed) assertFalse(s.stabilize);
    }
}
