package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayControlsTest {
    private static short[] ramp(int shift) {
        short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000+shift);
        return source;
    }
    private static short[] weakScene() {
        short[] source=new short[10800];
        for(int i=0;i<9720;i++) source[i]=(short)(1000+i%21);
        Arrays.fill(source,9720,10800,(short)2000);
        return source;
    }
    private static int[] controlled(ThermalRenderer renderer,short[] raw,short[] corrected,ThermalPalette palette,
                                    boolean detail,long now,boolean locked,int brightness,int contrast) {
        return renderer.renderFrame(raw,corrected,palette,detail,now,locked,brightness,contrast);
    }
    @Test public void neutralControlsMatchTheDefaultMappingWithAndWithoutEnhancement() {
        short[] source=weakScene();
        for(int detail=0;detail<2;detail++) for(ThermalPalette palette:ThermalPalette.values()) {
            int[] expected=new ThermalRenderer().renderFrame(null,source,palette,detail==1,0,false);
            int[] actual=controlled(new ThermalRenderer(),null,source,palette,detail==1,0,false,50,50);
            assertArrayEquals(expected,actual);
        }
    }
    @Test public void brightnessIsMonotonicAndClipsAtBothEnds() {
        short[] source=ramp(0);
        int[] dark=controlled(new ThermalRenderer(),null,source,ThermalPalette.WHITE_HOT,false,0,false,0,50);
        int[] neutral=controlled(new ThermalRenderer(),null,source,ThermalPalette.WHITE_HOT,false,0,false,50,50);
        int[] bright=controlled(new ThermalRenderer(),null,source,ThermalPalette.WHITE_HOT,false,0,false,100,50);
        for(int i=0;i<source.length;i++) {
            assertTrue((dark[i]&255)<=(neutral[i]&255));
            assertTrue((neutral[i]&255)<=(bright[i]&255));
        }
        assertEquals(0,dark[0]&255); assertEquals(255,bright[999]&255);
        assertTrue((bright[500]&255)>(dark[500]&255));
    }
    @Test public void zeroContrastMakesEverySignalTheSamePaletteColour() {
        for(ThermalPalette palette:ThermalPalette.values()) {
            int[] actual=controlled(new ThermalRenderer(),null,weakScene(),palette,true,0,false,50,0);
            for(int colour:actual) assertEquals(palette.color(128),colour);
        }
    }
    @Test public void controlsTransformTheCdfLevelBeforeColourLookup() {
        short[] source=weakScene();
        int[] levels=new ThermalRenderer().renderFrame(null,source,ThermalPalette.WHITE_HOT,true,0,false);
        for(ThermalPalette palette:ThermalPalette.values()) {
            ThermalRenderer renderer=new ThermalRenderer();
            int[] actual=controlled(renderer,null,source,palette,true,0,false,70,80);
            assertTrue(renderer.detailWeight()>0);
            for(int i=0;i<actual.length;i++) {
                int mapped=Math.max(0,Math.min(255,Math.round(((levels[i]&255)-128)*1.6f+128+51f)));
                assertEquals(palette+" pixel="+i,palette.color(mapped),actual[i]);
            }
        }
    }
    @Test public void appearanceControlsPreserveRawAndCorrectedMeasurementArrays() {
        short[] raw=new short[11040],corrected=ramp(0);
        Arrays.fill(raw,0,240,Short.MAX_VALUE);
        System.arraycopy(corrected,0,raw,240,corrected.length);
        short[] originalRaw=raw.clone(),originalCorrected=corrected.clone();
        ThermalRenderer renderer=new ThermalRenderer();
        controlled(renderer,raw,corrected,ThermalPalette.RAINBOW,true,0,false,100,100);
        controlled(renderer,raw,null,ThermalPalette.IRON,false,40,false,0,0);
        assertArrayEquals(originalRaw,raw); assertArrayEquals(originalCorrected,corrected);
    }
    @Test public void changingControlsKeepsLockedWindowAcrossSceneAndHistoryChanges() {
        ThermalRenderer renderer=new ThermalRenderer();
        controlled(renderer,null,ramp(0),ThermalPalette.WHITE_HOT,true,0,true,50,50);
        float low=renderer.windowLow(),high=renderer.windowHigh();
        controlled(renderer,null,ramp(5000),ThermalPalette.IRON,false,40,true,80,20);
        assertEquals(low,renderer.windowLow(),0); assertEquals(high,renderer.windowHigh(),0);
        controlled(renderer,null,ramp(-500),ThermalPalette.ARCTIC,true,600,true,0,100);
        assertEquals(low,renderer.windowLow(),0); assertEquals(high,renderer.windowHigh(),0);
        assertFalse(renderer.historyUsed()); assertEquals(0,renderer.detailWeight(),0);
    }
    @Test public void invalidControlsAreRejectedBeforeRendererStateChanges() {
        ThermalRenderer renderer=new ThermalRenderer(); short[] source=ramp(0);
        renderer.renderFrame(null,source,ThermalPalette.WHITE_HOT,false,0,true);
        float low=renderer.windowLow(),high=renderer.windowHigh();
        for(int value:new int[]{-1,101,Integer.MIN_VALUE,Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,()->controlled(renderer,null,ramp(5000),ThermalPalette.WHITE_HOT,false,40,true,value,50));
            assertThrows(IllegalArgumentException.class,()->controlled(renderer,null,ramp(5000),ThermalPalette.WHITE_HOT,false,40,true,50,value));
            assertEquals(low,renderer.windowLow(),0); assertEquals(high,renderer.windowHigh(),0);
        }
    }
}
