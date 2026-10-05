package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AutoCapturePolicyTest {
    private static AutoCapturePolicy.Snapshot valid(AutoCapturePolicy policy,long now,long generation) {
        return policy.update(now,generation,true,true,false,false,Cb360PointTemperature.Problem.NONE,true,false);
    }
    private static AutoCapturePolicy.Snapshot fault(AutoCapturePolicy policy,long now,long generation) {
        return policy.update(now,generation,true,true,false,false,Cb360PointTemperature.Problem.SATURATED,false,true);
    }
    private static AutoCapturePolicy.Snapshot faults(AutoCapturePolicy policy,long start,long end) {
        AutoCapturePolicy.Snapshot result=null;
        for(long now=start;now<=end;now+=250) result=fault(policy,now,0);
        return result;
    }
    private static AutoCapturePolicy.Snapshot healthy(AutoCapturePolicy policy,long start,long end) {
        AutoCapturePolicy.Snapshot result=null;
        for(long now=start;now<=end;now+=250) result=valid(policy,now,0);
        return result;
    }

    @Test public void startsRecoveringAndNeedsOneSecondAndFiveFreshValidFrames() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,policy.snapshot().mode);
        for(long now:new long[]{0,250,500,750}) {
            AutoCapturePolicy.Snapshot result=valid(policy,now,0);
            assertEquals(AutoCapturePolicy.Mode.RECOVERING,result.mode); assertFalse(result.requestCorrection);
        }
        assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,1000,0).mode);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,1250,0).mode);
    }

    @Test public void elapsedTimeWithoutEnoughFreshFramesCannotFinishRecovery() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        for(int i=0;i<100;i++) valid(policy,0,0);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,1000,0).mode);
        valid(policy,1001,0); valid(policy,1002,0);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,1003,0).mode);
    }

    @Test public void invalidPrimaryImmediatelyFallsBackAndMustRecoverPersistently() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); healthy(policy,0,1000);
        AutoCapturePolicy.Snapshot invalid=policy.update(1250,0,true,true,false,false,
                Cb360PointTemperature.Problem.RANGE,false,false);
        assertEquals(AutoCapturePolicy.Mode.OBSERVING,invalid.mode);
        assertTrue(invalid.message.contains("相对冷暖")); assertFalse(invalid.requestCorrection);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,1500,0).mode);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,healthy(policy,1750,2500).mode);
    }

    @Test public void missingReferenceOrHardwareBlocksMechanicalSceneRequests() {
        for(boolean referenceReady:new boolean[]{false,true}) for(boolean hardwareReady:new boolean[]{false,true}) {
            if(referenceReady && hardwareReady) continue;
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=10000;now+=250) {
                AutoCapturePolicy.Snapshot result=policy.update(now,0,referenceReady,hardwareReady,false,false,
                        Cb360PointTemperature.Problem.REFERENCE,false,true);
                assertEquals(AutoCapturePolicy.Mode.RECOVERING,result.mode); assertFalse(result.requestCorrection);
                assertEquals(0,result.attempts);
            }
        }
    }

    @Test public void forcedObservationAndDeclaredFarDistanceNeverInferDistanceOrRequestCorrection() {
        for(boolean declaredFar:new boolean[]{false,true}) {
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=10000;now+=250) {
                AutoCapturePolicy.Snapshot result=policy.update(now,0,true,true,!declaredFar,declaredFar,
                        Cb360PointTemperature.Problem.SATURATED,false,true);
                assertEquals(AutoCapturePolicy.Mode.OBSERVING,result.mode); assertFalse(result.requestCorrection);
                assertTrue(result.message.contains("相对冷暖")); assertFalse(result.message.contains("测得距离"));
                assertFalse(result.message.contains("精度已核验"));
            }
        }
    }

    @Test public void isolatedInvalidPointAndRealRangeFailureNeverTriggerSceneCorrection() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{
                Cb360PointTemperature.Problem.SATURATED,Cb360PointTemperature.Problem.NONFINITE,
                Cb360PointTemperature.Problem.SIGNAL,Cb360PointTemperature.Problem.RANGE}) {
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=60000;now+=250) {
                AutoCapturePolicy.Snapshot result=policy.update(now,0,true,true,false,false,problem,false,
                        problem==Cb360PointTemperature.Problem.RANGE);
                assertEquals(AutoCapturePolicy.Mode.OBSERVING,result.mode); assertFalse(result.requestCorrection);
                assertEquals(0,result.attempts);
            }
        }
    }

    @Test public void widespreadFaultRequiresTwoSecondsAndAtLeastFiveFramesAndLatchesUntilAcknowledged() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        for(long now:new long[]{0,500,1000,1500}) assertFalse(fault(policy,now,0).requestCorrection);
        AutoCapturePolicy.Snapshot requested=fault(policy,2000,0);
        assertTrue(requested.requestCorrection); assertEquals(0,requested.attempts);
        assertNotNull(requested.correctionReason); assertTrue(fault(policy,2250,0).requestCorrection);
        assertEquals(0,policy.snapshot().attempts);
        policy.correctionStarted(2250);
        assertEquals(1,policy.snapshot().attempts); assertFalse(policy.snapshot().requestCorrection);
        assertTrue(requested.requestCorrection); assertEquals(0,requested.attempts);
    }

    @Test public void repeatedTimestampCannotAddFramesOrCreateAnEarlierRequest() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        fault(policy,0,0);
        for(int i=0;i<100;i++) assertFalse(fault(policy,0,0).requestCorrection);
        fault(policy,1000,0); fault(policy,2000,0);
        assertFalse(policy.snapshot().requestCorrection);
        fault(policy,2001,0); assertTrue(fault(policy,2002,0).requestCorrection);
    }

    @Test public void everyHealthyRangeForcedOrHardwareLossClearsPendingSceneRequest() {
        for(int situation=0;situation<6;situation++) {
            AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(faults(policy,0,2000).requestCorrection);
            AutoCapturePolicy.Snapshot result;
            switch(situation) {
                case 0: result=valid(policy,2250,0); break;
                case 1: result=policy.update(2250,0,true,true,false,false,Cb360PointTemperature.Problem.RANGE,false,true); break;
                case 2: result=policy.update(2250,0,true,true,true,false,Cb360PointTemperature.Problem.SATURATED,false,true); break;
                case 3: result=policy.update(2250,0,true,true,false,true,Cb360PointTemperature.Problem.SATURATED,false,true); break;
                case 4: result=policy.update(2250,0,true,false,false,false,Cb360PointTemperature.Problem.SATURATED,false,true); break;
                default: result=policy.update(2250,0,false,true,false,false,Cb360PointTemperature.Problem.REFERENCE,false,true); break;
            }
            assertFalse(result.requestCorrection); assertNull(result.correctionReason); assertEquals(0,result.attempts);
        }
    }

    @Test public void automaticRetriesWaitTenThenThirtySecondsAndStopAfterThreeAttempts() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        assertTrue(faults(policy,0,2000).requestCorrection); policy.correctionStarted(2000);
        assertFalse(faults(policy,2250,11750).requestCorrection);
        assertTrue(fault(policy,12000,0).requestCorrection); policy.correctionStarted(12000);
        assertEquals(2,policy.snapshot().attempts);
        assertFalse(faults(policy,12250,41750).requestCorrection);
        assertTrue(fault(policy,42000,0).requestCorrection); policy.correctionStarted(42000);
        assertEquals(3,policy.snapshot().attempts);
        assertFalse(faults(policy,42250,200000).requestCorrection);
        assertEquals(3,policy.snapshot().attempts);
    }

    @Test public void manualOrReferenceCorrectionDoesNotSpendSceneBudgetAndSuppressesImmediateRetry() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        policy.correctionStarted(0); assertEquals(0,policy.snapshot().attempts);
        assertFalse(faults(policy,250,9750).requestCorrection);
        assertTrue(fault(policy,10000,0).requestCorrection);
        policy.correctionStarted(10000); assertEquals(1,policy.snapshot().attempts);
        policy.correctionStarted(10001); assertEquals(1,policy.snapshot().attempts);
        assertFalse(faults(policy,10250,20000).requestCorrection);
        assertTrue(fault(policy,20250,0).requestCorrection);
    }

    @Test public void generationChangesRestartModeAndDebounceButPreserveRetryBudgetAndCooldown() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        assertTrue(faults(policy,0,2000).requestCorrection); policy.correctionStarted(2000);
        assertEquals(1,valid(policy,2250,1).attempts);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,validSeries(policy,2500,3250,1).mode);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,3500,2).mode);
        assertEquals(1,policy.snapshot().attempts);
        for(long now=3750;now<12000;now+=250) assertFalse(fault(policy,now,3).requestCorrection);
        assertFalse(fault(policy,12000,4).requestCorrection);
        for(long now=12250;now<14000;now+=250) assertFalse(fault(policy,now,4).requestCorrection);
        assertTrue(fault(policy,14000,4).requestCorrection); assertEquals(1,policy.snapshot().attempts);
    }
    private static AutoCapturePolicy.Snapshot validSeries(AutoCapturePolicy policy,long start,long end,long generation) {
        AutoCapturePolicy.Snapshot result=null;
        for(long now=start;now<=end;now+=250) result=valid(policy,now,generation);
        return result;
    }

    @Test public void fiveContinuousHealthySecondsRearmBudgetWithoutShorteningCooldown() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(faults(policy,0,2000).requestCorrection);
        policy.correctionStarted(2000);
        assertEquals(1,healthy(policy,2250,7000).attempts);
        assertEquals(0,valid(policy,7250,0).attempts);
        assertFalse(faults(policy,7500,11750).requestCorrection);
        assertTrue(fault(policy,12000,0).requestCorrection);
    }

    @Test public void interruptedHealthyRecoveryDoesNotRearmBudget() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); faults(policy,0,2000); policy.correctionStarted(2000);
        healthy(policy,2250,6250); fault(policy,6500,0);
        assertEquals(1,healthy(policy,6750,10750).attempts);
        assertEquals(0,healthy(policy,11000,11750).attempts);
    }

    @Test public void frameGapClearsPendingRequestAndRestartsValidRecovery() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(faults(policy,0,2000).requestCorrection);
        assertFalse(fault(policy,4001,0).requestCorrection);
        assertTrue(faultSeries(policy,4501,6001).requestCorrection);
        valid(policy,6251,0); valid(policy,7251,0);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,8252,0).mode);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,validSeries(policy,8502,9252,0).mode);
    }
    private static AutoCapturePolicy.Snapshot faultSeries(AutoCapturePolicy policy,long start,long end) {
        AutoCapturePolicy.Snapshot result=null;
        for(long now=start;now<=end;now+=500) result=fault(policy,now,0);
        return result;
    }

    @Test public void backwardClockStartsANewRecoveryWithoutResettingAttempts() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); faults(policy,0,2000); policy.correctionStarted(2000);
        healthy(policy,2250,3250);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,100,0).mode);
        assertEquals(1,policy.snapshot().attempts);
        for(long now:new long[]{200,300,400,500}) valid(policy,now,0);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,1100,0).mode);
        assertEquals(1,policy.snapshot().attempts);
    }

    @Test public void unavailableReferenceProblemsNeverBecomeSceneCorrectionEvenWithContradictoryFlags() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{
                Cb360PointTemperature.Problem.REFERENCE,Cb360PointTemperature.Problem.SHUTTER}) {
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=10000;now+=250) {
                AutoCapturePolicy.Snapshot result=policy.update(now,0,true,true,false,false,problem,false,true);
                assertEquals(AutoCapturePolicy.Mode.RECOVERING,result.mode); assertFalse(result.requestCorrection);
            }
        }
    }
    @Test public void unknownAndNoneProblemsCannotRequestMechanicalSceneRepair() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{
                Cb360PointTemperature.Problem.UNKNOWN,Cb360PointTemperature.Problem.NONE}) {
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=10000;now+=250) {
                AutoCapturePolicy.Snapshot result=policy.update(now,0,true,true,false,false,problem,false,true);
                assertFalse(result.requestCorrection); assertEquals(0,result.attempts);
            }
        }
    }

    @Test public void resetCreatesANewSessionWhileRejectingInvalidClockGenerationAndProblemInputs() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); faults(policy,0,2000); policy.correctionStarted(2000);
        policy.reset(); assertEquals(0,policy.snapshot().attempts); assertFalse(policy.snapshot().requestCorrection);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,policy.snapshot().mode);
        assertTrue(faults(policy,0,2000).requestCorrection);
        assertThrows(IllegalArgumentException.class,()->valid(policy,-1,0));
        assertThrows(IllegalArgumentException.class,()->valid(policy,1,-1));
        assertThrows(IllegalArgumentException.class,()->policy.update(1,0,true,true,false,false,null,true,false));
        assertThrows(IllegalArgumentException.class,()->policy.correctionStarted(-1));
    }
    @Test public void pendingRequestDoesNotStartCooldownAndAllowanceQueryDoesNotConsumeIt() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(policy.correctionAllowed(0));
        AutoCapturePolicy.Snapshot pending=faults(policy,0,2000); assertTrue(pending.requestCorrection);
        assertTrue(policy.correctionAllowed(2000)); assertTrue(policy.correctionAllowed(3000));
        assertSame(pending,policy.snapshot()); assertEquals(0,policy.snapshot().attempts);
        policy.correctionStarted(3000);
        assertFalse(policy.correctionAllowed(12999)); assertTrue(policy.correctionAllowed(13000));
        assertFalse(policy.correctionAllowed(4000));
    }
    @Test public void allowanceHonorsEveryActualStartAndDoesNotShortenSceneBackoff() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); faults(policy,0,2000); policy.correctionStarted(2000);
        assertFalse(policy.correctionAllowed(11999)); assertTrue(policy.correctionAllowed(12000));
        assertTrue(faults(policy,2250,12000).requestCorrection); policy.correctionStarted(12000);
        assertFalse(policy.correctionAllowed(41999)); assertTrue(policy.correctionAllowed(42000));
        assertTrue(faults(policy,12250,42000).requestCorrection); policy.correctionStarted(42000);
        assertFalse(policy.correctionAllowed(101999)); assertTrue(policy.correctionAllowed(102000));
        policy.correctionStarted(43000); assertEquals(3,policy.snapshot().attempts);
        assertFalse(policy.correctionAllowed(53000)); assertTrue(policy.correctionAllowed(102000));
        assertFalse(faults(policy,43250,102000).requestCorrection);
    }
    @Test public void manualStartImposesTenSecondsAndSessionResetReleasesTheInterval() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); policy.correctionStarted(250);
        assertEquals(0,policy.snapshot().attempts);
        assertFalse(policy.correctionAllowed(10249)); assertTrue(policy.correctionAllowed(10250));
        policy.correctionStarted(500); assertFalse(policy.correctionAllowed(10499));
        assertTrue(policy.correctionAllowed(10500));
        policy.reset(); assertTrue(policy.correctionAllowed(0));
        assertThrows(IllegalArgumentException.class,()->policy.correctionAllowed(-1));
    }
    @Test public void explicitManualCorrectionWinsOverPendingSceneRepairWithoutSpendingItsBudget() {
        AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(faults(policy,0,2000).requestCorrection);
        policy.correctionStarted(2000,false);
        assertEquals(0,policy.snapshot().attempts); assertFalse(policy.snapshot().requestCorrection);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,policy.snapshot().mode);
        assertFalse(policy.correctionAllowed(11999)); assertTrue(policy.correctionAllowed(12000));
        assertTrue(faults(policy,2250,12000).requestCorrection);
        policy.correctionStarted(12000,true); assertEquals(1,policy.snapshot().attempts);
        assertFalse(policy.correctionAllowed(21999)); assertTrue(policy.correctionAllowed(22000));
        assertThrows(IllegalArgumentException.class,()->policy.correctionStarted(-1,false));
    }
    private static String shortStatus(AutoCapturePolicy.Snapshot snapshot) {
        return snapshot.statusLabel;
    }
    @Test public void lowAndHighReadingsHaveExplicitStatusButNeverRequestSceneCorrection() {
        for(float value:new float[]{0f,-1f,Math.nextUp(45f),46f}) {
            Cb360PointTemperature.Result point=Cb360PointTemperature.calculate((short)8000,(short)8000,true,false,64,s->value);
            String expected=value<=0?"温度过低":"温度过高";
            AutoCapturePolicy policy=new AutoCapturePolicy();
            for(long now=0;now<=60000;now+=250) {
                AutoCapturePolicy.Snapshot state=policy.update(now,0,true,true,false,false,point.problem,false,true);
                assertEquals(AutoCapturePolicy.Mode.OBSERVING,state.mode);
                assertTrue(state.message.contains(expected)); assertEquals(expected,shortStatus(state));
                assertEquals(point.problem,state.primaryProblem);
                assertFalse(state.requestCorrection); assertEquals(0,state.attempts);
                assertFalse(state.message.contains("距离"));
            }
        }
    }
    @Test public void unavailableSignalsExplainTheirKindWithoutInferringFarDistance() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{
                Cb360PointTemperature.Problem.SATURATED,Cb360PointTemperature.Problem.SIGNAL}) {
            AutoCapturePolicy.Snapshot state=new AutoCapturePolicy().update(0,0,true,true,false,false,problem,false,false);
            String expected=problem==Cb360PointTemperature.Problem.SIGNAL?"超出信号范围":"超出可测量范围";
            assertTrue(state.message.contains(expected)); assertEquals(expected,shortStatus(state));
            assertFalse(state.message.contains("距离")); assertFalse(state.message.contains("温度过低"));
            assertFalse(state.message.contains("温度过高"));
        }
    }
    @Test public void validRecoveryStatusDoesNotKeepPreviousTemperatureWarning() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        Cb360PointTemperature.Result point=Cb360PointTemperature.calculate((short)0,(short)0,true,false,64,s->46);
        policy.update(0,0,true,true,false,false,point.problem,false,true);
        AutoCapturePolicy.Snapshot first=valid(policy,250,0);
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,first.mode); assertEquals("等待测温",shortStatus(first));
        assertEquals(AutoCapturePolicy.Mode.RECOVERING,validSeries(policy,500,1000,0).mode);
        AutoCapturePolicy.Snapshot recovered=valid(policy,1250,0);
        assertEquals(AutoCapturePolicy.Mode.MEASURING,recovered.mode); assertEquals("表面温度",shortStatus(recovered));
        assertEquals(Cb360PointTemperature.Problem.NONE,recovered.primaryProblem);
        assertFalse(recovered.message.contains("温度过高"));
        policy.correctionStarted(1500,false); assertEquals("校正中",shortStatus(policy.snapshot()));
        policy.reset(); assertEquals("等待测温",shortStatus(policy.snapshot()));
        assertEquals(Cb360PointTemperature.Problem.UNKNOWN,policy.snapshot().primaryProblem);
    }
    @Test public void exhaustedRetryBudgetStillExplainsSignalFailureInsteadOfInferringDistance() {
        AutoCapturePolicy policy=new AutoCapturePolicy();
        assertTrue(faults(policy,0,2000).requestCorrection); policy.correctionStarted(2000);
        assertTrue(faults(policy,2250,12000).requestCorrection); policy.correctionStarted(12000);
        assertTrue(faults(policy,12250,42000).requestCorrection); policy.correctionStarted(42000);
        AutoCapturePolicy.Snapshot saturated=fault(policy,42250,0);
        assertEquals(3,saturated.attempts); assertFalse(saturated.requestCorrection);
        assertTrue(saturated.message.contains("超出可测量范围"));
        AutoCapturePolicy.Snapshot signal=policy.update(42500,0,true,true,false,false,Cb360PointTemperature.Problem.SIGNAL,false,true);
        assertTrue(signal.message.contains("超出信号范围"));
        assertFalse(signal.requestCorrection); assertFalse(signal.message.contains("距离"));
    }
    @Test public void manualObservationDoesNotPromoteAnUnderlyingRangeProblemToAnAutomaticTemperatureClaim() {
        for(boolean declaredFar:new boolean[]{false,true}) {
            AutoCapturePolicy.Snapshot state=new AutoCapturePolicy().update(0,0,true,true,!declaredFar,declaredFar,
                    Cb360PointTemperature.Problem.RANGE_HIGH,false,true);
            assertEquals("观察温差",state.statusLabel);
            assertEquals(Cb360PointTemperature.Problem.RANGE_HIGH,state.primaryProblem);
            assertFalse(state.message.contains("温度过高")); assertFalse(state.requestCorrection);
        }
    }
    @Test public void directedRangeFailuresCancelPendingRepairAndKeepTheExistingRecoveryGate() {
        for(Cb360PointTemperature.Problem problem:new Cb360PointTemperature.Problem[]{
                Cb360PointTemperature.Problem.RANGE_LOW,Cb360PointTemperature.Problem.RANGE_HIGH}) {
            AutoCapturePolicy policy=new AutoCapturePolicy(); assertTrue(faults(policy,0,2000).requestCorrection);
            AutoCapturePolicy.Snapshot range=policy.update(2250,0,true,true,false,false,problem,false,true);
            assertFalse(range.requestCorrection); assertNull(range.correctionReason); assertEquals(0,range.attempts);
            AutoCapturePolicy.Snapshot first=valid(policy,2500,0);
            assertEquals(AutoCapturePolicy.Mode.RECOVERING,first.mode);
            for(long now:new long[]{2750,3000,3250}) assertEquals(AutoCapturePolicy.Mode.RECOVERING,valid(policy,now,0).mode);
            assertEquals(AutoCapturePolicy.Mode.MEASURING,valid(policy,3500,0).mode);
        }
    }
}
