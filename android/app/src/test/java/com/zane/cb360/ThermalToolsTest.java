package com.zane.cb360;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThermalToolsTest {
    private static final int WIDTH=120, HEIGHT=90, CENTER=45*WIDTH+60;
    private static short[] frame(short signal) {
        short[] signals=new short[WIDTH*HEIGHT];
        Arrays.fill(signals,signal);
        return signals;
    }
    private static Cb360PointTemperature.Result valid(float value) {
        return new Cb360PointTemperature.Result(value,null,value,value-1,value+1);
    }
    private static Cb360PointTemperature.Result invalid(String reason) {
        return new Cb360PointTemperature.Result(Float.NaN,reason,Float.NaN,Float.NaN,Float.NaN);
    }
    private static final ThermalTools.Reader IDENTITY=signal->valid(signal);
    private static void assertSample(ThermalTools.Sample sample,int x,int y,float value) {
        assertEquals(x,sample.x); assertEquals(y,sample.y);
        assertEquals(value,sample.value,0); assertNull(sample.reason);
    }
    private static void assertUnavailable(ThermalTools.Sample sample,int x,int y) {
        assertEquals(x,sample.x); assertEquals(y,sample.y);
        assertTrue(Float.isNaN(sample.value)); assertNotNull(sample.reason);
    }

    @Test public void allToolsHaveChineseLabels() {
        assertArrayEquals(new ThermalTool[]{ThermalTool.CENTER,ThermalTool.POINT,ThermalTool.SURROUND,
                ThermalTool.REGION,ThermalTool.EXTREMES,ThermalTool.FACE},ThermalTool.values());
        for(ThermalTool tool:ThermalTool.values()) assertTrue(tool.label.matches(".*[\\u4e00-\\u9fff].*"));
    }

    @Test public void regionNormalizesDragEndpointsAndRoundsItsInclusiveCenter() {
        MeasurementRegion region=new MeasurementRegion(89,67,30,22);
        assertEquals(30,region.left); assertEquals(22,region.top);
        assertEquals(89,region.right); assertEquals(67,region.bottom);
        assertEquals(CENTER,region.centerPoint());
        assertEquals(MeasurementRegion.DEFAULT,region);
        assertEquals(MeasurementRegion.DEFAULT.hashCode(),region.hashCode());
        assertNotEquals(region,new MeasurementRegion(30,22,88,67));
        assertNotEquals(region,null); assertNotEquals(region,"region");
        assertEquals(1*WIDTH+1,new MeasurementRegion(0,0,2,2).centerPoint());
    }

    @Test public void regionRejectsBoundsAndSpansTooSmallForDistinctGridSamples() {
        for(int[] bounds:new int[][]{{-1,0,10,10},{0,-1,10,10},{0,0,120,10},
                {0,0,10,90},{10,0,10,10},{0,10,10,10},{0,0,1,2},{0,0,2,1}})
            assertThrows(IllegalArgumentException.class,()->new MeasurementRegion(bounds[0],bounds[1],bounds[2],bounds[3]));
        assertEquals(45*WIDTH+60,new MeasurementRegion(0,0,119,89).centerPoint());
    }

    @Test public void centerAndSelectedRemainSeparateAndChooseTheModePrimary() {
        short[] signals=frame((short)30);
        int selected=20*WIDTH+40;
        signals[CENTER]=31; signals[selected]=17;
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION,ThermalTool.EXTREMES}) {
            ThermalTools.Summary summary=ThermalTools.calculate(signals,selected,MeasurementRegion.DEFAULT,tool,IDENTITY);
            assertSample(summary.center,60,45,31); assertSample(summary.selected,40,20,17);
            assertSame(tool,summary.tool); assertEquals(MeasurementRegion.DEFAULT,summary.region);
            assertEquals(tool==ThermalTool.POINT?17:tool==ThermalTool.SURROUND?30:
                    tool==ThermalTool.REGION?(31+8*30)/9f:31,summary.primaryValue,.00001f);
            assertNull(summary.primaryReason);
        }
    }

    @Test public void surroundsUseNorthSouthEastWestAtEightSensorPixelsAndExcludeSelected() {
        short[] signals=frame((short)20);
        int point=45*WIDTH+50;
        signals[point]=99;
        signals[37*WIDTH+50]=1; signals[53*WIDTH+50]=2;
        signals[45*WIDTH+58]=3; signals[45*WIDTH+42]=4;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,point,MeasurementRegion.DEFAULT,
                ThermalTool.SURROUND,signal->valid(28+signal*signal/2f));
        assertEquals(4,summary.surrounding.length);
        assertSample(summary.surrounding[0],50,37,28.5f);
        assertSample(summary.surrounding[1],50,53,30);
        assertSample(summary.surrounding[2],58,45,32.5f);
        assertSample(summary.surrounding[3],42,45,36);
        assertEquals(4,summary.surroundValid);
        assertEquals(31.75f,summary.surroundMean,0);
        assertEquals(31.75f,summary.primaryValue,0);
    }

    @Test public void cornerSurroundsKeepMissingCoordinatesInsteadOfClampingOrDuplicating() {
        ThermalTools.Summary summary=ThermalTools.calculate(frame((short)35),0,MeasurementRegion.DEFAULT,
                ThermalTool.SURROUND,IDENTITY);
        assertUnavailable(summary.surrounding[0],0,-8);
        assertSample(summary.surrounding[1],0,8,35);
        assertSample(summary.surrounding[2],8,0,35);
        assertUnavailable(summary.surrounding[3],-8,0);
        assertEquals(2,summary.surroundValid);
        assertEquals(35,summary.surroundMean,0);
        assertEquals(35,summary.primaryValue,0);
        assertNull(summary.primaryReason);
    }

    @Test public void allFourEdgesReportThreeSurroundingSamples() {
        for(int point:new int[]{0*WIDTH+60,89*WIDTH+60,45*WIDTH,45*WIDTH+119}) {
            ThermalTools.Summary summary=ThermalTools.calculate(frame((short)35),point,MeasurementRegion.DEFAULT,
                    ThermalTool.SURROUND,IDENTITY);
            assertEquals(3,summary.surroundValid);
            assertEquals(35,summary.surroundMean,0);
            assertNull(summary.primaryReason);
        }
    }

    @Test public void invalidSurroundConversionPreservesReasonAndUsesRemainingSamples() {
        short[] signals=frame((short)35); signals[37*WIDTH+60]=9;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,
                ThermalTool.SURROUND,s->s==9?invalid("等待快门参考，请稍候"):valid(s));
        assertEquals("等待快门参考，请稍候",summary.surrounding[0].reason);
        assertEquals(3,summary.surroundValid);
        assertEquals(35,summary.surroundMean,0);
        assertNull(summary.primaryReason);
    }

    @Test public void regionGridUsesRoundedInclusiveEndpointsAndAveragesConvertedTemperatures() {
        MeasurementRegion region=new MeasurementRegion(10,20,15,25);
        int[] xs={10,13,15},ys={20,23,25};
        short[] signals=frame((short)20); int signal=1;
        for(int y:ys) for(int x:xs) signals[y*WIDTH+x]=(short)signal++;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,region,ThermalTool.REGION,
                s->valid(28+s*s/8f));
        int i=0;
        for(int y:ys) for(int x:xs) { i++; assertSample(summary.regionSamples[i-1],x,y,28+i*i/8f); }
        assertEquals(9,summary.regionValid); assertEquals(9,summary.regionSamples.length);
        assertEquals(28+285/72f,summary.regionMean,.00001f);
        assertEquals(28+285/72f,summary.primaryValue,.00001f);
        assertNull(summary.primaryReason);
    }

    @Test public void minimalThreePixelRegionHasNineDistinctGridSamples() {
        ThermalTools.Summary summary=ThermalTools.calculate(frame((short)35),CENTER,
                new MeasurementRegion(0,0,2,2),ThermalTool.REGION,IDENTITY);
        int[] xs={0,1,2},ys={0,1,2}; int i=0;
        for(int y:ys) for(int x:xs) assertSample(summary.regionSamples[i++],x,y,35);
        assertEquals(9,summary.regionValid); assertEquals(35,summary.regionMean,0);
    }

    @Test public void invalidRegionGridReportsValidCountAndUsesRemainingSamples() {
        MeasurementRegion region=new MeasurementRegion(10,10,14,14);
        short[] signals=frame((short)35); signals[10*WIDTH+10]=1; signals[14*WIDTH+14]=2;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,region,ThermalTool.REGION,
                s->s<=2?invalid("测温曲线无效"):valid(s));
        assertEquals(7,summary.regionValid); assertEquals(35,summary.regionMean,0);
        assertEquals(35,summary.primaryValue,0);
        assertNull(summary.primaryReason);
    }

    @Test public void otherModesDoNotCalculateRegionGridButKeepAllOverlaySamples() {
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.EXTREMES}) {
            ThermalTools.Summary summary=ThermalTools.calculate(frame((short)20),CENTER,
                    MeasurementRegion.DEFAULT,tool,IDENTITY);
            assertEquals(0,summary.regionSamples.length); assertEquals(0,summary.regionValid);
            assertTrue(Float.isNaN(summary.regionMean));
            assertEquals(4,summary.surrounding.length);
            assertNotNull(summary.center); assertNotNull(summary.selected);
            assertNotNull(summary.hot); assertNotNull(summary.cold);
        }
    }

    @Test public void nonRegionExtremaSelectSignedRawSignalsThenConvertThoseActualPixels() {
        short[] signals=frame((short)20); signals[12*WIDTH+40]=Short.MIN_VALUE; signals[80*WIDTH+100]=Short.MAX_VALUE;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,
                ThermalTool.EXTREMES,s->valid(50000f-s));
        assertSample(summary.cold,40,12,82768f);
        assertSample(summary.hot,100,80,17233f);
        assertEquals(49980f,summary.primaryValue,0);
    }

    @Test public void regionExtremaScanEveryInclusiveRegionPixelAndExcludeOutsidePixels() {
        MeasurementRegion region=new MeasurementRegion(10,10,14,14);
        short[] signals=frame((short)32);
        signals[0]=-100; signals[89*WIDTH+119]=100;
        signals[11*WIDTH+11]=38; signals[14*WIDTH+14]=5;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,region,ThermalTool.REGION,IDENTITY);
        assertSample(summary.hot,11,11,38); assertSample(summary.cold,14,14,5);
        assertEquals(8,summary.regionValid); assertEquals(32,summary.regionMean,0);
    }

    @Test public void extremaTiesChooseTheFirstPixelInSensorRowOrder() {
        short[] signals=frame((short)20);
        signals[10]=30; signals[500]=30; signals[15]=5; signals[400]=5;
        ThermalTools.Summary full=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,ThermalTool.POINT,IDENTITY);
        assertSample(full.hot,10,0,30); assertSample(full.cold,15,0,5);
        ThermalTools.Summary roi=ThermalTools.calculate(frame((short)20),CENTER,
                new MeasurementRegion(10,20,14,24),ThermalTool.REGION,IDENTITY);
        assertSample(roi.hot,10,20,20); assertSample(roi.cold,10,20,20);
    }

    @Test public void invalidRawExtremumIsShownAsUnavailableWithoutSubstitutingAnotherPixel() {
        short[] signals=frame((short)20); signals[10]=30; signals[15]=5;
        ThermalTools.Summary summary=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,
                ThermalTool.EXTREMES,s->s==30?invalid("测温信号饱和"):valid(s));
        assertUnavailable(summary.hot,10,0); assertEquals("测温信号饱和",summary.hot.reason);
        assertSample(summary.cold,15,0,5); assertEquals(20,summary.primaryValue,0);
    }

    @Test public void finiteValuesWithReasonsAndNonfiniteOrNullResultsAreUnavailable() {
        for(Cb360PointTemperature.Result result:new Cb360PointTemperature.Result[]{
                new Cb360PointTemperature.Result(25,"校准中",25,24,26), valid(Float.NaN),
                valid(Float.POSITIVE_INFINITY),valid(Float.NEGATIVE_INFINITY),null}) {
            ThermalTools.Summary summary=ThermalTools.calculate(frame((short)20),CENTER,
                    MeasurementRegion.DEFAULT,ThermalTool.CENTER,s->result);
            assertUnavailable(summary.center,60,45); assertTrue(Float.isNaN(summary.primaryValue));
            assertNotNull(summary.primaryReason); assertEquals(0,summary.surroundValid);
            if(result!=null && result.reason!=null) assertEquals(result.reason,summary.primaryReason);
        }
    }

    @Test public void primaryInvalidityFollowsOnlyTheSelectedMode() {
        short[] signals=frame((short)35); int selected=20*WIDTH+40;
        signals[CENTER]=1; signals[selected]=2;
        ThermalTools.Reader reader=s->s==1?invalid("中心不可用"):s==2?invalid("单点不可用"):valid(s);
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.EXTREMES}) {
            ThermalTools.Summary summary=ThermalTools.calculate(signals,selected,MeasurementRegion.DEFAULT,tool,reader);
            assertEquals("中心不可用",summary.primaryReason); assertTrue(Float.isNaN(summary.primaryValue));
        }
        assertEquals("单点不可用",ThermalTools.calculate(signals,selected,MeasurementRegion.DEFAULT,
                ThermalTool.POINT,reader).primaryReason);
        assertEquals(35,ThermalTools.calculate(signals,selected,MeasurementRegion.DEFAULT,
                ThermalTool.SURROUND,reader).primaryValue,0);
    }

    @Test public void resultCacheReadsEachRepeatedSignalOnceIncludingInvalidValues() {
        for(Cb360PointTemperature.Result result:new Cb360PointTemperature.Result[]{valid(20),invalid("等待参考"),null}) {
            int[] calls={0};
            ThermalTools.calculate(frame((short)20),CENTER,MeasurementRegion.DEFAULT,ThermalTool.REGION,
                    s->{ calls[0]++; return result; });
            assertEquals(1,calls[0]);
        }
    }

    @Test public void cacheOnlyConvertsRequestedSamplesAndIsScopedToOneCalculation() {
        short[] signals=new short[WIDTH*HEIGHT]; for(int i=0;i<signals.length;i++) signals[i]=(short)i;
        Set<Short> seen=new HashSet<>(); int[] calls={0};
        ThermalTools.Reader reader=s->{ calls[0]++; assertTrue(seen.add(s)); return valid(s); };
        ThermalTools.calculate(signals,60*WIDTH+90,new MeasurementRegion(10,10,12,12),ThermalTool.REGION,reader);
        assertEquals(15,calls[0]);
        Set<Short> expected=new HashSet<>();
        for(int index:new int[]{CENTER,60*WIDTH+90,52*WIDTH+90,68*WIDTH+90,60*WIDTH+98,60*WIDTH+82})
            expected.add((short)index);
        for(int y=10;y<=12;y++) for(int x=10;x<=12;x++) expected.add((short)(y*WIDTH+x));
        assertEquals(expected,seen);
        seen.clear();
        ThermalTools.calculate(signals,60*WIDTH+90,new MeasurementRegion(10,10,12,12),ThermalTool.REGION,reader);
        assertEquals(30,calls[0]);
    }

    @Test public void neverMutatesInputAndDoesNotShareSampleArraysBetweenSummaries() {
        short[] signals=frame((short)20),before=signals.clone();
        ThermalTools.Summary first=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,ThermalTool.REGION,IDENTITY);
        ThermalTools.Summary second=ThermalTools.calculate(signals,CENTER,MeasurementRegion.DEFAULT,ThermalTool.REGION,IDENTITY);
        assertArrayEquals(before,signals);
        assertNotSame(first.surrounding,second.surrounding); assertNotSame(first.regionSamples,second.regionSamples);
        first.surrounding[0]=null; first.regionSamples[0]=null;
        assertNotNull(second.surrounding[0]); assertNotNull(second.regionSamples[0]);
        signals[CENTER]=30; assertSample(second.center,60,45,20);
    }

    @Test public void rejectsInvalidFramesPointsAndMissingDependenciesBeforeReading() {
        ThermalTools.Reader never=s->{ fail("invalid request must not read any signal"); return valid(s); };
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(null,CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(new short[2],CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(frame((short)20),-1,MeasurementRegion.DEFAULT,ThermalTool.CENTER,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(frame((short)20),10800,MeasurementRegion.DEFAULT,ThermalTool.CENTER,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(frame((short)20),CENTER,null,ThermalTool.CENTER,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(frame((short)20),CENTER,MeasurementRegion.DEFAULT,null,never));
        assertThrows(IllegalArgumentException.class,()->ThermalTools.calculate(frame((short)20),CENTER,MeasurementRegion.DEFAULT,ThermalTool.CENTER,null));
    }
}
