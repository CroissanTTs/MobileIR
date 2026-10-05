package com.zane.cb360;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class RegionSignalTest {
    @Test public void isolatedHotPixelDoesNotBecomeTheAutomaticRegionReading() {
        short[] source=new short[10800]; Arrays.fill(source,(short)1000); source[45*120+60]=30000;
        short[] before=source.clone(); assertEquals(1000,RegionSignal.median(source,60,45));
        assertArrayEquals(before,source);
    }
    @Test public void samplesOnlyTheRequestedNeighborhoodAndHandlesSensorCorners() {
        short[] source=new short[10800]; for(int i=0;i<source.length;i++) source[i]=(short)i;
        assertEquals(5460,RegionSignal.median(source,60,45));
        assertEquals(120,RegionSignal.median(source,0,0));
        assertThrows(IllegalArgumentException.class,()->RegionSignal.median(source,-1,0));
        assertThrows(IllegalArgumentException.class,()->RegionSignal.median(new short[2],60,45));
    }
}
