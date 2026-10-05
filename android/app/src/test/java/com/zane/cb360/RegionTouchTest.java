package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;

public final class RegionTouchTest {
    @Test public void reversedDragRemainsInclusiveAtEveryRotation() {
        for(int rotation:new int[]{0,90,180,270}) {
            DisplayOrientation orientation=new DisplayOrientation(rotation);
            int[] first=orientation.toDisplay(30,22),last=orientation.toDisplay(89,67);
            assertArrayEquals("rotation="+rotation,new int[]{30,22,89,67},
                    RegionTouch.sensorBounds(orientation,last[0],last[1],first[0],first[1]));
        }
    }
    @Test public void entireRotatedImageMapsToSensorEdges() {
        for(int rotation:new int[]{0,90,180,270}) {
            DisplayOrientation orientation=new DisplayOrientation(rotation);
            assertArrayEquals(new int[]{0,0,119,89},RegionTouch.sensorBounds(orientation,0,0,orientation.width()-1,orientation.height()-1));
        }
    }
    @Test public void tapExpandsToThreePixelsForNineDistinctSamples() {
        DisplayOrientation orientation=new DisplayOrientation(270);
        int[] displayed=orientation.toDisplay(10,80);
        assertArrayEquals(new int[]{9,79,11,81},RegionTouch.sensorBounds(orientation,displayed[0],displayed[1],displayed[0],displayed[1]));
    }
    @Test public void tapsAtSensorCornersStayWithinBoundsAtEveryRotation() {
        for(int rotation:new int[]{0,90,180,270}) {
            DisplayOrientation orientation=new DisplayOrientation(rotation);
            int[] first=orientation.toDisplay(0,0),last=orientation.toDisplay(119,89);
            assertArrayEquals(new int[]{0,0,2,2},RegionTouch.sensorBounds(orientation,first[0],first[1],first[0],first[1]));
            assertArrayEquals(new int[]{117,87,119,89},RegionTouch.sensorBounds(orientation,last[0],last[1],last[0],last[1]));
        }
    }
}
