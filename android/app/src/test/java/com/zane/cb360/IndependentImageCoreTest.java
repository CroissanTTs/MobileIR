package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** Synthetic samples only; captured detector and calibration data stay private. */
public class IndependentImageCoreTest {
    private static short[] fill(int value) {
        short[] data = new short[11040];
        Arrays.fill(data, (short) value);
        return data;
    }

    @Test public void firstFrameUsesAllReferenceRowsAndSignedQ13Truncation() {
        short[] b = fill(1000), k = fill(4096), raw = fill(1000);
        Arrays.fill(b, 0, 240, (short) 2000);
        raw[240] = 999; raw[241] = 997; raw[242] = 1003;
        IndependentImageCore.Result r = new IndependentImageCore(b, k).process(raw);
        assertEquals(1021, r.avgB);
        assertEquals(10800, r.y16.length);
        assertEquals(1021, r.y16[0]);
        assertEquals(1020, r.y16[1]);
        assertEquals(1022, r.y16[2]);
    }

    @Test public void temporalHistoryUsesFilteredRawAndSurvivesCalibrationUpdate() {
        IndependentImageCore core = new IndependentImageCore(fill(1000), fill(8192));
        core.process(fill(1000));
        assertEquals(1000, core.process(fill(1001)).y16[0]);
        core.setCalibration(fill(900), fill(8192));
        assertEquals(1000, core.process(fill(1001)).y16[0]);
        assertEquals(2000, core.process(fill(2000)).y16[0]);
    }

    @Test public void ownsCalibrationAndHistoryWithoutMutatingCallerArrays() {
        short[] b = fill(1000), k = fill(8192), x = fill(1000);
        IndependentImageCore core = new IndependentImageCore(b, k);
        b[240] = 0; k[240] = 0;
        IndependentImageCore.Result first = core.process(x);
        assertArrayEquals(fill(1000), x);
        x[240] = 2000; first.y16[0] = 0;
        assertEquals(1000, core.process(fill(1001)).y16[0]);
    }

    @Test public void rejectsInvalidFrameWithoutAdvancingHistory() {
        IndependentImageCore core = new IndependentImageCore(fill(1000), fill(8192));
        core.process(fill(1000));
        assertThrows(IllegalArgumentException.class, () -> core.process(new short[120]));
        short[] invalid = fill(1001); invalid[0] = -1;
        assertThrows(IllegalArgumentException.class, () -> core.process(invalid));
        assertEquals(1000, core.process(fill(1001)).y16[0]);
    }

    @Test public void failedCalibrationUpdateLeavesCalibrationAndHistoryUsable() {
        IndependentImageCore core = new IndependentImageCore(fill(1000), fill(8192));
        core.process(fill(1000));
        assertThrows(IllegalArgumentException.class, () -> core.setCalibration(fill(500), fill(0)));
        assertThrows(IllegalArgumentException.class, () -> core.setCalibration(fill(-1), fill(8192)));
        assertEquals(1000, core.process(fill(1001)).y16[0]);
    }

    @Test public void rejectsUnsupportedGainsAndOutputOverflow() {
        for (int gain : new int[] {0, -1})
            assertThrows(IllegalArgumentException.class, () -> new IndependentImageCore(fill(1000), fill(gain)));
        IndependentImageCore core = new IndependentImageCore(fill(1000), fill(32767));
        assertThrows(IllegalArgumentException.class, () -> core.process(fill(32767)));
        assertEquals(1000, core.process(fill(1000)).y16[0]);
        assertThrows(IllegalArgumentException.class, () -> core.process(null));
    }
}
