package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;

public class SensorTemperatureTest {
    @Test public void preservesCb360InternalAdcHundredths() {
        assertEquals(2678,SensorTemperature.sensor((short)10000));
        assertEquals(2908,SensorTemperature.fpa((short)17000));
    }
}
