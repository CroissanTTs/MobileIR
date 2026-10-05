package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
public class NaturalCameraCoordinatesTest {
    @Test public void frontAndBackSensorSignsYieldTheSameNaturalTargetWithoutReflection() {
        for(int sensor:new int[]{0,90,180,270})for(int display:new int[]{0,90,180,270}) {
            FusionMath.Rgb front=new FusionMath.Rgb(120,90,new int[10800],100,(360-sensor)%360,true,true),back=new FusionMath.Rgb(120,90,new int[10800],100,sensor,false,true);
            FusionSettings s=new FusionSettings().withAlignment(.1f,-.05f,1.2f,90,false);
            assertArrayEquals(FusionMath.displayToRgb(.2,.7,90,display,back,s),FusionMath.displayToRgb(.2,.7,90,display,front,s),.000001);
            assertArrayEquals(FusionMath.rgbToDisplay(.2,.7,90,display,back,s),FusionMath.rgbToDisplay(.2,.7,90,display,front,s),.000001);
        }
    }
    @Test public void manualMirrorOnlyControlsNaturalHorizontalReflection() {
        for(boolean front:new boolean[]{false,true}) {
            FusionMath.Rgb rgb=new FusionMath.Rgb(120,90,new int[10800],100,0,front,true);FusionSettings normal=new FusionSettings();
            assertEquals(.2,FusionMath.displayToRgb(.2,.7,0,0,rgb,normal)[0],.000001);
            assertEquals(.8,FusionMath.displayToRgb(.2,.7,0,0,rgb,normal.withAlignment(0,0,1,0,true))[0],.000001);
        }
    }

    @Test public void selfMountedRigidCamerasKeepTheSameTargetDuringPhoneRotation() {
        // Independent oracle: changing sensor content, CB mount CW90, portrait RGB sensor0.
        double[][] rgbTargets={{.2,.7},{.7,.8},{.8,.3},{.3,.2}};
        double[][] thermalTargets={{.7,.8},{.8,.3},{.3,.2},{.2,.7}};
        FusionMath.Rgb rgb=new FusionMath.Rgb(90,120,new int[10800],100,0,true,true);
        FusionSettings s=new FusionSettings().withFacing(ThermalFacing.SELFIE);
        for(int n=0;n<4;n++) {
            int display=n*90,thermal=(90+display)%360;
            assertArrayEquals(new double[]{.2,.7},turn(thermalTargets[n],thermal),1e-7);
            assertArrayEquals(new double[]{.2,.7},FusionMath.rgbToDisplay(rgbTargets[n][0],rgbTargets[n][1],thermal,display,rgb,s),1e-7);
            assertArrayEquals(rgbTargets[n],FusionMath.displayToRgb(.2,.7,thermal,display,rgb,s),1e-7);
        }
    }
    @Test public void selfJoystickOffsetsMoveCameraInTheRequestedScreenDirection() {
        FusionMath.Rgb rgb=new FusionMath.Rgb(90,120,new int[10800],100,0,true,true);
        for(int display:new int[]{0,90,180,270}) {
            int thermal=(90+display)%360; FusionSettings s=new FusionSettings().withFacing(ThermalFacing.SELFIE).withAlignment(.03f,-.02f,1.2f,0,false);
            double[] before=FusionMath.rgbToDisplay(.35,.6,thermal,display,rgb,s);
            double[] shift=FusionAlignmentMath.screenDelta(.08,-.04,1,1,(360-display)%360);
            FusionSettings moved=s.withAlignment(s.offsetX+(float)shift[0],s.offsetY+(float)shift[1],s.scale,s.extraRotation,s.mirror);
            assertArrayEquals(new double[]{before[0]+.08,before[1]-.04},FusionMath.rgbToDisplay(.35,.6,thermal,display,rgb,moved),1e-6);
        }
    }
    @Test public void facingSurvivesAllRegistrationChanges() {
        FusionSettings s=new FusionSettings().withFacing(ThermalFacing.SELFIE).withMode(FusionSettings.Mode.BLEND).withMix(60).withAlignment(.1f,.2f,1.1f,90,true).confirmed(true);
        assertEquals(ThermalFacing.SELFIE,s.facing); assertTrue(s.aligned);
    }
    private static double[] turn(double[] point,int degrees) {
        switch(degrees){case 90:return new double[]{1-point[1],point[0]};case 180:return new double[]{1-point[0],1-point[1]};case 270:return new double[]{point[1],1-point[0]};default:return point.clone();}
    }
}
