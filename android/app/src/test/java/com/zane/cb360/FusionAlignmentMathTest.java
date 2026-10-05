package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class FusionAlignmentMathTest {
    @Test public void displayDragFollowsScreenAtEveryPhoneTurn() {
        double[][] expected={{.1,.2},{-.2,.1},{-.1,-.2},{.2,-.1}};
        for(int i=0;i<4;i++) assertArrayEquals(expected[i],FusionAlignmentMath.screenDelta(20,60,200,300,i*90),1e-7);
    }
    @Test public void nudgeIsOneThermalPixelAtCurrentImageAspect() {
        assertArrayEquals(new double[]{1d/120,0},FusionAlignmentMath.nudge(1,0,0,0),1e-7);
        assertArrayEquals(new double[]{0,1d/120},FusionAlignmentMath.nudge(1,0,0,90),1e-7);
        assertArrayEquals(new double[]{-1d/120,0},FusionAlignmentMath.nudge(1,0,180,180),1e-7);
        assertArrayEquals(new double[]{0,-1d/90},FusionAlignmentMath.nudge(1,0,90,270),1e-7);
    }
    @Test public void offsetClampNeverExceedsRegistrationLimits() {
        assertArrayEquals(new float[]{.5f,-.5f},FusionAlignmentMath.clampOffsets(.8,-.9),0);
        assertArrayEquals(new float[]{.123f,-.2f},FusionAlignmentMath.clampOffsets(.123,-.2),1e-6f);
    }
    @Test(expected=IllegalArgumentException.class) public void letterboxWithZeroImageAreaCannotBecomeInfiniteOffset() {
        FusionAlignmentMath.screenDelta(10,20,0,200,0);
    }
    @Test public void twoPickedPointsUseSameCompositionTransform() {
        int[] pixels=new int[12]; FusionMath.Rgb rgb=new FusionMath.Rgb(4,3,pixels,100,90,false,true);
        FusionSettings settings=new FusionSettings().withAlignment(.07f,-.09f,1.25f,0,false);
        for(int display:new int[]{0,90,180,270}) {
            int thermal=(90-display+360)%360;
            double[] rendered=FusionMath.rgbToDisplay(.35,.6,thermal,display,rgb,settings);
            double[] raw=FusionMath.displayToRgb(rendered[0],rendered[1],thermal,display,rgb,settings);
            assertArrayEquals(new double[]{.35,.6},raw,1e-7);
            double[] shift=FusionAlignmentMath.screenDelta(.5-rendered[0],.5-rendered[1],1,1,display);
            float[] offset=FusionAlignmentMath.clampOffsets(settings.offsetX+shift[0],settings.offsetY+shift[1]);
            FusionSettings moved=settings.withAlignment(offset[0],offset[1],settings.scale,settings.extraRotation,settings.mirror);
            assertArrayEquals(new double[]{.5,.5},FusionMath.rgbToDisplay(.35,.6,thermal,display,rgb,moved),1e-6);
        }
    }
    @Test public void pickedReferenceSurvivesWideCameraCoverCropAndExtraTurn() {
        FusionMath.Rgb rgb=new FusionMath.Rgb(16,9,new int[144],100,0,false,true);
        FusionSettings settings=new FusionSettings().withAlignment(-.12f,.16f,.8f,90,false);
        for(int display:new int[]{0,90,180,270}) {
            int thermal=(90-display+360)%360;
            for(double[] point:new double[][]{{.1,.2},{.5,.5},{.86,.73}}) {
                double[] screen=FusionMath.rgbToDisplay(point[0],point[1],thermal,display,rgb,settings);
                assertArrayEquals(point,FusionMath.displayToRgb(screen[0],screen[1],thermal,display,rgb,settings),1e-7);
            }
        }
    }
}
