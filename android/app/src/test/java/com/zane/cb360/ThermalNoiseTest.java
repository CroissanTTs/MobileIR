package com.zane.cb360;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

/** Deterministic signal replays, not a claim of reproducing a particular phone capture. */
public class ThermalNoiseTest {
    private static final int WIDTH=120,HEIGHT=90,PIXELS=WIDTH*HEIGHT;

    @Test public void flatNoiseDoesNotBecomeStrongColourVariationWithEnhancementOnOrOff() {
        short[] source=noise(360,1000),before=source.clone();
        for(boolean detail:new boolean[]{false,true}) {
            int[] image=render(new ThermalRenderer(),source,detail,0);
            assertTrue("Flat noise gray SD: "+standardDeviation(image),standardDeviation(image)<=25);
        }
        assertArrayEquals(before,source);
    }

    @Test public void weakLargeContourRemainsVisibleAfterNoiseSuppression() {
        short[] source=noise(360,1000);
        addRectangle(source,50,35,20,20,5);
        int[] image=render(new ThermalRenderer(),source,true,0);
        double contrast=rectangleMean(image,52,37,16,16)-ringMean(image,45,30,30,30,50,35,20,20);
        assertTrue("Weak contour contrast: "+contrast,contrast>=20);
    }

    @Test public void weakThreeByThreeTargetIsNotErased() {
        short[] source=noise(360,1000);
        addRectangle(source,58,43,3,3,5);
        int[] image=render(new ThermalRenderer(),source,true,0);
        double contrast=rectangleMean(image,58,43,3,3)-ringMean(image,54,39,11,11,58,43,3,3);
        assertTrue("Small weak target contrast: "+contrast,contrast>=15);
    }

    @Test public void isolatedStrongHotPixelSurvivesDisplayFiltering() {
        short[] source=noise(360,1000); source[45*WIDTH+60]+=25;
        int[] image=render(new ThermalRenderer(),source,true,0);
        double contrast=gray(image[45*WIDTH+60])-ringMean(image,58,43,5,5,60,45,1,1);
        assertTrue("Single hot pixel contrast: "+contrast,contrast>=40);
    }

    @Test public void thinStrongHotLineSurvivesDisplayFiltering() {
        short[] source=noise(360,1000); addRectangle(source,60,30,1,25,25);
        int[] image=render(new ThermalRenderer(),source,true,0);
        double contrast=rectangleMean(image,60,32,1,21)-rectangleMean(image,55,32,3,21);
        assertTrue("Thin line contrast: "+contrast,contrast>=40);
    }

    @Test public void continuousFramesDoNotAddPixelHistoryToSpatialNoiseReduction() {
        ThermalDisplayFilter continuous=new ThermalDisplayFilter();
        for(int frame=0;frame<24;frame++) {
            short[] source=noise(360+frame,1000);
            ThermalDisplayFilter.Result actual=continuous.apply(source,true,frame*40L);
            ThermalDisplayFilter.Result fresh=new ThermalDisplayFilter().apply(source,true,frame*40L);
            assertArrayEquals("frame="+frame,fresh.signal,actual.signal,0);
            assertFalse(actual.historyUsed);
        }
    }

    @Test public void aRemovedWeakObjectHasNoJavaPixelCarryOnTheFirstNewFrame() {
        short[] current=noise(360,1000),old=current.clone(); addRectangle(old,50,35,20,20,3);
        for(int interval:new int[]{10,40,100}) {
            ThermalDisplayFilter filter=new ThermalDisplayFilter();
            for(int frame=0;frame<=10;frame++) filter.apply(old,true,frame*(long)interval);
            ThermalDisplayFilter.Result actual=filter.apply(current,true,11L*interval);
            ThermalDisplayFilter.Result fresh=new ThermalDisplayFilter().apply(current,true,11L*interval);
            assertArrayEquals("interval="+interval,fresh.signal,actual.signal,0);
            assertFalse(actual.historyUsed);
        }
    }

