package com.zane.cb360;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;
public class StreamingFrameBatchTest {
    private byte[] frame(int shutter,int k,int id) { byte[] b=new byte[22320];b[24]=(byte)shutter;b[30]=(byte)k;b[100]=(byte)id;return b; }
    @Test public void dropsWholeOldOpenFramesButPreservesShutterAndKTransitions() {
        byte[] a=frame(0,4,1),b=frame(0,4,2),c=frame(1,4,3),d=frame(1,4,4),e=frame(1,4,5),f=frame(0,4,6),g=frame(0,5,7);
        java.util.List<byte[]> frames=StreamingFrameBatch.latest(Arrays.asList(a,b,c,d,e,f,g));
        assertEquals(5,frames.size());assertSame(b,frames.get(0));assertSame(c,frames.get(1));assertSame(e,frames.get(2));assertSame(f,frames.get(3));assertSame(g,frames.get(4));
        assertEquals(4,a[30]);assertEquals(1,a[100]);
    }
}
