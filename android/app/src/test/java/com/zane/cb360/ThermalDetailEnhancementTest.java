package com.zane.cb360;

import java.util.Random;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

/** Signal-controlled replays; they do not establish far-field performance on a phone. */
public class ThermalDetailEnhancementTest {
    private static final int WIDTH=120,HEIGHT=90;

    @Test public void flatRandomNoiseIsReducedBeforeColourGain() {
        short[] source=scene(0,0),before=source.clone();
        ThermalDisplayFilter.Result filtered=new ThermalDisplayFilter().apply(source,true,0);
        assertTrue("Flat signal RMSE="+signalRmse(filtered.signal),signalRmse(filtered.signal)<=.65);
        int[] image=render(source);
        assertTrue("Flat display SD="+noise(image),noise(image)<=10);
        assertArrayEquals(before,source);
    }

    @Test public void noiseFloorAppliesToTheActualSmoothedWindowOnTheNextFrame() {
        short[] uniform=new short[WIDTH*HEIGHT]; Arrays.fill(uniform,(short)1000);
        for(boolean detail:new boolean[]{false,true}) {
            ThermalRenderer renderer=new ThermalRenderer();
            renderer.renderFrame(null,uniform,ThermalPalette.WHITE_HOT,detail,0,false);
            int[] image=renderer.renderFrame(null,scene(0,0),ThermalPalette.WHITE_HOT,detail,40,false);
            float actual=renderer.windowHigh()-renderer.windowLow(),floor=Math.max(8,12*renderer.noiseSigma());
            assertTrue("detail="+detail+" actual span="+actual+" current floor="+floor,actual>=floor);
            assertTrue("Noise transition display SD="+noise(image),noise(image)<=25);
        }
    }

    @Test public void aLockedWindowStillPreservesItsBoundsWhenTheNoiseFloorRises() {
        short[] uniform=new short[WIDTH*HEIGHT]; Arrays.fill(uniform,(short)1000);
        ThermalRenderer renderer=new ThermalRenderer();
        renderer.renderFrame(null,uniform,ThermalPalette.WHITE_HOT,true,0,true);
        float low=renderer.windowLow(),high=renderer.windowHigh();
        renderer.renderFrame(null,scene(0,0),ThermalPalette.WHITE_HOT,true,40,true);
        assertEquals(low,renderer.windowLow(),0); assertEquals(high,renderer.windowHigh(),0);
        assertTrue(high-low<12*renderer.noiseSigma());
    }

    @Test public void threeSignalWeakContourHasImprovedContrastToNoiseWithoutShrinkingNoiseFloor() {
        assertContour(20,3,5,40);
    }

    @Test public void fiveSignalWeakContourHasImprovedContrastToNoiseWithoutShrinkingNoiseFloor() {
        assertContour(20,5,8,65);
    }

    @Test public void weakThreeByThreeTargetsRetainContrastWhileBackgroundNoiseFalls() {
        assertContour(3,3,4,30);
        assertContour(3,5,6.5,55);
    }

    @Test public void coherentSmallContourGetsLocalContrastWithoutBoostingAFlatWall() {
        assertContour(3,3,6,40);
        assertTrue(noise(render(scene(0,0)))<=10);
    }

    @Test public void noiseReductionIsNotLimitedToOneRandomSeed() {
        for(int seed=360;seed<392;seed++) {
            Random random=new Random(seed); short[] source=new short[WIDTH*HEIGHT];
            for(int i=0;i<source.length;i++) source[i]=(short)(1000+random.nextInt(5)-2);
            assertTrue("seed="+seed+" display SD="+noise(render(source)),noise(render(source))<=10);
        }
    }

    @Test public void coldContoursAndSmallTargetsAlsoRetainTheirSign() {
        assertContour(20,-3,5,40); assertContour(20,-5,8,65);
        assertContour(3,-3,4,30); assertContour(3,-5,6.5,55);
    }

    @Test public void weakOnePixelLinesHaveHigherContrastToNoiseAndRemainVisible() {
        for(int amount:new int[]{3,5}) {
            short[] source=scene(0,0); rectangle(source,60,30,1,25,amount);
            int[] image=render(source);
            double contrast=mean(image,60,32,1,21)-mean(image,5,5,30,75);
            assertTrue("Weak line contrast="+contrast,contrast>=amount*7);
            assertTrue("Weak line CNR="+contrast/noise(image),contrast/noise(image)>=(amount==3?3.5:8));
        }
    }

