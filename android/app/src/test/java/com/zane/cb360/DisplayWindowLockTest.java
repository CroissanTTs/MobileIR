package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayWindowLockTest {
    private static short[] scene(int shift) {
        short[] data=new short[10800];
        for(int i=0;i<data.length;i++) data[i]=(short)(1000+i%1000+shift);
        return data;
    }
    @Test public void lockingKeepsTheSameSignalWindowAcrossSceneChanges() {
        ThermalRenderer r=new ThermalRenderer();
        r.renderFrame(null,scene(0),ThermalPalette.WHITE_HOT,true,0,false);
        float low=r.windowLow(),high=r.windowHigh();
        r.renderFrame(null,scene(150),ThermalPalette.WHITE_HOT,true,40,true);
        assertEquals(low,r.windowLow(),0); assertEquals(high,r.windowHigh(),0);
        assertEquals(0,r.detailWeight(),0);
        r.renderFrame(null,scene(5000),ThermalPalette.WHITE_HOT,true,80,true);
        assertEquals(low,r.windowLow(),0); assertEquals(high,r.windowHigh(),0);
    }
    @Test public void unlockingResumesAutomaticAdaptationWithoutChangingMeasurementData() {
        ThermalRenderer r=new ThermalRenderer(); short[] data=scene(0);
        r.renderFrame(null,data,ThermalPalette.IRON,true,0,true); float low=r.windowLow();
        data=scene(150); short[] original=data.clone();
        r.renderFrame(null,data,ThermalPalette.IRON,true,40,false);
        assertTrue(r.windowLow()>low); assertArrayEquals(original,data);
    }
    @Test public void resetAndSignalDomainChangesEstablishANewLockedWindow() {
        ThermalRenderer r=new ThermalRenderer();
        r.renderFrame(null,scene(0),ThermalPalette.RAINBOW,true,0,true);
        r.reset(); r.renderFrame(null,scene(5000),ThermalPalette.RAINBOW,true,40,true);
        assertTrue(r.windowLow()>5000);
        short[] raw=new short[11040]; Arrays.fill(raw,(short)20000);
        r.renderFrame(raw,null,ThermalPalette.RAINBOW,true,80,true);
        assertEquals(19996,r.windowLow(),.001f);
    }
    @Test public void paletteAndEnhancementChangesDoNotReleaseAnExplicitLock() {
        ThermalRenderer r=new ThermalRenderer();
        r.renderFrame(null,scene(0),ThermalPalette.WHITE_HOT,false,0,true);
        float low=r.windowLow(),high=r.windowHigh();
        r.renderFrame(null,scene(5000),ThermalPalette.IRON,true,40,true);
        assertEquals(low,r.windowLow(),0); assertEquals(high,r.windowHigh(),0);
    }
    @Test public void frameGapsReleaseTemporalHistoryButPreserveUserWindowLock() {
        ThermalRenderer r=new ThermalRenderer();
        r.renderFrame(null,scene(0),ThermalPalette.IRON,true,0,true);
        float low=r.windowLow(),high=r.windowHigh();
        r.renderFrame(null,scene(5000),ThermalPalette.IRON,true,600,true);
        assertEquals(low,r.windowLow(),0); assertEquals(high,r.windowHigh(),0);
        assertFalse(r.historyUsed());
    }
}
