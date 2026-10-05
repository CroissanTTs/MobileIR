package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class FrameStabilizationTest {
    private short[] scene(int offset) {
        short[] pixels=new short[10800];
        for(int i=0;i<pixels.length;i++) pixels[i]=(short)(1000+i%500+offset);
        return pixels;
    }
    @Test public void disabledStabilizationFollowsCurrentSceneWithoutColourWindowLag() {
        ThermalRenderer renderer=new ThermalRenderer(); renderer.setStabilizationEnabled(false);
        renderer.renderLevels(null,scene(0),true,0,false,50,50);
        ThermalRenderer.LevelFrame moved=renderer.renderLevels(null,scene(35),true,40,false,50,50);
        ThermalRenderer.LevelFrame fresh=new ThermalRenderer().renderLevels(null,scene(35),true,40,false,50,50);
        assertArrayEquals(fresh.levels,moved.levels);
        assertFalse(moved.historyUsed);
    }
    @Test public void togglingStabilizationReleasesOldWindowWithoutChangingSensorInput() {
        ThermalRenderer renderer=new ThermalRenderer(); short[] current=scene(35),copy=current.clone();
        ThermalRenderer.LevelFrame first=renderer.renderLevels(null,scene(0),true,0,false,50,50);
        ThermalRenderer.LevelFrame eased=renderer.renderLevels(null,current,true,40,false,50,50);
        assertTrue(eased.windowLow>first.windowLow);
        renderer.setStabilizationEnabled(false);
        ThermalRenderer.LevelFrame immediate=renderer.renderLevels(null,current,true,80,false,50,50);
        assertTrue(immediate.windowLow>eased.windowLow);
        assertArrayEquals(copy,current); assertFalse(immediate.historyUsed);
    }
}
