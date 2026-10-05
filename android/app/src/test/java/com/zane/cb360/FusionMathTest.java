package com.zane.cb360;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class FusionMathTest {
    private int[] heat(int colour) { int[] pixels=new int[10800]; Arrays.fill(pixels,colour); return pixels; }
    private FusionMath.Rgb rgb(int colour,long time) { int[] pixels=new int[12]; Arrays.fill(pixels,colour); return new FusionMath.Rgb(4,3,pixels,time,0,false,true); }
    @Test public void pureThermalNeverNeedsOrUsesCamera() {
        FusionImage image=FusionMath.compose(heat(0xff123456),90,0,100,null,new FusionSettings(),100);
        assertFalse(image.rgbUsed); assertEquals(90,image.width); assertEquals(120,image.height);
        assertEquals(0xff123456,image.pixels[0]);
    }
    @Test public void staleFutureAndUnpairedRgbFallsBackToThermal() {
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND);
        for(long time:new long[]{100,1300,800}) {
            FusionImage image=FusionMath.compose(heat(0xff123456),0,0,1100,rgb(0xffabcdef,time),settings,1200);
            assertFalse(image.rgbUsed); assertEquals(0xff123456,image.pixels[0]); assertNotNull(image.status);
        }
    }
    @Test public void opacityEndpointsAndSourceOwnershipAreExact() {
        int[] source=heat(0xff123456),before=source.clone(); FusionMath.Rgb rgb=rgb(0xffabcdef,100);
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND);
        assertEquals(0xff123456,FusionMath.compose(source,0,0,100,rgb,settings.withMix(0),100).pixels[100]);
        assertEquals(0xffabcdef,FusionMath.compose(source,0,0,100,rgb,settings.withMix(100),100).pixels[100]);
        assertArrayEquals(before,source); assertEquals(0xffabcdef,rgb.pixels[0]);
    }
    @Test public void alignmentMovesCameraOverlayWithoutMovingThermalCoordinates() {
        int[] pixels=new int[12]; Arrays.fill(pixels,0xff000000); pixels[1*4+2]=0xffffffff;
        FusionMath.Rgb rgb=new FusionMath.Rgb(4,3,pixels,100,0,false,true);
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND).withMix(100);
        FusionImage shifted=FusionMath.compose(heat(0xff123456),0,0,100,rgb,settings.withAlignment(.25f,0,1,0,false),100);
        assertTrue((shifted.pixels[shifted.height/2*shifted.width+3*shifted.width/4]&255)>100);
        assertEquals(0xff123456,shifted.pixels[shifted.height/2*shifted.width]);
    }
    @Test public void phoneRotationMovesBothSourcesAndKeepsNaturalAlignment() {
        int[] pixels={0xffff0000,0xff00ff00,0xff0000ff,0xffffffff};
        FusionMath.Rgb rgb=new FusionMath.Rgb(2,2,pixels,100,0,false,true);
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND).withMix(100).withAlignment(.05f,-.05f,1.1f,0,false);
        FusionImage portrait=FusionMath.compose(heat(0xff123456),90,0,100,rgb,settings,100);
        FusionImage landscape=FusionMath.compose(heat(0xff123456),0,90,100,rgb,settings,100);
        assertEquals(portrait.width,landscape.height); assertEquals(portrait.height,landscape.width);
        for(int y=20;y<portrait.height-20;y+=41) for(int x=20;x<portrait.width-20;x+=37)
            assertEquals(portrait.pixels[y*portrait.width+x],landscape.pixels[(portrait.width-1-x)*landscape.width+y]);
    }
    @Test public void flatRgbDoesNotInventEdgesAndSharpEdgesRemainVisible() {
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.EDGES).withMix(100);
        FusionImage flat=FusionMath.compose(heat(0xff123456),0,0,100,rgb(0xff808080,100),settings,100);
        for(int c:flat.pixels) assertEquals(0xff123456,c);
        int[] source=new int[120*90]; for(int y=0;y<90;y++) for(int x=0;x<120;x++) source[y*120+x]=x<60?0xff000000:0xffffffff;
        FusionImage edge=FusionMath.compose(heat(0xff123456),0,0,100,new FusionMath.Rgb(120,90,source,100,0,false,true),settings,100);
        assertNotEquals(0xff123456,edge.pixels[edge.height/2*edge.width+edge.width/2]);
        assertEquals(0xff123456,edge.pixels[edge.height/2*edge.width+20]);
    }
    @Test public void frozenCompositeKeepsItsOriginalRgbPairAndReportsArrivalTimeUncertainty() {
        FusionMath.Rgb rgb=new FusionMath.Rgb(4,3,new int[12],120,0,false,false);
        FusionImage frozen=FusionMath.compose(heat(0xff123456),0,0,100,rgb,new FusionSettings().withMode(FusionSettings.Mode.BLEND),130);
        int[] before=frozen.pixels.clone();
        FusionMath.compose(heat(0xff000000),0,0,200,rgb(0xffffffff,210),new FusionSettings().withMode(FusionSettings.Mode.BLEND),220);
        assertArrayEquals(before,frozen.pixels); assertEquals(100,frozen.thermalTime); assertEquals(120,frozen.rgbTime);
        assertFalse(frozen.timestampReliable); assertEquals(20,frozen.timeDifferenceMs);
    }
    @Test public void changingAlignmentClearsManualConfirmationButAppearanceDoesNot() {
        FusionSettings aligned=new FusionSettings().confirmed(true);
        assertTrue(aligned.withMix(30).aligned); assertTrue(aligned.withMode(FusionSettings.Mode.EDGES).aligned);
        assertFalse(aligned.withAlignment(.1f,0,1,0,false).aligned);
        assertThrows(IllegalArgumentException.class,()->aligned.withAlignment(0,0,0,0,false));
        assertThrows(IllegalArgumentException.class,()->aligned.withMix(101));
    }
    @Test public void front270AsymmetricCornersRemainNaturalWithoutExtraMirror() {
        // Independent corner oracle for sensor rotation plus display turn, without selfie mirroring.
        // Raw corners TL/TR/BL/BR = red/green/blue/white. No production transform creates this table.
        int red=0xffff0000,green=0xff00ff00,blue=0xff0000ff,white=0xffffffff;
        int[] pixels={red,red,green,green,red,red,green,green,blue,blue,white,white};
        int[][] expected={{blue,red,white,green},{red,green,blue,white},{green,white,red,blue},{white,blue,green,red}};
        FusionMath.Rgb front=new FusionMath.Rgb(4,3,pixels,100,270,true,true);
        FusionSettings settings=new FusionSettings().withMode(FusionSettings.Mode.BLEND).withMix(100);
        for(int i=0;i<4;i++) {
            int display=i*90,thermal=(90-display+360)%360;
            FusionImage image=FusionMath.compose(heat(0xff123456),thermal,display,100,front,settings,100);
            int[] corners={image.pixels[0],image.pixels[image.width-1],image.pixels[(image.height-1)*image.width],image.pixels[image.pixels.length-1]};
            assertArrayEquals("front display "+display,expected[i],corners);
        }
    }
    @Test public void frontPickedCoordinatesStayInverseWithCropOffsetsAndManualMirror() {
        for(int sensor:new int[]{0,90,180,270}) for(int display:new int[]{0,90,180,270}) for(boolean flip:new boolean[]{false,true}) {
            FusionMath.Rgb front=new FusionMath.Rgb(16,9,new int[144],100,sensor,true,true);
            FusionSettings settings=new FusionSettings().withAlignment(.07f,-.09f,1.3f,90,flip);
            int thermal=(90-display+360)%360;
            double[] shown=FusionMath.rgbToDisplay(.23,.61,thermal,display,front,settings);
            assertArrayEquals(new double[]{.23,.61},FusionMath.displayToRgb(shown[0],shown[1],thermal,display,front,settings),1e-7);
        }
    }
}
