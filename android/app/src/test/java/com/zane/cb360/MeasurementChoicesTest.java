package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class MeasurementChoicesTest {
    @Test public void visibleChoicesExcludeDuplicateCenterAndExtremesModes() {
        assertArrayEquals(new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION},MeasurementChoices.visibleTools());
    }

    @Test public void modifyingReturnedChoicesCannotChangeLaterChoices() {
        ThermalTool[] first=MeasurementChoices.visibleTools();
        first[0]=ThermalTool.CENTER;
        assertArrayEquals(new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION},MeasurementChoices.visibleTools());
    }

    @Test public void legacyAndMissingToolsBecomePoint() {
        for(ThermalTool legacy:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.EXTREMES,null})
            assertEquals(ThermalTool.POINT,MeasurementChoices.restoreTool(legacy));
    }

    @Test public void supportedToolsRetainTheirMeaning() {
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION})
            assertEquals(tool,MeasurementChoices.restoreTool(tool));
    }

    @Test public void legacyAndMissingToolsDiscardStaleSavedPointAndReturnSensorCenter() {
        assertEquals(5460,MeasurementChoices.CENTER_POINT);
        for(ThermalTool legacy:new ThermalTool[]{ThermalTool.CENTER,ThermalTool.EXTREMES,null})
            for(int saved:new int[]{0,4943,10799,Integer.MIN_VALUE,Integer.MAX_VALUE})
                assertEquals("legacy="+legacy+", saved="+saved,5460,MeasurementChoices.restorePoint(legacy,saved));
    }

    @Test public void pointPreservesSelectedPixelIncludingBothSensorEdges() {
        for(int saved:new int[]{0,4943,5460,10799})
            assertEquals(saved,MeasurementChoices.restorePoint(ThermalTool.POINT,saved));
    }

    @Test public void surroundAndRegionKeepTheirPreviouslySelectedAnchor() {
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.SURROUND,ThermalTool.REGION})
            for(int saved:new int[]{0,4943,5460,10799})
                assertEquals(saved,MeasurementChoices.restorePoint(tool,saved));
    }

    @Test public void corruptManualCoordinatesClampToSensorBoundsWithoutOverflow() {
        for(ThermalTool tool:new ThermalTool[]{ThermalTool.POINT,ThermalTool.SURROUND,ThermalTool.REGION}) {
            assertEquals(0,MeasurementChoices.restorePoint(tool,-1));
            assertEquals(0,MeasurementChoices.restorePoint(tool,Integer.MIN_VALUE));
            assertEquals(10799,MeasurementChoices.restorePoint(tool,10800));
            assertEquals(10799,MeasurementChoices.restorePoint(tool,Integer.MAX_VALUE));
        }
    }

    @Test public void labelsDescribeTheThreeVisibleMeasurementChoices() {
        assertEquals("测点",MeasurementChoices.label(ThermalTool.POINT));
        assertEquals("测点",MeasurementChoices.label(ThermalTool.CENTER));
        assertEquals("测点",MeasurementChoices.label(ThermalTool.EXTREMES));
        assertEquals("测点",MeasurementChoices.label(null));
        assertEquals("周边 4 点均温",MeasurementChoices.label(ThermalTool.SURROUND));
        assertEquals("区域 9 点均温",MeasurementChoices.label(ThermalTool.REGION));
    }
}
