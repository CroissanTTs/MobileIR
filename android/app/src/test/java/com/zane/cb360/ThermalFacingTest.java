package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ThermalFacingTest {
    @Test public void rearMountRetainsAllPreviouslyWorkingDirections() {
        int[] expected={90,0,270,180};
        for(int display=0;display<4;display++) {
            assertEquals(expected[display],PhoneOrientation.thermalRotation(90,display,ThermalFacing.OUTWARD));
            assertEquals(expected[display],PhoneOrientation.thermalRotation(90,display));
        }
    }
    @Test public void selfieMountCorrectsBothLandscapesWhileKeepingBothPortraits() {
        int[] expected={90,180,270,0};
        for(int display=0;display<4;display++)
            assertEquals("selfie display "+display,expected[display],PhoneOrientation.thermalRotation(90,display,ThermalFacing.SELFIE));
    }
    @Test public void asymmetricSensorCornersFollowTheConfirmedMountingDirection() {
        // Fixed sensor TL/TR/BL/BR IDs and independently specified displayed corners.
        // The selfie correction is a half-turn in either landscape, never a mirror.
        int[] source=new int[10800];source[0]=1;source[119]=2;source[89*120]=3;source[10799]=4;
        int[][] rear={{3,1,4,2},{1,2,3,4},{2,4,1,3},{4,3,2,1}};
        int[][] selfie={{3,1,4,2},{4,3,2,1},{2,4,1,3},{1,2,3,4}};
        for(ThermalFacing facing:ThermalFacing.values()) for(int display=0;display<4;display++) {
            DisplayOrientation map=new DisplayOrientation(PhoneOrientation.thermalRotation(90,display,facing));
            int[] image=map.rotatePixels(source);
            int[] corners={image[0],image[map.width()-1],image[(map.height()-1)*map.width()],image[10799]};
            assertArrayEquals(facing+" display "+display,(facing==ThermalFacing.SELFIE?selfie:rear)[display],corners);
            // A label and tap on every identifiable corner must still reference its original sensor pixel.
            for(int point:new int[]{0,119,89*120,10799}) {
                int[] drawn=map.toDisplay(point%120,point/120);
                assertEquals(source[point],image[drawn[1]*map.width()+drawn[0]]);
                assertArrayEquals(new int[]{point%120,point/120},map.toSensor(drawn[0],drawn[1]));
            }
        }
    }
    @Test public void allSavedMountingAnglesKeepPortraitCalibrationAndChangeOnlyLandscapeByHalfTurn() {
        for(int mount:new int[]{0,90,180,270}) for(int display=0;display<4;display++) {
            int rear=PhoneOrientation.thermalRotation(mount,display,ThermalFacing.OUTWARD);
            int selfie=PhoneOrientation.thermalRotation(mount,display,ThermalFacing.SELFIE);
            assertEquals(display%2==0?rear:(rear+180)%360,selfie);
        }
    }
    @Test public void absentOrUnknownPreferencePreservesOutwardBehaviour() {
        assertEquals(ThermalFacing.OUTWARD,ThermalFacing.fromPreference(null));
        assertEquals(ThermalFacing.OUTWARD,ThermalFacing.fromPreference("unknown"));
        assertEquals(ThermalFacing.SELFIE,ThermalFacing.fromPreference("SELFIE"));
        assertThrows(IllegalArgumentException.class,()->PhoneOrientation.thermalRotation(90,0,null));
    }
}
