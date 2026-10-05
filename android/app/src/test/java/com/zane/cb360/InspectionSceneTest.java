package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
public class InspectionSceneTest {
    @Test public void scenesAgreeOnPurposeMountAndRgbLens() {
        assertEquals(TemperatureProfile.OBJECT,InspectionScene.OBJECT.profile);assertEquals(ThermalFacing.OUTWARD,InspectionScene.OBJECT.facing);assertEquals(CameraLens.BACK,InspectionScene.OBJECT.lens);
        assertEquals(TemperatureProfile.HUMAN_SURFACE,InspectionScene.SELF.profile);assertEquals(ThermalFacing.SELFIE,InspectionScene.SELF.facing);assertEquals(CameraLens.FRONT,InspectionScene.SELF.lens);
        assertEquals(TemperatureProfile.HUMAN_SURFACE,InspectionScene.OTHER.profile);assertEquals(ThermalFacing.OUTWARD,InspectionScene.OTHER.facing);assertEquals(CameraLens.BACK,InspectionScene.OTHER.lens);
    }
    @Test public void legacyHumanFacingSelectsItsUsageAndSelfFacingIsHumanEvenFromObject() {
        assertEquals(InspectionScene.SELF,InspectionScene.restore(null,TemperatureProfile.HUMAN_SURFACE,ThermalFacing.SELFIE));
        assertEquals(InspectionScene.OTHER,InspectionScene.restore(null,TemperatureProfile.HUMAN_SURFACE,ThermalFacing.OUTWARD));
        assertEquals(InspectionScene.SELF,InspectionScene.restore(null,TemperatureProfile.OBJECT,ThermalFacing.SELFIE));
        assertEquals(InspectionScene.OBJECT,InspectionScene.restore("bad",TemperatureProfile.OBJECT,ThermalFacing.OUTWARD));
    }
    @Test public void validSavedSceneOverridesContradictoryLegacyPreferences() {
        for(InspectionScene scene:InspectionScene.values())assertEquals(scene,InspectionScene.restore(scene.name(),TemperatureProfile.OBJECT,ThermalFacing.SELFIE));
    }
    @Test public void bothHumanUsagesUseHalfMeterAndFaceWhileKeepingTheirGeometry() {
        MeasurementRegion r=new MeasurementRegion(35,20,70,60);ThermalProcessor.Settings original=new ThermalProcessor.Settings(1).withFaceRegion(r,4);
        for(InspectionScene scene:new InspectionScene[]{InspectionScene.SELF,InspectionScene.OTHER}) {
            ThermalProcessor.Settings next=scene.configure(original,1);
            assertEquals(.5f,next.distance,0);assertEquals(ThermalTool.FACE,next.tool);assertEquals(r,next.faceRegion);assertEquals(r.centerPoint(),next.point);
            assertTrue(next.generation>original.generation);assertFalse(original.sameMeasurement(next));
        }
    }
    @Test public void switchingHumanUsageRestoresHalfMeterAfterAdvancedOverride() {
        ThermalProcessor.Settings s=InspectionScene.SELF.configure(new ThermalProcessor.Settings(1),1).withDistance(1,8);
        assertEquals(.5f,InspectionScene.OTHER.configure(s,1).distance,0);
    }
    @Test public void objectRestoresItsOwnDistanceAndDoesNotForceHumanTool() {
        ThermalProcessor.Settings s=InspectionScene.SELF.configure(new ThermalProcessor.Settings(1),1);
        assertEquals(1,InspectionScene.OBJECT.configure(s,1).distance,0);assertEquals(.5f,InspectionScene.OBJECT.configure(s,.5f).distance,0);
        assertEquals(ThermalTool.POINT,InspectionScene.OBJECT.configure(s,1).tool);
        MeasurementRegion roi=new MeasurementRegion(2,3,40,50);s=new ThermalProcessor.Settings(.5f).withTool(ThermalTool.REGION,0,roi,2);
        assertEquals(ThermalTool.REGION,InspectionScene.OBJECT.configure(s,.5f).tool);assertEquals(roi,InspectionScene.OBJECT.configure(s,.5f).region);
    }
    @Test public void invalidObjectDistanceIsRejected() { assertThrows(IllegalArgumentException.class,()->InspectionScene.OBJECT.configure(new ThermalProcessor.Settings(1),.7f)); }
}
