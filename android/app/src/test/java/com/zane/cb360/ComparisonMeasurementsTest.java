package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class ComparisonMeasurementsTest {
    private Cb360PointTemperature.Result value(float c) {
        return new Cb360PointTemperature.Result(c,null,c,c-1,c+1,Cb360PointTemperature.Problem.NONE);
    }
    @Test public void computesOnlyPairedValidPixelsAndCachesSignals() {
        int[] calls={0};
        ComparisonMeasurements.Result r=ComparisonMeasurements.calculate(new short[]{1,1,2,3},new short[]{1,2,2,3},
                s->{calls[0]++; return value(s==3?Float.NaN:s);},s->value(s+.1f),10,100,()->0L);
        assertTrue(r.complete); assertEquals(3,r.pairedPixels); assertEquals(3,calls[0]);
        assertEquals(.4333333f,r.meanAbsoluteC,.00001f); assertEquals(1.1f,r.maxAbsoluteC,.00001f);
        assertTrue(Float.isNaN(r.factoryC[3]));
    }
    @Test public void budgetExhaustionNeverClaimsFullImageStatistics() {
        ComparisonMeasurements.Result r=ComparisonMeasurements.calculate(new short[]{1,2,3},new short[]{1,2,3},
                s->value(s),s->value(s),1,100,()->0L);
        assertFalse(r.complete); assertTrue(Float.isNaN(r.meanAbsoluteC)); assertTrue(Float.isNaN(r.maxAbsoluteC));
        assertEquals(1,r.pairedPixels); assertTrue(Float.isNaN(r.factoryC[1]));
    }
    @Test public void deadlineExhaustionIsExplicitAndInputArraysRemainUnchanged() {
        short[] a={1,2}; long[] tick={0};
        ComparisonMeasurements.Result r=ComparisonMeasurements.calculate(a,a,s->value(s),s->value(s),10,2,()->tick[0]++);
        assertFalse(r.complete); assertArrayEquals(new short[]{1,2},a);
    }
    @Test public void noValidPairsDoesNotInventZeroError() {
        ComparisonMeasurements.Result r=ComparisonMeasurements.calculate(new short[]{1},new short[]{1},
                s->value(Float.NaN),s->value(30),10,100,()->0L);
        assertTrue(r.complete); assertEquals(0,r.pairedPixels); assertTrue(Float.isNaN(r.meanAbsoluteC));
    }
}
