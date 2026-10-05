package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class Cb360ShutterCycleTest {
    @Test public void referenceOnlyReopensAtThreeHundredMillisecondsAfterStableBCaptureWithoutNuc() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        cycle.referenceCaptured(300);
        assertNull(cycle.next(399)); assertTrue(cycle.active());
        assertEquals("ShutterOn=1",cycle.next(400)); assertFalse(cycle.active());
        assertNull(cycle.next(400)); assertNull(cycle.next(2500));
    }
    @Test public void referenceOnlyWaitsForALateStableBInsteadOfOpeningAtThreeHundredMilliseconds() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertNull(cycle.next(400)); assertNull(cycle.next(649));
        cycle.referenceCaptured(650);
        assertNull(cycle.next(649)); assertEquals("ShutterOn=1",cycle.next(650));
        assertFalse(cycle.active());
    }
    @Test public void referenceOnlyWithoutStableBReopensAtEightHundredMilliseconds() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertNull(cycle.next(399)); assertNull(cycle.next(400)); assertNull(cycle.next(899));
        assertEquals("ShutterOn=1",cycle.next(900)); assertFalse(cycle.active());
        assertNull(cycle.next(901));
    }
    @Test public void aCaptureFromBeforeThisCycleCannotEnableItsFastReopen() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertThrows(IllegalArgumentException.class,()->cycle.referenceCaptured(99));
        assertThrows(IllegalArgumentException.class,()->cycle.referenceCaptured(-1));
        assertNull(cycle.next(400)); assertEquals("ShutterOn=1",cycle.next(900));
    }
    @Test public void referenceCaptureRequiresAnActiveCycle() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        assertThrows(IllegalStateException.class,()->cycle.referenceCaptured(0));
        cycle.begin(0,Cb360ShutterCycle.Mode.REFERENCE_ONLY); cycle.referenceCaptured(200);
        assertEquals("ShutterOn=1",cycle.next(300));
        assertThrows(IllegalStateException.class,()->cycle.referenceCaptured(301));
    }
    @Test public void repeatedStableCapturesDoNotDelayTheMinimumReopen() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(0,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        cycle.referenceCaptured(200); cycle.referenceCaptured(200); cycle.referenceCaptured(250);
        assertNull(cycle.next(299)); assertEquals("ShutterOn=1",cycle.next(300));
    }
    @Test public void aNewCycleCannotReuseThePreviousCyclesStableB() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(0,Cb360ShutterCycle.Mode.REFERENCE_ONLY); cycle.referenceCaptured(200);
        assertEquals("ShutterOn=1",cycle.next(300));
        cycle.begin(500,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertNull(cycle.next(800)); assertNull(cycle.next(1299));
        assertEquals("ShutterOn=1",cycle.next(1300));
    }
    @Test public void explicitFullNucIgnoresStableBForItsExistingTiming() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.FULL_NUC); cycle.referenceCaptured(300);
        assertNull(cycle.next(400)); assertEquals("DoNUC=1",cycle.next(500));
        cycle.referenceCaptured(600);
        assertNull(cycle.next(2499)); assertEquals("ShutterOn=1",cycle.next(2500));
    }
    @Test public void referenceOnlyCannotAcknowledgeANucThatWasNeverScheduled() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(0,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertThrows(IllegalStateException.class,()->cycle.afterNucSent(100));
        cycle.referenceCaptured(200); assertEquals("ShutterOn=1",cycle.next(300));
    }
    @Test public void aLateReferenceOnlyTickReopensWithoutIntroducingNucOrAnotherWait() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100,Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        assertEquals("ShutterOn=1",cycle.next(2000)); assertFalse(cycle.active());
        assertNull(cycle.next(4000));
    }
    @Test public void invalidCycleInputsCannotStartAFlow() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        assertThrows(IllegalArgumentException.class,()->cycle.begin(-1));
        assertThrows(IllegalArgumentException.class,()->cycle.begin(0,null));
        assertFalse(cycle.active());
    }
    @Test public void runsFactoryNucTimingWithoutSleepingOrDuplicateCommands() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle();
        cycle.begin(100); assertTrue(cycle.active());
        assertNull(cycle.next(499)); assertEquals("DoNUC=1",cycle.next(500));
        assertNull(cycle.next(600)); assertNull(cycle.next(2499));
        assertEquals("ShutterOn=1",cycle.next(2500)); assertFalse(cycle.active());
        assertNull(cycle.next(2600));
    }
    @Test public void preservesTwoSecondsAfterNucWhenReaderWasDelayed() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle(); cycle.begin(100);
        assertEquals("DoNUC=1",cycle.next(3000)); assertNull(cycle.next(4999));
        assertEquals("ShutterOn=1",cycle.next(5000));
        cycle.begin(6000); assertThrows(IllegalStateException.class,()->cycle.begin(6001));
    }
    @Test public void waitsFullTwoSecondsAfterTheNucTransferCompletes() {
        Cb360ShutterCycle cycle=new Cb360ShutterCycle(); cycle.begin(100);
        assertEquals("DoNUC=1",cycle.next(500));
        cycle.afterNucSent(600);
        assertNull(cycle.next(2500)); assertEquals("ShutterOn=1",cycle.next(2600));
    }
}