    @Test public void localContrastCannotGrowAnIsolatedHotPixelIntoAHalo() {
        short[] flat=new short[WIDTH*HEIGHT]; Arrays.fill(flat,(short)1000);
        short[] point=flat.clone(); point[45*WIDTH+60]+=25;
        int[] expected=render(flat),actual=render(point);
        for(int i=0;i<actual.length;i++) if(i!=45*WIDTH+60) assertEquals("pixel="+i,expected[i],actual[i]);
        assertTrue((actual[45*WIDTH+60]&255)>(expected[45*WIDTH+60]&255));
    }

    @Test public void enhancementDoesNotLeaveAPersistentMovingSmallTarget() {
        short[] old=scene(0,0),current=old.clone();
        rectangle(old,20,35,3,3,5); rectangle(current,80,35,3,3,5);
        ThermalRenderer continuous=new ThermalRenderer();
        for(long now:new long[]{0,40,80}) continuous.renderFrame(null,old,ThermalPalette.WHITE_HOT,true,now);
        continuous.renderFrame(null,current,ThermalPalette.WHITE_HOT,true,120);
        int[] actual=continuous.renderFrame(null,current,ThermalPalette.WHITE_HOT,true,160),fresh=render(current);
        double ghost=mean(actual,20,35,3,3)-mean(fresh,20,35,3,3);
        double missed=mean(fresh,80,35,3,3)-mean(actual,80,35,3,3);
        assertTrue("Old target ghost="+ghost,ghost<=6);
        assertTrue("New target delay="+missed,missed<=10);
    }

    @Test public void disabledEnhancementIsAnExactSignalCopyAndHasNoHistory() {
        short[] source=scene(20,3);
        ThermalDisplayFilter filter=new ThermalDisplayFilter(); filter.apply(source,true,0);
        ThermalDisplayFilter.Result raw=filter.apply(source,false,40);
        for(int i=0;i<source.length;i++) assertEquals(source[i],raw.signal[i],0);
        assertFalse(raw.historyUsed);
    }

    private static void assertContour(int size,int target,double minimumCnr,double minimumContrast) {
        short[] source=scene(size,target),before=source.clone();
        ThermalRenderer renderer=new ThermalRenderer();
        int[] image=renderer.renderFrame(null,source,ThermalPalette.WHITE_HOT,true,0);
        int inset=size==20?2:0,side=size-2*inset;
        double contrast=Math.signum(target)*(mean(image,60-size/2+inset,45-size/2+inset,side,side)-mean(image,5,5,30,75));
        double cnr=contrast/noise(image);
        assertTrue("size="+size+" target="+target+" CNR="+cnr,cnr>=minimumCnr);
        assertTrue("Target contrast="+contrast,contrast>=minimumContrast);
        assertTrue(renderer.windowHigh()-renderer.windowLow()>=12*renderer.noiseSigma()-.001f);
        assertArrayEquals(before,source);
    }
    private static short[] scene(int size,int target) {
        Random random=new Random(360); short[] source=new short[WIDTH*HEIGHT];
        for(int i=0;i<source.length;i++) source[i]=(short)(1000+random.nextInt(5)-2);
        rectangle(source,60-size/2,45-size/2,size,size,target); return source;
    }
    private static void rectangle(short[] source,int x,int y,int w,int h,int amount) {
        for(int yy=y;yy<y+h;yy++) for(int xx=x;xx<x+w;xx++) source[yy*WIDTH+xx]+=amount;
    }
    private static int[] render(short[] source) { return new ThermalRenderer().renderFrame(null,source,ThermalPalette.WHITE_HOT,true,0); }
    private static double mean(int[] image,int x,int y,int w,int h) {
        double sum=0; for(int yy=y;yy<y+h;yy++) for(int xx=x;xx<x+w;xx++) sum+=image[yy*WIDTH+xx]&255;
        return sum/(w*h);
    }
    private static double noise(int[] image) {
        double mean=mean(image,5,5,30,75),sum=0;
        for(int y=5;y<80;y++) for(int x=5;x<35;x++) { double d=(image[y*WIDTH+x]&255)-mean; sum+=d*d; }
        return Math.sqrt(sum/2250);
    }
    private static double signalRmse(float[] signal) {
        double sum=0; for(int y=5;y<80;y++) for(int x=5;x<35;x++) { double d=signal[y*WIDTH+x]-1000; sum+=d*d; }
        return Math.sqrt(sum/2250);
    }
}
