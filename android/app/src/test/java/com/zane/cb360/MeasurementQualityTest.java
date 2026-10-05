package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;

public class MeasurementQualityTest {
    private MeasurementQuality.Snapshot fill(MeasurementQuality q,float amplitude) {
        MeasurementQuality.Snapshot s=null;
        for(int i=0;i<=30;i++) s=q.update(i*100,36.5f+(i%2)*amplitude,1,null);
        return s;
    }
    @Test public void requiresThreeSecondsOfValidSamplesBeforeCallingAReadingStable() {
        MeasurementQuality q=new MeasurementQuality();
        for(int i=0;i<30;i++) assertEquals(MeasurementQuality.State.WAITING,q.update(i*100,36.5f,1,null).state);
        MeasurementQuality.Snapshot s=q.update(3000,36.5f,1,null);
        assertEquals(MeasurementQuality.State.STABLE,s.state); assertTrue(s.samples>=15);
        assertEquals(36.5f,s.mean,.0001f); assertEquals(0,s.range,.0001f);
        assertEquals(0,s.slopeCPerSecond,.000001f);
        assertTrue(s.accuracy.contains("未核验"));
    }
    @Test public void changingTemperaturesAreClassifiedAsUnstable() {
        MeasurementQuality.Snapshot s=fill(new MeasurementQuality(),.8f);
        assertEquals(MeasurementQuality.State.UNSTABLE,s.state);
        assertTrue(s.range>.3f); assertTrue(s.standardDeviation>.3f);
    }
    @Test public void pointOrDistanceChangeAndInvalidReadingRestartTheWindow() {
        MeasurementQuality q=new MeasurementQuality(); assertEquals(MeasurementQuality.State.STABLE,fill(q,.1f).state);
        MeasurementQuality.Snapshot changed=q.update(3100,36.5f,2,null);
        assertEquals(MeasurementQuality.State.WAITING,changed.state); assertEquals(1,changed.samples);
        MeasurementQuality.Snapshot invalid=q.update(3200,Float.NaN,2,"快门关闭");
        assertEquals(MeasurementQuality.State.INVALID,invalid.state); assertEquals(0,invalid.samples);
        assertTrue(Float.isNaN(invalid.slopeCPerSecond)); assertTrue(Float.isNaN(changed.slopeCPerSecond));
        assertEquals(1,q.update(3300,36.5f,2,null).samples);
    }
    @Test public void dataGapAndDenseRepeatedFramesCannotCreateFalseStability() {
        MeasurementQuality q=new MeasurementQuality(); fill(q,.1f);
        assertEquals(MeasurementQuality.State.WAITING,q.update(5000,36.5f,1,null).state);
        for(int i=1;i<100;i++) q.update(5000+i,36.5f,1,null);
        assertEquals(1,q.update(5099,36.5f,1,null).samples);
    }
    @Test public void backwardClockAndInfiniteReadingInvalidateOldStatistics() {
        MeasurementQuality q=new MeasurementQuality(); fill(q,.1f);
        assertEquals(MeasurementQuality.State.WAITING,q.update(100,36.5f,1,null).state);
        assertEquals(MeasurementQuality.State.INVALID,q.update(200,Float.POSITIVE_INFINITY,1,null).state);
    }
    @Test public void risingTenthDegreePerSecondStaircaseNeverLooksStable() {
        MeasurementQuality q=new MeasurementQuality(); int stableFrames=0; long firstStableAt=-1;
        for(int i=0;i<=140;i++) {
            MeasurementQuality.Snapshot s=q.update(i*100,35.6f+(i/10)*.1f,1,null);
            if(s.state==MeasurementQuality.State.STABLE) { stableFrames++; if(firstStableAt<0) firstStableAt=i*100; }
        }
        assertEquals("35.6→37.0℃, +0.1℃/s, 100ms frames; first false STABLE at "+firstStableAt+"ms",0,stableFrames);
    }
    @Test public void fallingTenthDegreePerSecondStaircaseNeverLooksStable() {
        MeasurementQuality q=new MeasurementQuality();
        for(int i=0;i<=140;i++) {
            MeasurementQuality.Snapshot s=q.update(i*100,37f-(i/10)*.1f,1,null);
            if(i>=30) assertEquals("-0.1℃/s at "+i*100+"ms",MeasurementQuality.State.UNSTABLE,s.state);
        }
    }
    @Test public void stationaryPlusMinusTenthDegreeJitterStillLooksStable() {
        MeasurementQuality q=new MeasurementQuality(); MeasurementQuality.Snapshot s=null;
        for(int i=0;i<=60;i++) s=q.update(i*100,36.5f+(i%2==0?-.1f:.1f),1,null);
        assertEquals(MeasurementQuality.State.STABLE,s.state); assertEquals(.2f,s.range,.00001f);
        assertTrue(Math.abs(s.slopeCPerSecond)<.005f);
    }
    @Test public void fullThreeSecondPlateauRecoversAfterStaircaseDrift() {
        MeasurementQuality q=new MeasurementQuality(); MeasurementQuality.Snapshot s=null;
        for(int i=0;i<=140;i++) s=q.update(i*100,35.6f+(i/10)*.1f,1,null);
        for(int i=141;i<=170;i++) s=q.update(i*100,37f,1,null);
        assertEquals(MeasurementQuality.State.STABLE,s.state); assertEquals(0,s.range,.00001f);
        assertEquals(0,s.slopeCPerSecond,.000001f);
    }
    @Test public void restartDoesNotInheritDriftSamples() {
        MeasurementQuality q=new MeasurementQuality();
        for(int i=0;i<=40;i++) q.update(i*100,35.6f+(i/10)*.1f,1,null);
        q.restart();
        assertEquals(MeasurementQuality.State.WAITING,q.update(4100,37f,1,null).state);
        MeasurementQuality.Snapshot s=null;
        for(int i=42;i<=71;i++) s=q.update(i*100,37f,1,null);
        assertEquals(MeasurementQuality.State.STABLE,s.state); assertEquals(37f,s.mean,.00001f);
        assertEquals(0,s.slopeCPerSecond,.000001f);
    }
    @Test public void slopeUsesActualElapsedSecondsAtIrregularCadence() {
        MeasurementQuality q=new MeasurementQuality(); MeasurementQuality.Snapshot s=null; long origin=4_000_000_000L;
        for(int i=0;i<=20;i++) {
            long elapsed=i*150+(i%2==0?0:25);
            s=q.update(origin+elapsed,35.6f+.1f*elapsed/1000f,1,null);
        }
        assertEquals(.1f,s.slopeCPerSecond,.00001f); assertEquals(MeasurementQuality.State.UNSTABLE,s.state);
        assertEquals(35.6f,s.min,.00001f); assertEquals(35.9f,s.max,.00001f);
    }
    @Test public void smallLinearTrendsUseSymmetricInclusiveStabilityThreshold() {
        for(float slope:new float[]{-.06f,-.05f,-.04f,0,.04f,.05f,.06f}) {
            MeasurementQuality q=new MeasurementQuality(); MeasurementQuality.Snapshot s=null;
            for(int i=0;i<=30;i++) s=q.update(i*100,36.5f+slope*i/10f,1,null);
            assertEquals(slope,s.slopeCPerSecond,.00001f);
            assertEquals("slope "+slope,Math.abs(slope)<=.05f?MeasurementQuality.State.STABLE:MeasurementQuality.State.UNSTABLE,s.state);
        }
    }
    @Test public void duplicateTimestampCannotProduceRegressionOrStability() {
        MeasurementQuality q=new MeasurementQuality(); MeasurementQuality.Snapshot s=null;
        for(int i=0;i<40;i++) s=q.update(1000,36.5f+i*.1f,1,null);
        assertEquals(1,s.samples); assertTrue(Float.isNaN(s.slopeCPerSecond)); assertEquals(MeasurementQuality.State.WAITING,s.state);
    }
}
