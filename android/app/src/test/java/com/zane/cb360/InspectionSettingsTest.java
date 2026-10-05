package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class InspectionSettingsTest {
    @Test public void appearanceDistanceAndRotationPreserveSelectedToolAndRegion() {
        MeasurementRegion region=new MeasurementRegion(10,12,80,70);
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1f)
                .withTool(ThermalTool.REGION,123,region,4).withWindowLock(true);
        s=s.withAppearance(ThermalPalette.IRON,false).withRotation(270).withDistance(.5f,5);
        assertEquals(ThermalTool.REGION,s.tool); assertEquals(region,s.region);
        assertEquals(region.centerPoint(),s.point); assertTrue(s.windowLocked);
        assertEquals(5,s.generation); assertEquals(.5f,s.distance,0);
    }
    @Test public void sameAnchorWithDifferentToolCannotReuseOldFrameOrStability() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1f);
        ThermalProcessor.Settings t=s.withTool(ThermalTool.SURROUND,5460,MeasurementRegion.DEFAULT,0);
        assertFalse(s.sameMeasurement(t));
        ThermalProcessor.Frame f=new ThermalProcessor.Frame(new int[10800],30,null,100,60,45,true,"{}",true,null,s);
        assertFalse(f.matchesSettings(t));
    }
    @Test public void regionChangesAreMeasurementChangesAndDisplayLockIsAppearanceOnly() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1f).withTool(ThermalTool.REGION,0,MeasurementRegion.DEFAULT,0);
        assertFalse(s.sameMeasurement(s.withTool(ThermalTool.REGION,0,new MeasurementRegion(5,6,80,70),0)));
        assertTrue(s.sameMeasurement(s.withWindowLock(true)));
        ThermalProcessor.Frame f=new ThermalProcessor.Frame(new int[10800],30,null,100,s.point%120,s.point/120,true,"{}",false,null,s);
        assertFalse(f.matchesAppearance(s.withWindowLock(true)));
    }
    @Test public void centerAndExtremesAlwaysUseTheTrueCenterWithoutLosingOtherSettings() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(.5f,false,90,10,1)
                .withAppearance(ThermalPalette.IRON,false).withWindowLock(true);
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.EXTREMES}) {
            ThermalProcessor.Settings t=s.withTool(tool,10,MeasurementRegion.DEFAULT,2);
            assertEquals(5460,t.point); assertTrue(t.autoRegion);
            assertTrue(t.windowLocked); assertEquals(ThermalPalette.IRON,t.palette);
        }
    }
}
