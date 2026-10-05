package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
public class TemperatureCallCacheTest {
    @Test public void neighboringPointProbesReuseExactForwardValuesWithinOneFrame() {
        int[] calls={0}; TemperatureCallCache cache=new TemperatureCallCache(s->{calls[0]++;return s/10f+.35f;});
        for(short signal=100;signal<=102;signal++) {
            Cb360PointTemperature.Result result=Cb360PointTemperature.calculate(signal,(short)0,true,false,1,cache);
            assertEquals(signal/10f+.35f,result.value,0); assertNull(result.reason);
        }
        assertEquals(5,calls[0]);
        TemperatureCallCache nextFrame=new TemperatureCallCache(s->s/10f+2f);
        assertEquals(12f,nextFrame.evaluate((short)100),0);
    }
    @Test public void nonfiniteConversionsAreCachedWithoutInventingAReading() {
        int[] calls={0}; TemperatureCallCache cache=new TemperatureCallCache(s->{calls[0]++;return Float.NaN;});
        assertTrue(Float.isNaN(cache.evaluate((short)4)));assertTrue(Float.isNaN(cache.evaluate((short)4)));assertEquals(1,calls[0]);
    }
}
