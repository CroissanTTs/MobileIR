package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptiveRainbowSettingsTest {
    @Test public void optInIsAppearanceOnlyAndLegacyDefaultsRemainCompatible() {
        ThermalProcessor.Settings original=new ThermalProcessor.Settings(.5f,false,270,123,7);
        assertFalse(original.adaptiveRainbow);
        ThermalProcessor.Settings selected=original.withAdaptiveRainbow(true);
        assertTrue(selected.adaptiveRainbow); assertTrue(original.sameMeasurement(selected));
        assertEquals(original.palette,selected.palette); assertEquals(original.fixedTemperature,selected.fixedTemperature);
        assertEquals(original.temperatureProfile,selected.temperatureProfile); assertEquals(7,selected.generation);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],30,null,5000,3,1,true,"{}",false,null,original);
        assertNull(frame.adaptiveColors); assertFalse(frame.matchesAppearance(selected)); assertTrue(frame.matchesSettings(selected));
    }
    @Test public void everyCopyAndDisableRetainsTheOtherSelectedAppearanceAndMeasurementFields() {
        ThermalProcessor.Settings selected=new ThermalProcessor.Settings(1f,false,90,123,7)
                .withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE).withAppearance(ThermalPalette.IRON,false).withAdaptiveRainbow(true);
        ThermalProcessor.Settings[] changes={selected.withRotation(270),selected.withMeasurement(.5f,true,5460,8),
                selected.withAppearance(ThermalPalette.RAINBOW,true),selected.withTool(ThermalTool.SURROUND,123,MeasurementRegion.DEFAULT,8),
                selected.withDistance(.5f,8),selected.withWindowLock(true),selected.withObservation(true,true,8),
                selected.withDisplayControls(10,80),selected.withTemperatureScale(false),selected.withTemperatureProfile(TemperatureProfile.OBJECT)};
        for(ThermalProcessor.Settings changed:changes) assertTrue(changed.adaptiveRainbow);
        ThermalProcessor.Settings disabled=selected.withAdaptiveRainbow(false);
        assertFalse(disabled.adaptiveRainbow); assertTrue(disabled.sameMeasurement(selected));
        assertEquals(selected.fixedTemperature,disabled.fixedTemperature); assertEquals(selected.palette,disabled.palette);
        assertEquals(selected.detail,disabled.detail); assertEquals(selected.temperatureProfile,disabled.temperatureProfile);
    }
}
