package com.zane.cb360.protocol;

import org.junit.Test;
import java.io.*;
import java.util.Arrays;
import static org.junit.Assert.*;

/** Real curve response from the user's 2026-10-02 CB360 session. Other inputs isolate curve validation. */
public class CapturedCalibrationTest {
    static byte[] fixture(String name) throws IOException {
        try(InputStream input=CapturedCalibrationTest.class.getResourceAsStream("/cb360-noh-an00/"+name)) {
            if(input==null) throw new IOException("Missing captured fixture "+name);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(); byte[] chunk=new byte[4096]; int n;
            while((n=input.read(chunk))!=-1) bytes.write(chunk,0,n);
            return bytes.toByteArray();
        }
    }
    @Test public void unknownCapturedCurvesStayBlockedWithActionableExplanation() throws Exception {
        short[] curves=Protocol.shorts(fixture("curves-le16.raw"));
        assertEquals(6*1700,curves.length);
        short[] table={500,1000,1500,2000,2500,3000};
        short[] k=new short[6*11040]; Arrays.fill(k,(short)8192);
        IllegalArgumentException error=assertThrows(IllegalArgumentException.class,
                ()->new Calibration(table,k,curves));
        assertEquals("设备测温曲线与当前算法不匹配；请导出诊断",error.getMessage());
    }

    @Test public void capturedFrameStillPassesGeometryValidation() throws Exception {
        byte[] frame=fixture("frame-le16.raw");
        assertEquals(Protocol.FRAME_BYTES,frame.length);
        assertTrue(Protocol.validHeader(frame,0));
        assertEquals(42,Protocol.shorts(frame)[1]);
    }
}
