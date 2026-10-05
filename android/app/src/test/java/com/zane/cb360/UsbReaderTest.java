package com.zane.cb360;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;

public class UsbReaderTest {
    @Test public void joinsFragmentsWithoutReturningPartiallyFilledCalibration() throws Exception {
        AtomicInteger offset=new AtomicInteger();
        UsbReader reader=new UsbReader((b,o,n,t)->{int size=Math.min(3,n); for(int i=0;i<size;i++) b[o+i]=(byte)offset.getAndIncrement(); return size;},()->0);
        assertArrayEquals(new byte[]{0,1,2,3,4,5,6},reader.exact(7,100,()->false));
    }
    @Test public void timeoutIncludesPartialByteCount() {
        AtomicLong clock=new AtomicLong();
        UsbReader reader=new UsbReader((b,o,n,t)->{clock.addAndGet(100); return o==0?2:-1;},clock::get);
        IOException error=assertThrows(IOException.class,()->reader.exact(7,300,()->false));
        assertTrue(error.getMessage().contains("2/7"));
    }
    @Test public void cancellationPreventsAnotherReadAndOversizeIsRejected() {
        AtomicInteger calls=new AtomicInteger();
        UsbReader reader=new UsbReader((b,o,n,t)->{calls.incrementAndGet(); return -1;},()->0);
        assertThrows(IOException.class,()->reader.exact(7,300,()->true));
        assertEquals(0,calls.get());
        assertThrows(IllegalArgumentException.class,()->reader.exact(65536,300,()->false));
    }
}
