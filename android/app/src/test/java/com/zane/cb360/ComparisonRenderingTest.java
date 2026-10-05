package com.zane.cb360;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class ComparisonRenderingTest {
    @Test public void sameSignalsHaveIdenticalMappingAndSiblingDoesNotAdjustWindow() {
        short[] a=new short[10800]; for(int i=0;i<a.length;i++) a[i]=(short)(4900+i%80);
        ThermalRenderer r=new ThermalRenderer();
        ThermalRenderer.LevelFrame first=r.renderLevels(null,a,true,100,false,40,70);
        assertArrayEquals(first.levels,r.renderSibling(a,first).levels);
        float low=r.windowLow(),high=r.windowHigh();
        short[] hot=a.clone(); for(int i=0;i<hot.length;i++) hot[i]+=100;
        ThermalRenderer.LevelFrame second=r.renderSibling(hot,first);
        assertEquals(low,second.windowLow,0); assertEquals(high,second.windowHigh,0);
        assertTrue(Arrays.stream(second.levels).average().getAsDouble()>Arrays.stream(first.levels).average().getAsDouble());
        assertEquals(low,r.windowLow(),0); assertEquals(high,r.windowHigh(),0);
        ThermalRenderer.LevelFrame locked=r.renderLevels(null,a,true,140,true,50,50);
        assertArrayEquals(locked.levels,r.renderSibling(a,locked).levels);
    }
}
