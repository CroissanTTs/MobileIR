package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AlignmentJoystickMathTest {
    @Test public void restingThumbAndInvalidInputDoNotMove() {
        for(double[] input:new double[][]{{0,0},{.08,.08},{Double.NaN,0},{0,Double.POSITIVE_INFINITY}})
            assertArrayEquals(new double[]{0,0},AlignmentJoystickMath.step(input[0],input[1],50),0);
    }
    @Test public void pushFurtherForFastTravelWhileSmallPushAllowsSubpixelAdjustment() {
        double fine=AlignmentJoystickMath.step(.25,0,50)[0],fast=AlignmentJoystickMath.step(1,0,50)[0];
        assertTrue(fine>0 && fine<.1); assertEquals(2.25,fast,1e-9); assertTrue(fast>fine*20);
    }
    @Test public void diagonalAndOutsideDiscDoNotAccelerateBeyondFullSpeed() {
        double[] d=AlignmentJoystickMath.step(1,1,50),outside=AlignmentJoystickMath.step(100,0,50);
        assertEquals(2.25,Math.hypot(d[0],d[1]),1e-9); assertEquals(d[0],d[1],0);
        assertArrayEquals(new double[]{2.25,0},outside,1e-9);
    }
    @Test public void elapsedTimeDeterminesTravelAndStallDoesNotCatchUp() {
        assertEquals(AlignmentJoystickMath.step(1,0,40)[0],2*AlignmentJoystickMath.step(1,0,20)[0],1e-9);
        assertArrayEquals(AlignmentJoystickMath.step(1,0,100),AlignmentJoystickMath.step(1,0,2000),0);
        assertArrayEquals(new double[]{0,0},AlignmentJoystickMath.step(1,0,-1),0);
    }
    @Test public void oppositeDirectionsAreSymmetric() {
        assertEquals(-AlignmentJoystickMath.step(.7,0,50)[0],AlignmentJoystickMath.step(-.7,0,50)[0],0);
        assertEquals(-AlignmentJoystickMath.step(0,.7,50)[1],AlignmentJoystickMath.step(0,-.7,50)[1],0);
    }
    @Test public void screenRightIsPreservedAtAllDisplayOrientations() {
        double[] step=AlignmentJoystickMath.step(1,0,50);
        double[][] expected={{.025,0},{0,.025},{-.025,0},{0,-.025}};
        for(int display=0;display<360;display+=90)
            assertArrayEquals(expected[display/90],FusionAlignmentMath.screenDelta(step[0],step[1],90,120,display),1e-9);
    }
}
