package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
public class FaceMeasurementTest {
    @Test public void enteringHumanSceneImmediatelySelectsItsSavedRectangle() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        assertEquals(ThermalTool.FACE,s.tool);assertEquals(s.faceRegion.centerPoint(),s.point);
        assertEquals(ThermalTool.POINT,s.withTemperatureProfile(TemperatureProfile.OBJECT).tool);
    }
    @Test public void repeatedHumanSelectionDoesNotOverrideChosenPointTool() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE)
                .withTool(ThermalTool.POINT,123,MeasurementRegion.DEFAULT,2);
        assertEquals(ThermalTool.POINT,s.withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE).tool);
    }
    @Test public void faceRectangleAndOrdinaryRegionAreIndependent() {
        MeasurementRegion normal=new MeasurementRegion(3,4,20,30),face=new MeasurementRegion(40,20,70,65);
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1).withTool(ThermalTool.REGION,0,normal,1)
                .withFaceRegion(face,2).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        assertEquals(normal,s.region);assertEquals(face,s.faceRegion);assertEquals(face.centerPoint(),s.point);
        assertEquals(normal,s.withTemperatureProfile(TemperatureProfile.OBJECT).region);
    }
    @Test public void allCopyBuildersPreserveFaceRectangle() {
        MeasurementRegion roi=new MeasurementRegion(5,8,40,60);ThermalProcessor.Settings s=new ThermalProcessor.Settings(1)
                .withFaceRegion(roi,1).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        for(ThermalProcessor.Settings next:new ThermalProcessor.Settings[]{s.withRotation(270),s.withAppearance(ThermalPalette.IRON,false),
                s.withDisplayControls(20,60),s.withTemperatureScale(true),s.withAdaptiveRainbow(false),s.withStabilization(false),
                s.withDistance(.5f,3),s.withObservation(true,false,3),s.withWindowLock(true),s.withMeasurement(.5f,false,123,3)})
            assertEquals(roi,next.faceRegion);
    }
    @Test public void changingFaceRectangleRejectsOldFramesButRotationDoesNot() {
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],35,null,1,s.point%120,s.point/120,true,"",false,null,s);
        assertTrue(frame.matchesSettings(s.withRotation(180)));
        assertFalse(frame.matchesSettings(s.withFaceRegion(new MeasurementRegion(2,2,20,20),s.generation+1)));
    }
    @Test public void defaultFaceGuideIsPortraitAtDefaultMount() {
        MeasurementRegion r=MeasurementRegion.FACE_DEFAULT;DisplayOrientation d=new DisplayOrientation(90);
        int[] a=d.toDisplay(r.left,r.top),b=d.toDisplay(r.right,r.bottom);
        assertTrue(Math.abs(b[1]-a[1])>Math.abs(b[0]-a[0]));
    }
    @Test public void ordinaryToolsDoNotComputeAFaceMean() {
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION})
            assertNull(ThermalTools.calculate(FaceRegionMeasurementTest.scene((short)350),5460,MeasurementRegion.DEFAULT,tool,
                    FaceRegionMeasurementTest.READER).face);
    }
    @Test public void faceChoiceIsOnlyExposedForHumanSceneAndNamesManualBox() {
        assertArrayEquals(new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION},MeasurementChoices.visibleTools());
        assertTrue(MeasurementChoices.label(ThermalTool.FACE).contains("方框"));
    }
    @Test public void calibrationAndObservationStillHideRectangleMean() {
        ThermalTools.Summary r=FaceRegionMeasurementTest.measure(FaceRegionMeasurementTest.scene((short)350),FaceRegionMeasurementTest.ROI,FaceRegionMeasurementTest.READER);
        ThermalProcessor.Settings s=new ThermalProcessor.Settings(1).withTemperatureProfile(TemperatureProfile.HUMAN_SURFACE);
        assertEquals("—",TemperatureReadout.primary(new ThermalProcessor.Frame(new int[10800],35,null,1,s.point%120,s.point/120,false,"",false,null,s,r,0)));
        assertEquals("—",TemperatureReadout.primary(new ThermalProcessor.Frame(new int[10800],35,null,1,s.point%120,s.point/120,true,"",false,null,s.withObservation(true,false,2),r,0)));
    }
    @Test public void emptyRectangleIsNotASensorFaultOrShutterTrigger() {
        ThermalTools.Summary r=FaceRegionMeasurementTest.measure(FaceRegionMeasurementTest.scene((short)290),FaceRegionMeasurementTest.ROI,FaceRegionMeasurementTest.READER);
        assertTrue(r.hasMeasurementEvidence());assertFalse(r.hasRecoverableProblem());AutoCapturePolicy p=new AutoCapturePolicy();
        for(int n=0;n<=60;n++)assertFalse(p.update(n*100,1,true,true,false,false,r.primaryProblem,r.hasMeasurementEvidence(),false).requestCorrection);
    }
    @Test public void validInteriorPixelIsMeasurementEvidenceEvenWhenAllSparseSamplesAreInvalid() {
        short[] signals=FaceRegionMeasurementTest.scene((short)500);
        MeasurementRegion box=FaceRegionMeasurementTest.ROI;
        signals[36*120+46]=350; signals[35*120+45]=1; signals[44*120+54]=999;
        ThermalTools.Summary r=FaceRegionMeasurementTest.measure(signals,box,value->value==350?
                FaceRegionMeasurementTest.READER.read(value):new Cb360PointTemperature.Result(Float.NaN,"饱和",0,0,0,Cb360PointTemperature.Problem.SATURATED));
        assertTrue(r.face.ready());assertEquals(1,r.face.validCount);assertEquals(35,r.primaryValue,0);
        assertTrue(r.hasMeasurementEvidence());
        assertEquals("35.0℃",TemperatureReadout.primary(FaceRegionMeasurementTest.frame(r)));
    }
    @Test public void invalidRectangleSettingsAreRejected() {
        assertThrows(IllegalArgumentException.class,()->new ThermalProcessor.Settings(1).withFaceRegion(null,1));
    }
}
