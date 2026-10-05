package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdaptiveRainbowTest {
    private static ThermalRenderer.LevelFrame ramp() {
        short[] source=new short[10800];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+i%1000);
        return new ThermalRenderer().renderLevels(null,source,false,0,false,50,50);
    }
    @Test public void thirtyDegreeSceneMaximumIsYellowRatherThanDarkRed() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,30);
        AdaptiveRainbow.Result colors=AdaptiveRainbow.render(ramp(),temperatures,true);
        assertEquals(0xfffffd00,colors.pixels[999]);
        assertEquals(AdaptiveRainbow.Mode.GUIDED_RELATIVE,colors.mode);
        assertEquals(10800,colors.guidedPixels); assertEquals(0,colors.unknownPixels);
    }
    @Test public void mixedFortyFiveAndThirtyCannotShareAnAbsoluteWarmAllowance() {
        ThermalRenderer.LevelFrame levels=ramp();
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,30);
        temperatures[998]=45; temperatures[997]=40;
        AdaptiveRainbow.Result colors=AdaptiveRainbow.render(levels,temperatures,true);
        assertEquals(0xfffffd00,colors.pixels[999]);
        assertEquals(0xffff493c,colors.pixels[998]); assertEquals(0xffff493c,colors.pixels[997]);
    }
    @Test public void fortyDegreeHotRegionStillHasVisibleRelativeDetail() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,40);
        AdaptiveRainbow.Result colors=AdaptiveRainbow.render(ramp(),temperatures,true);
        assertEquals(0xffff631e,colors.pixels[0]); assertEquals(0xffff493c,colors.pixels[999]);
        assertNotEquals(colors.pixels[0],colors.pixels[999]);
    }
    @Test public void temperatureGuidanceBoundariesAreContinuousAndNeverUseDarkRed() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,30);
        int[] indices={991,992,993,994,995,996,997,998,999};
        float[] c={27.999f,28,28.001f,29.999f,30,30.001f,34,40,45};
        for(int i=0;i<indices.length;i++) temperatures[indices[i]]=c[i];
        AdaptiveRainbow.Result colors=AdaptiveRainbow.render(ramp(),temperatures,true);
        for(int i:indices) assertNotEquals(0xff800000,colors.pixels[i]);
        assertEquals(colors.pixels[991],colors.pixels[992]); assertEquals(colors.pixels[992],colors.pixels[993]);
        assertEquals(colors.pixels[994],colors.pixels[995]); assertEquals(colors.pixels[995],colors.pixels[996]);
        assertEquals(0xffff7d00,colors.pixels[997]); assertEquals(0xffff493c,colors.pixels[998]);
    }
    @Test public void unknownTemperaturesKeepRelativeStructureWithoutBorrowingNearbyHotValues() {
        ThermalRenderer.LevelFrame levels=ramp();
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,Float.NaN);
        AdaptiveRainbow.Result unknown=AdaptiveRainbow.render(levels,temperatures,true);
        temperatures[0]=45;
        AdaptiveRainbow.Result mixed=AdaptiveRainbow.render(levels,temperatures,true);
        assertEquals(unknown.pixels[999],mixed.pixels[999]); assertEquals(0xffff7d00,mixed.pixels[999]);
        assertEquals(0xff000080,unknown.pixels[0]); assertNotEquals(unknown.pixels[0],unknown.pixels[999]);
        assertEquals(1,mixed.guidedPixels); assertEquals(10799,mixed.unknownPixels);
    }
    @Test public void failedScaleAndMissingValuesIgnoreAllFiniteTemperatureHints() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,45);
        ThermalRenderer.LevelFrame levels=ramp();
        AdaptiveRainbow.Result failed=AdaptiveRainbow.render(levels,temperatures,false);
        AdaptiveRainbow.Result missing=AdaptiveRainbow.render(levels,null,true);
        assertArrayEquals(failed.pixels,missing.pixels);
        assertEquals(AdaptiveRainbow.Mode.RELATIVE_ONLY,failed.mode);
        assertEquals(10800,failed.unknownPixels); assertEquals(0,failed.guidedPixels);
        assertEquals(0xffff7d00,failed.pixels[999]);
        assertTrue(failed.status.contains("温标未确认")); assertTrue(failed.status.contains("仅比较温差"));
        assertFalse(failed.status.contains("℃"));
    }
    @Test public void infinitiesAreUnknownAndResultsOwnAllPixelAndLegendStorage() {
        ThermalRenderer.LevelFrame levels=ramp(); int[] source=levels.levels.clone();
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,30);
        temperatures[0]=Float.POSITIVE_INFINITY; temperatures[1]=Float.NEGATIVE_INFINITY; temperatures[2]=Float.NaN;
        float[] before=temperatures.clone();
        AdaptiveRainbow.Result first=AdaptiveRainbow.render(levels,temperatures,true),next=AdaptiveRainbow.render(levels,temperatures,true);
        assertEquals(3,first.unknownPixels); assertEquals(10797,first.guidedPixels);
        assertNotSame(first.pixels,next.pixels); assertNotSame(first.legendColors,next.legendColors);
        first.pixels[999]=0; first.legendColors[255]=0;
        assertEquals(0xfffffd00,next.pixels[999]); assertEquals(0xffff7d00,next.legendColors[255]);
        assertArrayEquals(source,levels.levels); assertArrayEquals(before,temperatures,0);
    }
    @Test public void legendFollowsActualAvailableWarmRangeWithoutCelsiusTicks() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,30);
        AdaptiveRainbow.Result colors=AdaptiveRainbow.render(ramp(),temperatures,true);
        assertEquals(256,colors.legendColors.length); assertEquals(0xff000080,colors.legendColors[0]);
        assertEquals(0xfffffd00,colors.legendColors[255]);
        for(int color:colors.legendColors) assertEquals(255,color>>>24);
        assertFalse(colors.status.contains("固定")); assertFalse(colors.status.contains("℃"));
    }
    @Test public void malformedInputIsRejectedWithoutChangingHeldLevels() {
        ThermalRenderer.LevelFrame levels=ramp(); int[] before=levels.levels.clone();
        assertThrows(IllegalArgumentException.class,()->AdaptiveRainbow.render(null,null,false));
        assertThrows(IllegalArgumentException.class,()->AdaptiveRainbow.render(levels,new float[1],true));
        levels.levels[0]=-1;
        assertThrows(IllegalArgumentException.class,()->AdaptiveRainbow.render(levels,null,false));
        levels.levels[0]=before[0]; levels.levels[999]=256;
        assertThrows(IllegalArgumentException.class,()->AdaptiveRainbow.render(levels,null,false));
        levels.levels[999]=before[999]; assertArrayEquals(before,levels.levels);
    }
}
