package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CameraSelectionTest {
    @Test public void frontChoiceNeverDependsOnEnumerationOrder() {
        assertEquals(1,CameraSelection.index(CameraLens.FRONT,new int[]{1,0},new boolean[]{true,true}));
        assertEquals(0,CameraSelection.index(CameraLens.FRONT,new int[]{0,1},new boolean[]{true,true}));
    }
    @Test public void backKeepsFirstSupportedBackCamera() {
        assertEquals(1,CameraSelection.index(CameraLens.BACK,new int[]{0,1,1},new boolean[]{true,true,true}));
    }
    @Test public void missingFrontDoesNotFallBackToAvailableBack() {
        assertEquals(-1,CameraSelection.index(CameraLens.FRONT,new int[]{1,1},new boolean[]{true,true}));
    }
    @Test public void unsupportedFrontDoesNotFallBackToAvailableBack() {
        assertEquals(-1,CameraSelection.index(CameraLens.FRONT,new int[]{0,1},new boolean[]{false,true}));
    }
    @Test public void unusableFirstRequestedLensAllowsLaterSameLens() {
        assertEquals(2,CameraSelection.index(CameraLens.FRONT,new int[]{0,1,0},new boolean[]{false,true,true}));
    }
    @Test public void unknownExternalAndNullMetadataDoNotBecomeBack() {
        assertEquals(-1,CameraSelection.index(CameraLens.BACK,new int[]{-1,2},new boolean[]{true,true}));
        assertEquals(-1,CameraSelection.index(CameraLens.FRONT,new int[0],new boolean[0]));
    }
    @Test public void selectionDoesNotMutateMetadata() {
        int[] facing={1,0};boolean[] yuv={true,true};
        CameraSelection.index(CameraLens.FRONT,facing,yuv);
        assertArrayEquals(new int[]{1,0},facing);assertArrayEquals(new boolean[]{true,true},yuv);
    }
    @Test public void incompleteMetadataIsRejected() {
        assertThrows(IllegalArgumentException.class,()->CameraSelection.index(null,new int[0],new boolean[0]));
        assertThrows(IllegalArgumentException.class,()->CameraSelection.index(CameraLens.FRONT,null,new boolean[0]));
        assertThrows(IllegalArgumentException.class,()->CameraSelection.index(CameraLens.FRONT,new int[]{0},new boolean[0]));
    }
}
