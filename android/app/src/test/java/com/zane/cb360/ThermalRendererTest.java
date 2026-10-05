package com.zane.cb360;
import org.junit.Test;
import java.util.Arrays;
import com.zane.cb360.protocol.*;
import static org.junit.Assert.*;

public class ThermalRendererTest {
    @Test public void isolatedExtremePixelsDoNotFlattenNormalSceneContrast() {
        short[] source=new short[10800]; for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        source[0]=Short.MIN_VALUE; source[1]=Short.MAX_VALUE; short[] before=source.clone();
        ThermalRenderer r=new ThermalRenderer(); int[] colors=r.render(source);
        assertTrue(r.windowLow()>1000); assertTrue(r.windowHigh()<2000);
        assertNotEquals(colors[200],colors[800]); assertArrayEquals(before,source);
    }
    @Test public void uniformFrameHasFiniteDisplayWindowWithoutInventingStructure() {
        ThermalRenderer r=new ThermalRenderer(); short[] source=new short[10800]; Arrays.fill(source,(short)1000);
        int[] first=r.render(source); assertEquals(first[0],first[10799]);
        assertTrue(r.windowHigh()>r.windowLow());
        assertEquals(996f,r.windowLow(),.001f);
        assertEquals(1004f,r.windowHigh(),.001f);
        assertThrows(IllegalArgumentException.class,()->r.render(new short[1]));
    }
    @Test public void smallSceneChangesKeepTheDisplayWindowSmooth() {
        ThermalRenderer r=new ThermalRenderer(); short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        r.renderFrame(null,source,ThermalPalette.WHITE_HOT,false,0L);
        float previousLow=r.windowLow();
        for(int i=0;i<source.length;i++) source[i]+=100;
        ThermalRenderer fresh=new ThermalRenderer();
        fresh.renderFrame(null,source,ThermalPalette.WHITE_HOT,false,40L);
        r.renderFrame(null,source,ThermalPalette.WHITE_HOT,false,40L);
        assertTrue(r.windowLow()>previousLow);
        assertTrue(r.windowLow()<fresh.windowLow());
    }
    @Test public void capturedSourceDataRemainUnchangedByDisplayEnhancement() throws Exception {
        short[] raw=Protocol.shorts(Cb360CalibrationTest.captured("open-frame-le16.raw"));
        short[] visible=Arrays.copyOfRange(raw,360,raw.length),before=visible.clone();
        assertEquals(10800,new ThermalRenderer().render(visible).length);
        assertArrayEquals(before,visible);
    }
    @Test public void rawFallbackIsColourfulWithoutReferenceRowsChangingTheDisplayWindow() {
        short[] raw=new short[11040];
        Arrays.fill(raw,0,240,Short.MAX_VALUE);
        for(int i=240;i<raw.length;i++) raw[i]=(short)(1000+(i-240)%1000);
        short[] before=raw.clone(); ThermalRenderer renderer=new ThermalRenderer();
        int[] colours=renderer.renderFrame(raw,null,ThermalPalette.RAINBOW,false);
        assertEquals(10800,colours.length);
        int c=colours[500]; assertTrue(((c>>>16)&255)!=((c>>>8)&255) || ((c>>>8)&255)!=(c&255));
        assertTrue(renderer.windowLow()>1000 && renderer.windowHigh()<2000);
        assertArrayEquals(before,raw);
    }
    @Test public void rawAndCorrectedSignalDomainsDoNotShareThePreviousContrastWindow() {
        short[] raw=new short[11040]; Arrays.fill(raw,(short)10000);
        short[] corrected=new short[10800]; Arrays.fill(corrected,(short)1000);
        ThermalRenderer renderer=new ThermalRenderer();
        renderer.renderFrame(raw,null,ThermalPalette.IRON,true);
        renderer.renderFrame(raw,corrected,ThermalPalette.IRON,true);
        assertEquals(996f,renderer.windowLow(),.001f);
        renderer.renderFrame(raw,null,ThermalPalette.RAINBOW,true);
        assertEquals(9996f,renderer.windowLow(),.001f);
    }
    @Test public void detailContrastExpandsWeakSceneDifferencesWithoutReversingOrInventingStructure() {
        short[] source=new short[10800];
        for(int i=0;i<9720;i++) source[i]=(short)(1000+i%21);
        Arrays.fill(source,9720,10800,(short)2000);
        int[] plain=new ThermalRenderer().renderFrame(null,source,ThermalPalette.WHITE_HOT,false);
        int[] detail=new ThermalRenderer().renderFrame(null,source,ThermalPalette.WHITE_HOT,true);
        assertTrue((detail[20]&255)-(detail[0]&255)>(plain[20]&255)-(plain[0]&255));
        for(int i=1;i<=20;i++) assertTrue((detail[i]&255)>=(detail[i-1]&255));
        Arrays.fill(source,(short)1000);
        detail=new ThermalRenderer().renderFrame(null,source,ThermalPalette.RAINBOW,true);
        for(int colour:detail) assertEquals(detail[0],colour);
    }
    @Test public void refusesIncompleteRawPreviewAndInvalidCorrectedDimensions() {
        ThermalRenderer renderer=new ThermalRenderer();
        assertThrows(IllegalArgumentException.class,()->renderer.renderFrame(new short[11039],null,ThermalPalette.RAINBOW,true));
        assertThrows(IllegalArgumentException.class,()->renderer.renderFrame(new short[11040],new short[1],ThermalPalette.IRON,false));
    }
}
