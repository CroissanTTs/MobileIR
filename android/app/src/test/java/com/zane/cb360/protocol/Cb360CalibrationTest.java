package com.zane.cb360.protocol;

import org.junit.Test;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

public class Cb360CalibrationTest {
    public static byte[] captured(String name) throws IOException {
        try(InputStream in=Cb360CalibrationTest.class.getResourceAsStream("/cb360-noh-an00-011/"+name)) {
            if(in==null) throw new FileNotFoundException("Missing private capture "+name);
            ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[4096]; int n;
            while((n=in.read(b))!=-1) out.write(b,0,n); return out.toByteArray();
        }
    }
    public static Cb360Calibration calibration() throws IOException {
        return new Cb360Calibration(Protocol.shorts(captured("temperature-table-le16.raw")),
                Protocol.shorts(captured("k-le16.raw")),Protocol.shorts(Arrays.copyOf(captured("long-curve-response.bin"),14400)));
    }
    @Test public void acceptsUsersRealCalibrationUsingFactoryDouble600Layout() throws Exception {
        Cb360Calibration c=calibration();
        assertEquals(6,c.count); assertEquals(12,c.curveCount());
        assertArrayEquals(new short[]{1322,1783,2247,2711,3176,3644},c.temperatureTable());
        assertEquals(7200,c.curveTable().length); assertEquals(11040,c.kFor(3).length);
        assertEquals(2408,c.curveTable()[0]); assertEquals(2419,c.curveTable()[600]);
    }
    @Test public void readSizeMatchesFactoryUsbPacketTerminationRule() {
        assertEquals(14401,Cb360Calibration.curveReadLength(6));
        assertEquals(7200,Cb360Calibration.curveReadLength(3));
        assertEquals(4801,Cb360Calibration.curveReadLength(2));
    }
    @Test public void discardsOnlyTheExplicitFactoryProtocolByte() throws Exception {
        byte[] longResponse=captured("long-curve-response.bin");
        byte[] padded=Arrays.copyOf(longResponse,14401);
        assertArrayEquals(Protocol.shorts(Arrays.copyOf(longResponse,14400)),Cb360Calibration.decodeCurveResponse(6,padded));
        assertThrows(IllegalArgumentException.class,()->Cb360Calibration.decodeCurveResponse(6,longResponse));
        assertThrows(IllegalArgumentException.class,()->Cb360Calibration.decodeCurveResponse(6,new byte[14400]));
    }
    @Test public void rejectsWrongGroupingBlankKCorruptCurvesAndOversizedHostTable() throws Exception {
        Cb360Calibration c=calibration(); short[] t=c.temperatureTable(),k=c.kTable(),curve=c.curveTable();
        assertThrows(IllegalArgumentException.class,()->new Cb360Calibration(t,k,new short[10200]));
        short[] broken=curve.clone(); broken[600+20]=broken[600+19];
        assertThrows(IllegalArgumentException.class,()->new Cb360Calibration(t,k,broken));
        Arrays.fill(k,11040,22080,(short)-1);
        assertThrows(IllegalArgumentException.class,()->new Cb360Calibration(t,k,curve));
        assertThrows(IllegalArgumentException.class,()->Cb360Calibration.checkedCount(11));
        t[1]=t[0];
        assertThrows(IllegalArgumentException.class,()->new Cb360Calibration(t,c.kTable(),curve));
    }
    @Test public void doesNotExposeValidatedNativeArraysForMutation() throws Exception {
        Cb360Calibration c=calibration(); short[] curve=c.curveTable(),t=c.temperatureTable(),k=c.kFor(0);
        curve[0]=-1; t[0]=30000; k[0]=0;
        assertEquals(2408,c.curveTable()[0]); assertEquals(1322,c.temperatureTable()[0]);
        assertNotEquals(0,c.kFor(0)[0]);
    }
    @Test public void permitsOnlyKnownFactoryCurveReads() {
        for(int count=2;count<=10;count++) assertEquals(18,Protocol.readCommand(462,Cb360Calibration.curveReadLength(count)).length);
        assertThrows(IllegalArgumentException.class,()->Protocol.readCommand(462,14400));
    }
}