    @Test public void movingStrongTargetDoesNotLeaveAHotGhostOrDelayTheNewTarget() {
        short[] background=noise(360,1000),old=background.clone(),current=background.clone();
        addRectangle(old,20,35,10,10,25); addRectangle(current,80,35,10,10,25);
        ThermalRenderer renderer=warm(old,true);
        int[] actual=render(renderer,current,true,120);
        int[] fresh=render(new ThermalRenderer(),current,true,120);
        assertTrue(rectangleMean(actual,22,37,6,6)-rectangleMean(fresh,22,37,6,6)<=5);
        assertTrue(rectangleMean(fresh,82,37,6,6)-rectangleMean(actual,82,37,6,6)<=10);
    }

    @Test public void movingWeakTargetHasNoPersistentGhostAfterTwoFrames() {
        short[] background=noise(360,1000),old=background.clone(),current=background.clone();
        addRectangle(old,20,35,10,10,3); addRectangle(current,80,35,10,10,3);
        ThermalRenderer renderer=warm(old,true);
        render(renderer,current,true,120);
        int[] actual=render(renderer,current,true,160);
        int[] fresh=render(new ThermalRenderer(),current,true,160);
        double ghost=rectangleMean(actual,22,37,6,6)-rectangleMean(fresh,22,37,6,6);
        assertTrue("Weak target old-position residual: "+ghost,ghost<=6);
        double missed=rectangleMean(fresh,82,37,6,6)-rectangleMean(actual,82,37,6,6);
        assertTrue("Weak target delayed contrast: "+missed,missed<=10);
    }

    @Test public void largeSceneMeanShiftAdaptsWithinTwoFrames() {
        assertSceneAdaptation(noise(360,1000),noise(361,2000));
    }

    @Test public void largeSceneSpanExpansionAdaptsWithinTwoFrames() {
        assertSceneAdaptation(noise(360,1000),wideScene());
    }

    @Test public void largeSceneSpanContractionAdaptsWithinTwoFrames() {
        assertSceneAdaptation(wideScene(),noise(360,1000));
    }

    @Test public void twoHundredMillisecondGapClearsWindowAndHistory() {
        short[] current=noise(361,1000);
        ThermalRenderer renderer=warm(noise(360,1000),true);
        assertArrayEquals(render(new ThermalRenderer(),current,true,280),render(renderer,current,true,280));
    }

    @Test public void backwardClockClearsWindowAndHistory() {
        short[] current=noise(361,1000);
        ThermalRenderer renderer=warm(noise(360,1000),true);
        assertArrayEquals(render(new ThermalRenderer(),current,true,79),render(renderer,current,true,79));
    }

    @Test public void explicitResetClearsWindowAndHistoryForCalibrationContextChanges() {
        short[] current=noise(361,1000);
        ThermalRenderer renderer=warm(noise(360,1000),true); renderer.reset();
        assertArrayEquals(render(new ThermalRenderer(),current,true,120),render(renderer,current,true,120));
    }

    @Test public void rawAndCorrectedSourcesCannotShareFilterHistory() {
        short[] old=noise(360,1000),current=noise(361,1000),raw=raw(current),before=raw.clone();
        ThermalRenderer renderer=warm(old,true);
        assertArrayEquals(new ThermalRenderer().renderFrame(raw,null,ThermalPalette.WHITE_HOT,true,120),
                renderer.renderFrame(raw,null,ThermalPalette.WHITE_HOT,true,120));
        assertArrayEquals(render(new ThermalRenderer(),old,true,160),render(renderer,old,true,160));
        assertArrayEquals(before,raw);
    }

    @Test public void changingEnhancementStateClearsWindowAndHistoryInBothDirections() {
        short[] old=noise(360,1000),current=noise(361,1000);
        for(boolean enabled:new boolean[]{false,true}) {
            ThermalRenderer renderer=warm(old,!enabled);
            assertArrayEquals(render(new ThermalRenderer(),current,enabled,120),render(renderer,current,enabled,120));
        }
    }

    @Test public void uniformNegativeFrameKeepsEdgesAndCornersUniform() {
        short[] source=new short[PIXELS]; Arrays.fill(source,(short)-3000);
        int[] image=render(new ThermalRenderer(),source,true,0);
        for(int colour:image) assertEquals(image[0],colour);
    }

