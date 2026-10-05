package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;

public class DisplayOrientationTest {
    @Test public void ninetyDegreeCornersMatchClockwiseImageDirection() {
        DisplayOrientation d=new DisplayOrientation(90);
        assertEquals(90,d.width()); assertEquals(120,d.height());
        assertArrayEquals(new int[]{89,0},d.toDisplay(0,0));
        assertArrayEquals(new int[]{89,119},d.toDisplay(119,0));
        assertArrayEquals(new int[]{0,0},d.toDisplay(0,89));
        assertArrayEquals(new int[]{0,119},d.toDisplay(119,89));
    }
    @Test public void everyDisplayedPixelAndTouchReturnsTheSameSensorMeasurement() {
        int[] source=new int[10800]; for(int i=0;i<source.length;i++) source[i]=i;
        int[] before=source.clone();
        for(int angle:new int[]{0,90,180,270}) {
            DisplayOrientation d=new DisplayOrientation(angle); int[] image=d.rotatePixels(source);
            for(int y=0;y<90;y++) for(int x=0;x<120;x++) {
                int[] screen=d.toDisplay(x,y);
                assertArrayEquals(new int[]{x,y},d.toSensor(screen[0],screen[1]));
                assertEquals(source[y*120+x],image[screen[1]*d.width()+screen[0]]);
            }
        }
        assertArrayEquals(before,source);
    }
    @Test public void refusesUnsupportedAngleAndOutOfBoundsTouch() {
        assertThrows(IllegalArgumentException.class,()->new DisplayOrientation(45));
        DisplayOrientation d=new DisplayOrientation(90);
        assertThrows(IllegalArgumentException.class,()->d.toSensor(90,0));
        assertThrows(IllegalArgumentException.class,()->d.rotatePixels(new int[100]));
    }
}
