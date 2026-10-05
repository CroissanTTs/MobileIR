package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneOrientationTest {
    @Test public void defaultMountCorrectsUprightInvertedAndBothLandscapeDirections() {
        assertEquals(90,PhoneOrientation.thermalRotation(90,0));
        assertEquals(0,PhoneOrientation.thermalRotation(90,1));
        assertEquals(270,PhoneOrientation.thermalRotation(90,2));
        assertEquals(180,PhoneOrientation.thermalRotation(90,3));
    }
    @Test public void everyMountAndScreenDirectionKeepsPixelsMarkerAndTouchAtTheSameSensorPoint() {
        int[] source=new int[10800]; for(int i=0;i<source.length;i++) source[i]=i;
        for(int mount:new int[]{0,90,180,270}) for(int screen=0;screen<4;screen++) {
            int angle=PhoneOrientation.thermalRotation(mount,screen);
            assertEquals((mount-screen*90+360)%360,angle);
            DisplayOrientation map=new DisplayOrientation(angle); int[] image=map.rotatePixels(source);
            for(int y=0;y<90;y++) for(int x=0;x<120;x++) {
                int[] marker=map.toDisplay(x,y);
                assertEquals(source[y*120+x],image[marker[1]*map.width()+marker[0]]);
                assertArrayEquals(new int[]{x,y},map.toSensor(marker[0],marker[1]));
            }
        }
    }
    @Test public void rejectsUnknownDisplayRotationAndNonQuarterTurnMount() {
        assertThrows(IllegalArgumentException.class,()->PhoneOrientation.thermalRotation(90,-1));
        assertThrows(IllegalArgumentException.class,()->PhoneOrientation.thermalRotation(90,4));
        assertThrows(IllegalArgumentException.class,()->PhoneOrientation.thermalRotation(45,0));
        assertEquals(270,PhoneOrientation.displayDegrees(3));
    }
    @Test public void changingScreenDirectionKeepsManualMeasurementIdentityAndCurrentFrame() {
        ThermalProcessor.Settings initial=new ThermalProcessor.Settings(.5f,false,90,4943,7);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],36.5f,null,5000,23,41,true,"{}",false,null,initial);
        for(int screen=0;screen<4;screen++) {
            ThermalProcessor.Settings turned=new ThermalProcessor.Settings(.5f,false,
                    PhoneOrientation.thermalRotation(90,screen),4943,7);
            assertTrue(initial.sameMeasurement(turned));
            assertTrue(frame.matchesSettings(turned));
        }
    }
    @Test public void validReadingsStayContinuousAcrossDisplayRotation() {
        MeasurementQuality quality=new MeasurementQuality();
        for(int i=0;i<=30;i++) quality.update(i*100,36.5f,7,null);
        for(int screen=0;screen<4;screen++) {
            ThermalProcessor.Settings turned=new ThermalProcessor.Settings(1f,true,
                    PhoneOrientation.thermalRotation(90,screen),5460,7);
            assertEquals(MeasurementQuality.State.STABLE,
                    quality.update(3100+screen*100,36.5f,turned.generation,null).state);
        }
    }
}