    @Test public void negativeSignalsAndShortExtremesRemainFiniteWithoutModifyingMeasurementInput() {
        short[] source=new short[PIXELS];
        for(int i=0;i<source.length;i++) source[i]=(short)(-500+i%1000);
        source[0]=Short.MIN_VALUE; source[1]=Short.MAX_VALUE;
        short[] before=source.clone(); ThermalRenderer renderer=new ThermalRenderer();
        int[] image=render(renderer,source,true,0);
        assertEquals(PIXELS,image.length);
        assertFalse(Float.isNaN(renderer.windowLow())); assertFalse(Float.isInfinite(renderer.windowLow()));
        assertFalse(Float.isNaN(renderer.windowHigh())); assertFalse(Float.isInfinite(renderer.windowHigh()));
        assertTrue(renderer.windowHigh()>renderer.windowLow());
        for(int colour:image) assertEquals(255,colour>>>24);
        assertArrayEquals(before,source);
    }

    private static void assertSceneAdaptation(short[] old,short[] current) {
        ThermalRenderer renderer=warm(old,true),fresh=new ThermalRenderer();
        int[] expected=render(fresh,current,true,120);
        render(renderer,current,true,120);
        int[] actual=render(renderer,current,true,160);
        double rms=Math.sqrt(meanSquareDifference(expected,actual));
        assertTrue("Scene adaptation gray RMS: "+rms,rms<=1);
        float tolerance=(fresh.windowHigh()-fresh.windowLow())*.1f;
        assertEquals(fresh.windowLow(),renderer.windowLow(),tolerance);
        assertEquals(fresh.windowHigh(),renderer.windowHigh(),tolerance);
    }

    private static ThermalRenderer warm(short[] source,boolean detail) {
        ThermalRenderer renderer=new ThermalRenderer();
        render(renderer,source,detail,0); render(renderer,source,detail,40); render(renderer,source,detail,80);
        return renderer;
    }
    private static int[] render(ThermalRenderer renderer,short[] source,boolean detail,long now) {
        return renderer.renderFrame(null,source,ThermalPalette.WHITE_HOT,detail,now);
    }
    private static short[] noise(long seed,int center) {
        Random random=new Random(seed); short[] result=new short[PIXELS];
        for(int i=0;i<result.length;i++) result[i]=(short)(center+random.nextInt(5)-2);
        return result;
    }
    private static short[] wideScene() {
        short[] result=new short[PIXELS];
        for(int i=0;i<result.length;i++) result[i]=(short)(501+i%1000);
        return result;
    }
    private static short[] raw(short[] visible) {
        short[] result=new short[PIXELS+240]; Arrays.fill(result,0,240,Short.MAX_VALUE);
        System.arraycopy(visible,0,result,240,visible.length); return result;
    }
    private static void addRectangle(short[] source,int x,int y,int width,int height,int signal) {
        for(int row=y;row<y+height;row++) for(int column=x;column<x+width;column++) source[row*WIDTH+column]+=signal;
    }
    private static int gray(int colour) { return colour&255; }
    private static double rectangleMean(int[] image,int x,int y,int width,int height) {
        double sum=0;
        for(int row=y;row<y+height;row++) for(int column=x;column<x+width;column++) sum+=gray(image[row*WIDTH+column]);
        return sum/(width*height);
    }
    private static double ringMean(int[] image,int x,int y,int width,int height,int innerX,int innerY,int innerWidth,int innerHeight) {
        double sum=0; int count=0;
        for(int row=y;row<y+height;row++) for(int column=x;column<x+width;column++) {
            if(column>=innerX && column<innerX+innerWidth && row>=innerY && row<innerY+innerHeight) continue;
            sum+=gray(image[row*WIDTH+column]); count++;
        }
        return sum/count;
    }
    private static double standardDeviation(int[] image) {
        double sum=0,squares=0;
        for(int colour:image) { double value=gray(colour); sum+=value; squares+=value*value; }
        return Math.sqrt(Math.max(0,squares/image.length-Math.pow(sum/image.length,2)));
    }
    private static double meanSquareDifference(int[] a,int[] b) {
        double squares=0;
        for(int i=0;i<a.length;i++) { double delta=gray(a[i])-gray(b[i]); squares+=delta*delta; }
        return squares/a.length;
    }
}
