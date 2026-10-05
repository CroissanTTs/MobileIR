package com.zane.cb360;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Process lifetime queue: a recreated Activity must wait for the previous session's USB cleanup. */
final class UsbCaptureQueue {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(task->{
        Thread thread=new Thread(task,"cb360-usb"); thread.setDaemon(true); return thread;
    });
    private UsbCaptureQueue() {}
    static void execute(Runnable session) { WORKER.execute(session); }
}
