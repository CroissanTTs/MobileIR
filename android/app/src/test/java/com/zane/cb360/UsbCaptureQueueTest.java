package com.zane.cb360;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public class UsbCaptureQueueTest {
    @Test public void recreatedActivityCannotOpenUntilOldSessionFinallyCloses() throws Exception {
        CountDownLatch closing=new CountDownLatch(1),release=new CountDownLatch(1),opened=new CountDownLatch(1);
        AtomicBoolean closed=new AtomicBoolean(),overlap=new AtomicBoolean();
        UsbCaptureQueue.execute(()->{ closing.countDown(); try { release.await(); } catch(InterruptedException e) { Thread.currentThread().interrupt(); } finally { closed.set(true); } });
        assertTrue(closing.await(2,TimeUnit.SECONDS));
        UsbCaptureQueue.execute(()->{ overlap.set(!closed.get()); opened.countDown(); });
        try { assertFalse("new USB open ran during old cleanup",opened.await(100,TimeUnit.MILLISECONDS)); }
        finally { release.countDown(); }
        assertTrue(opened.await(2,TimeUnit.SECONDS)); assertFalse(overlap.get());
    }
    @Test public void cancelledInitializationStillFinishesCleanupBeforeQueuedReconnect() throws Exception {
        CountDownLatch initialization=new CountDownLatch(1),cancel=new CountDownLatch(1),finished=new CountDownLatch(1);
        AtomicBoolean cleanup=new AtomicBoolean(),observedCleanup=new AtomicBoolean();
        UsbCaptureQueue.execute(()->{
            try { initialization.countDown(); cancel.await(); return; }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { cleanup.set(true); }
        });
        assertTrue(initialization.await(2,TimeUnit.SECONDS));
        UsbCaptureQueue.execute(()->{ observedCleanup.set(cleanup.get()); finished.countDown(); });
        cancel.countDown(); assertTrue(finished.await(2,TimeUnit.SECONDS)); assertTrue(observedCleanup.get());
    }
}
