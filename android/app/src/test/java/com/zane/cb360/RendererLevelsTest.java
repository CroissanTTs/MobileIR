package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class RendererLevelsTest {
    @Test public void levelOutputMatchesExistingPaletteLookupForAllFactoryPalettes() {
        short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        for(boolean detail:new boolean[]{false,true}) {
            ThermalRenderer.LevelFrame frame=new ThermalRenderer().renderLevels(null,source,detail,0,false,50,50);
            for(ThermalPalette palette:ThermalPalette.values()) {
                int[] legacy=new ThermalRenderer().renderFrame(null,source,palette,detail,0,false,50,50);
                for(int i=0;i<legacy.length;i++) assertEquals(palette.color(frame.levels[i]),legacy[i]);
            }
        }
    }
    @Test public void heldLevelsAndMeasurementInputAreOwnedAcrossFutureRenders() {
        short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        short[] original=source.clone(); ThermalRenderer renderer=new ThermalRenderer();
        ThermalRenderer.LevelFrame first=renderer.renderLevels(null,source,true,0,false,50,50);
        int[] held=first.levels.clone(); renderer.renderLevels(null,source,false,40,false,80,20);
        assertArrayEquals(original,source); assertArrayEquals(held,first.levels);
        assertFalse(first.historyUsed); assertTrue(first.windowHigh>first.windowLow);
    }
    @Test public void lockedLevelWindowSurvivesControlsDetailAndLongGap() {
        short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        ThermalRenderer renderer=new ThermalRenderer();
        ThermalRenderer.LevelFrame first=renderer.renderLevels(null,source,true,0,true,50,50);
        for(int i=0;i<source.length;i++) source[i]+=1000;
        ThermalRenderer.LevelFrame changed=renderer.renderLevels(null,source,false,1000,true,70,10);
        assertEquals(first.windowLow,changed.windowLow,0); assertEquals(first.windowHigh,changed.windowHigh,0);
        assertEquals(0,changed.detailWeight,0); assertFalse(changed.historyUsed);
    }
}
