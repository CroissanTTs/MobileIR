package com.zane.cb360;

import java.util.Arrays;
import java.util.HashSet;
import org.junit.Test;
import static org.junit.Assert.*;

/** User-selected rectangle, with no temperature-based boundary selection. */
public class FaceRegionMeasurementTest {
    static final MeasurementRegion ROI=new MeasurementRegion(45,35,54,44);
    static final ThermalTools.Reader READER=s->new Cb360PointTemperature.Result(s/10f,null,s/10f,0,0);
    static short[] scene(short value) { short[] s=new short[10800]; Arrays.fill(s,value); return s; }
    static void fill(short[] signals,MeasurementRegion r,short value) {
        for(int y=r.top;y<=r.bottom;y++) for(int x=r.left;x<=r.right;x++) signals[y*120+x]=value;
    }
    static ThermalTools.Summary measure(short[] signals,MeasurementRegion roi,ThermalTools.Reader reader) {
        return ThermalTools.calculate(signals,roi.centerPoint(),roi,ThermalTool.FACE,TemperatureProfile.HUMAN_SURFACE,reader);
    }
    static ThermalProcessor.Frame frame(ThermalTools.Summary s) {
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1).withTool(ThermalTool.FACE,s.region.centerPoint(),s.region,1).withFaceRegion(s.region,1);
        AutoCapturePolicy policy=new AutoCapturePolicy();AutoCapturePolicy.Snapshot state=null;
        for(int n=0;n<=10;n++)state=policy.update(n*100,settings.generation,true,true,false,false,s.primaryProblem,s.hasMeasurementEvidence(),false);
        return new ThermalProcessor.Frame(new int[10800],s.primaryValue,s.primaryReason,1000,s.region.centerPoint()%120,s.region.centerPoint()/120,true,"",false,null,settings,s,0,state);
    }
    @Test public void fullRectangleMeanIncludesUnsampledInteriorPixels() {
        short[] s=scene((short)240);fill(s,ROI,(short)350);s[36*120+46]=400;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertTrue(r.face.ready());assertEquals(100,r.face.area);assertEquals(100,r.face.validCount);
        assertEquals(35.05f,r.primaryValue,.00001);assertEquals("35.0℃",TemperatureReadout.summaryAverage(r,true));
    }
    @Test public void equalWarmBackgroundCannotExpandTheRectangle() {
        short[] s=scene((short)350);fill(s,ROI,(short)360);s[0]=450;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertTrue(r.face.ready());assertEquals(100,r.face.area);assertEquals(36,r.primaryValue,0);
        assertEquals(36,r.hot.value,0);assertEquals(36,r.cold.value,0);
    }
    @Test public void uniformWarmPlaneIsMeasurableBecauseUserSpecifiesItsRectangle() {
        ThermalTools.Summary r=measure(scene((short)350),ROI,READER);
        assertTrue(r.face.ready());assertEquals(35,r.primaryValue,0);
    }
    @Test public void selectedBoxMayContainColdCornersWithoutAnEightyPercentGate() {
        short[] s=scene((short)240);s[ROI.centerPoint()]=350;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertTrue(r.face.ready());assertEquals(1,r.face.validCount);assertEquals(35,r.primaryValue,0);
        assertEquals(24,r.cold.value,0);
    }
    @Test public void thresholdIsStrictlyAboveThirtyAndFortyIsIncluded() {
        short[] s=scene((short)300);s[35*120+45]=301;s[35*120+46]=400;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertEquals(2,r.face.validCount);assertEquals(35.05f,r.primaryValue,.00001);
    }
    @Test public void hotterPixelIsExcludedFromMeanButRemainsInHighReading() {
        short[] s=scene((short)350);s[35*120+45]=410;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertEquals(99,r.face.validCount);assertEquals(35,r.primaryValue,0);
        assertEquals(">40℃",TemperatureReadout.format(r.hot,true));
    }
    @Test public void centerOutsideLimitsDoesNotReplaceTheAvailableBoxMean() {
        short[] s=scene((short)350);s[ROI.centerPoint()]=420;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertEquals("35.0℃",TemperatureReadout.primary(frame(r)));
        assertFalse(TemperatureReadout.photoPrimary(frame(r)).contains("所选点"));
    }
    @Test public void allHighBoxHasAnExplicitWholeBoxBoundAndNoInventedMean() {
        ThermalTools.Summary r=measure(scene((short)410),ROI,READER);
        assertFalse(r.face.ready());assertTrue(Float.isNaN(r.primaryValue));
        assertEquals(">40℃",TemperatureReadout.primary(frame(r)));assertEquals("—",TemperatureReadout.summaryAverage(r,true));
        assertTrue(TemperatureReadout.photoPrimary(frame(r)).contains("框内"));
    }
    @Test public void allLowBoxHasAnExplicitWholeBoxBound() {
        ThermalTools.Summary r=measure(scene((short)240),ROI,READER);
        assertEquals("<28℃",TemperatureReadout.primary(frame(r)));assertEquals("—",TemperatureReadout.summaryAverage(r,true));
    }
    @Test public void TwentyNineToThirtyIsNotInventedIntoBelowTwentyEight() {
        ThermalTools.Summary r=measure(scene((short)290),ROI,READER);
        assertEquals("—",TemperatureReadout.primary(frame(r)));assertFalse(r.face.ready());
    }
    @Test public void mixedHighAndLowCannotClaimAWholeBoxBound() {
        short[] s=scene((short)240);s[ROI.centerPoint()]=410;
        ThermalTools.Summary r=measure(s,ROI,READER);
        assertEquals("—",TemperatureReadout.primary(frame(r)));assertEquals(">40℃",TemperatureReadout.format(r.hot,true));
        assertEquals("<28℃",TemperatureReadout.format(r.cold,true));
    }
    @Test public void unknownSignalsNeverCreateDirectedBounds() {
        ThermalTools.Summary r=measure(scene((short)350),ROI,s->null);
        assertEquals("—",TemperatureReadout.primary(frame(r)));assertTrue(Float.isNaN(r.primaryValue));
    }
    @Test public void threeByThreeManualBoxIsNotRejectedByFaceShapeOrSize() {
        MeasurementRegion r=new MeasurementRegion(60,45,62,47);ThermalTools.Summary s=measure(scene((short)350),r,READER);
        assertTrue(s.face.ready());assertEquals(9,s.face.validCount);assertEquals(35,s.primaryValue,0);
    }
    @Test public void eachDistinctSignalIsConvertedOnceAcrossReadings() {
        HashSet<Short> seen=new HashSet<>();short[] signals=scene((short)240);fill(signals,ROI,(short)350);
        ThermalTools.Summary s=measure(signals,ROI,value->{assertTrue(seen.add(value));return READER.read(value);});
        assertTrue(s.face.ready());assertTrue(seen.size()<=2);
    }
    @Test public void excessiveSignalDiversityNeverDisplaysAPartialMean() {
        short[] s=scene((short)0);for(int i=0;i<s.length;i++)s[i]=(short)i;
        int[] calls={0};ThermalTools.Summary r=measure(s,new MeasurementRegion(10,10,69,59),signal->{calls[0]++;return READER.read((short)350);});
        assertFalse(r.face.ready());assertTrue(Float.isNaN(r.primaryValue));assertTrue(calls[0]<=2064);
        assertTrue(r.primaryReason.contains("方框"));
    }
    @Test public void selectingAnotherRectangleImmediatelyChangesItsSamples() {
        short[] s=scene((short)350);fill(s,ROI,(short)360);
        assertEquals(36,measure(s,ROI,READER).primaryValue,0);
        assertEquals(35,measure(s,new MeasurementRegion(1,1,10,10),READER).primaryValue,0);
    }
    @Test public void ordinaryRegionRetainsItsNinePointRule() {
        short[] s=scene((short)350);s[36*120+46]=400;
        ThermalTools.Summary r=ThermalTools.calculate(s,ROI.centerPoint(),ROI,ThermalTool.REGION,READER);
        assertNull(r.face);assertEquals(9,r.regionSamples.length);assertEquals(35,r.primaryValue,0);
    }
}
