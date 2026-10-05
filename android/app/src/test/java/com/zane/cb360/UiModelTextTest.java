// SPDX-License-Identifier: MIT
package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise actual model display outputs, including aliases that differ from enum labels. */
public class UiModelTextTest {
    private final UiText english=new UiText(AppLanguage.ENGLISH);
    private void assertTranslated(String source) {
        String translated=english.text(source);
        for(char ch:translated.toCharArray())
            assertFalse(source+" -> "+translated,ch>=0x3400 && ch<=0x9fff);
    }
    @Test public void everyModelLabelUsedByControlsHasEnglish() {
        for(ThermalTool tool:ThermalTool.values()) { assertTranslated(tool.label); assertTranslated(MeasurementChoices.label(tool)); }
        for(CameraLens lens:CameraLens.values()) { assertTranslated(lens.label); assertTranslated("对齐"+lens.label.replace("摄像头","镜头")); }
        for(TemperatureProfile profile:TemperatureProfile.values()) assertTranslated(profile.label);
        for(ThermalPalette palette:ThermalPalette.values()) assertTranslated(palette.label);
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) assertTranslated(level.label);
        for(ThermalFacing facing:ThermalFacing.values()) assertTranslated(facing.label);
        for(FusionSettings.Mode mode:FusionSettings.Mode.values()) assertTranslated(mode.label);
        for(InspectionScene scene:InspectionScene.values()) { assertTranslated(scene.label); assertTranslated(scene.hint(.5f)); assertTranslated(scene.hint(1f)); }
    }
    @Test public void actualPhotoPrimaryUsesTranslatedMeasurementChoiceAndRetainsUnits() {
        ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f).withTool(ThermalTool.POINT,5460,MeasurementRegion.DEFAULT,0);
        ThermalProcessor.Frame frame=new ThermalProcessor.Frame(new int[10800],36.5f,null,1000,60,45,true,"{}",true,null,settings);
        assertEquals("测点  36.5℃",TemperatureReadout.photoPrimary(frame));
        assertEquals("Point  36.5℃",english.text(TemperatureReadout.photoPrimary(frame)));
    }
    @Test public void everyAutomaticMeasurementProblemHasCompleteEnglish() {
        for(Cb360PointTemperature.Problem problem:Cb360PointTemperature.Problem.values()) {
            AutoCapturePolicy.Snapshot state=new AutoCapturePolicy().update(0,0,false,true,false,false,problem,false,false);
            assertTranslated(state.statusLabel); assertTranslated(state.message);
            state=new AutoCapturePolicy().update(0,0,true,true,false,false,problem,false,false);
            assertTranslated(state.statusLabel); assertTranslated(state.message);
        }
        assertTranslated(new MeasurementQuality().update(0,36.5f,0,null).accuracy);
    }
}
