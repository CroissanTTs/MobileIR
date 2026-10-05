package com.zane.cb360;

import com.zane.cb360.protocol.SensorCalibrationState;
import org.junit.Test;
import static org.junit.Assert.*;

public class Cb360ReferenceTest {
    private SensorCalibrationState p(float shutter,float lens,float fpa) {
        SensorCalibrationState p=new SensorCalibrationState(); p.fRealTimeShutterTemp=shutter;
        p.fRealTimeLensTemp=lens; p.fRealTimeFocusTemp=fpa; return p;
    }
    @Test public void requiresStableClosedFramesAndThenFreshReopenedReference() {
        Cb360Reference r=new Cb360Reference(); SensorCalibrationState p=p(25,24,23);
        assertFalse(r.observe(p,false,100)); assertFalse(r.valid(p,100));
        r.beginCycle(); assertFalse(r.observe(p,true,200)); assertFalse(r.observe(p,true,399));
        assertTrue(r.observe(p,true,400)); assertFalse(r.valid(p,400));
        assertFalse(r.observe(p,false,500)); assertTrue(r.valid(p,500));
        assertFalse(r.valid(p,30401)); assertFalse(r.valid(p(25,24,24.5f),501));
    }
    @Test public void invalidationKeepsPreviousCycleAndOriginalSessionTemperature() {
        Cb360Reference r=new Cb360Reference();
        r.observe(p(22,21,23),false,100); r.beginCycle();
        r.observe(p(25,24,23),true,200); r.observe(p(25,24,23),true,400); r.observe(p(25,24,23),false,500);
        r.beginCycle(); assertFalse(r.valid(p(26,25,23),600));
        r.observe(p(26,25,23),true,600); r.observe(p(26,25,23),true,800);
        r.observe(p(27,26,23),true,900); r.observe(p(27,26,23),false,1000);
        SensorCalibrationState result=p(28,27,23); r.apply(result);
        assertEquals(22,result.fOrinalShutterTemp,0); assertEquals(25,result.fLastShutterTemp,0);
        assertEquals(24,result.fLastLensTemp,0); assertEquals(27,result.fCurrentShutterTemp,0);
        assertEquals(26,result.fCurrentLensTemp,0); assertEquals(23,result.fLastFocusTemp,0);
        assertTrue(r.valid(result,1000));
    }
    private Cb360Reference ready() {
        Cb360Reference r=new Cb360Reference();
        r.observe(p(25,24,23),true,200); r.observe(p(25,24,23),true,400);
        r.observe(p(25,24,23),false,500); return r;
    }
    @Test public void lensAndFpaMustBothStayStrictlyWithinOnePointFiveDegrees() {
        Cb360Reference r=ready();
        assertTrue(r.valid(p(25,25.49f,24.49f),501));
        assertTrue(r.valid(p(25,22.51f,21.51f),501));
        assertFalse(r.valid(p(25,25.5f,23),501));
        assertFalse(r.valid(p(25,22.5f,23),501));
        assertFalse(r.valid(p(25,24,24.5f),501));
        assertFalse(r.valid(p(25,24,21.5f),501));
    }
    @Test public void aReferenceCannotBeUsedBeforeItsCapturedTime() {
        Cb360Reference r=ready();
        assertFalse(r.valid(p(25,24,23),399));
        assertTrue(r.valid(p(25,24,23),400));
        assertTrue(r.valid(p(25,24,23),30400));
        assertFalse(r.valid(p(25,24,23),30401));
    }
    @Test public void reasonDistinguishesClosedMissingAgeFpaLensAndClockFailures() {
        SensorCalibrationState p=p(25,24,23); Cb360Reference empty=new Cb360Reference();
        assertTrue(empty.reason(p,0).contains("等待"));
        empty.observe(p,true,200); assertTrue(empty.reason(p,200).contains("校正中"));
        Cb360Reference r=ready(); assertNull(r.reason(p,500));
        assertTrue(r.reason(p,30401).contains("30"));
        assertTrue(r.reason(p(25,24,24.5f),500).contains("FPA"));
        assertTrue(r.reason(p(25,25.5f,23),500).contains("镜头"));
        assertTrue(r.reason(p,399).contains("时钟"));
        r.beginCycle(); assertTrue(r.reason(p,600).contains("等待"));
    }
    @Test public void nonfiniteLiveParametersAndCapturedReferenceCannotBecomeValid() {
        Cb360Reference r=ready();
        assertFalse(r.valid(null,500)); assertTrue(r.reason(null,500).contains("参数"));
        for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY}) {
            for(SensorCalibrationState p:new SensorCalibrationState[]{p(invalid,24,23),p(25,invalid,23),p(25,24,invalid)}) {
                assertFalse(r.valid(p,500)); assertTrue(r.reason(p,500).contains("参数"));
            }
        }
        Cb360Reference bad=new Cb360Reference();
        bad.observe(p(25,Float.NaN,23),true,0); bad.observe(p(25,Float.NaN,23),true,200);
        bad.observe(p(25,24,23),false,300);
        assertFalse(bad.valid(p(25,24,23),300)); assertTrue(bad.reason(p(25,24,23),300).contains("参考参数"));
        bad.observe(p(25,24,23),true,400); bad.observe(p(25,24,23),true,600);
        bad.observe(p(25,24,23),false,700); assertTrue(bad.valid(p(25,24,23),700));
    }
    @Test public void lensReferenceTracksTheFinalClosedFrameWithoutChangingBOrApplyLifecycle() {
        Cb360Reference r=new Cb360Reference();
        assertFalse(r.observe(p(25,24,23),true,0));
        assertTrue(r.observe(p(25,24,23),true,200));
        assertTrue(r.observe(p(26,25,23.2f),true,300));
        assertFalse(r.observe(p(26,25,23.2f),false,400));
        assertTrue(r.valid(p(26,26.49f,24.69f),400));
        assertFalse(r.valid(p(26,26.5f,23.2f),400));
        SensorCalibrationState target=p(26,25,23.2f); r.apply(target);
        assertEquals(25,target.fCurrentLensTemp,0); assertEquals(24,target.fLastLensTemp,0);
        assertEquals(26,target.fCurrentShutterTemp,0); assertEquals(25,target.fOrinalShutterTemp,0);
    }
    private Cb360Reference fullReady() {
        Cb360Reference r=new Cb360Reference();
        r.beginCycle(); r.observe(p(25,24,23),true,0); r.observe(p(25,24,23),true,200);
        r.completeCycle(Cb360ShutterCycle.Mode.FULL_NUC);
        r.observe(p(25,24,23),false,300); return r;
    }
    @Test public void startupAndUnconfirmedBReferencesRequireFullNuc() {
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,new Cb360Reference().correctionMode(p(25,24,23),0,false));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,ready().correctionMode(p(25,24,23),500,false));
        Cb360Reference r=fullReady(); assertFalse(r.needsFullNuc(p(25,24,23),300));
        assertEquals(Cb360ShutterCycle.Mode.REFERENCE_ONLY,r.correctionMode(p(25,24,23),300,false));
    }
    @Test public void ageOnlyAndOrdinaryManualRefreshCanUseFastReference() {
        Cb360Reference r=fullReady();
        assertFalse(r.valid(p(25,24,23),30201));
        assertEquals(Cb360ShutterCycle.Mode.REFERENCE_ONLY,r.correctionMode(p(25,24,23),30201,false));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,24,23),300,true));
    }
    @Test public void fastBRefreshCannotEraseAccumulatedFullNucDrift() {
        Cb360Reference r=fullReady();
        r.beginCycle(Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        r.observe(p(25,24.8f,23.8f),true,1000); r.observe(p(25,24.8f,23.8f),true,1200);
        r.completeCycle(Cb360ShutterCycle.Mode.REFERENCE_ONLY); r.observe(p(25,24.8f,23.8f),false,1300);
        assertTrue(r.valid(p(25,25.5f,24.5f),1400));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,25.5f,24.5f),1400,false));
        assertEquals(Cb360ShutterCycle.Mode.REFERENCE_ONLY,r.correctionMode(p(25,25.49f,24.49f),1400,false));
    }
    @Test public void completeCommandWithoutStableBOrOpenFrameCannotCreateFullBaseline() {
        Cb360Reference r=new Cb360Reference(); r.beginCycle();
        r.observe(p(25,24,23),true,0); r.completeCycle(Cb360ShutterCycle.Mode.FULL_NUC);
        r.observe(p(25,24,23),false,100);
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,24,23),100,false));
        r.beginCycle(); r.observe(p(25,24,23),true,200); r.observe(p(25,24,23),true,400);
        r.completeCycle(Cb360ShutterCycle.Mode.FULL_NUC);
        assertTrue(r.needsFullNuc(p(25,24,23),400));
        r.observe(p(25,24,23),false,500); assertFalse(r.needsFullNuc(p(25,24,23),500));
    }
    @Test public void contextInvalidationAndFastTimeoutRequireFullRecovery() {
        Cb360Reference r=fullReady(); r.beginCycle();
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,24,23),500,false));
        r=fullReady(); r.beginCycle(Cb360ShutterCycle.Mode.REFERENCE_ONLY);
        r.completeCycle(Cb360ShutterCycle.Mode.REFERENCE_ONLY); r.observe(p(25,24,23),false,1100);
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,24,23),1100,false));
    }
    @Test public void invalidParametersOrReversedClockNeverUseFastPath() {
        Cb360Reference r=fullReady();
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(null,300,false));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,Float.NaN,23),300,false));
        assertEquals(Cb360ShutterCycle.Mode.FULL_NUC,r.correctionMode(p(25,24,23),199,false));
    }
}
