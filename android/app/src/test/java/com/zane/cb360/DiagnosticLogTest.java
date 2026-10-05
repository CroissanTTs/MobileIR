package com.zane.cb360;

import com.zane.cb360.protocol.Protocol;
import org.junit.Test;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.junit.Assert.*;

public class DiagnosticLogTest {
    @Test public void retainsTheWholeRisingReadingWithExactlyPairedRawSnapshots() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        for(int i=0;i<=140;i++) {
            byte[] raw=frame(false); raw[300]=(byte)(i/10);
            log.frame(raw,"{\"step\":"+(i/10)+",\"elapsed_ms\":"+(i*100)+"}",i*100);
            raw[300]=99;
        }
        Map<String,byte[]> zip=entries(log); String[] index=traceIndex(zip);
        assertEquals(16,index.length);
        for(int i=0;i<=14;i++) {
            String[] row=index[i+1].split(",",-1);
            assertEquals(i*1000,Long.parseLong(row[0]));
            assertEquals(i,zip.get(row[3])[300]);
            assertEquals("{\"step\":"+i+",\"elapsed_ms\":"+(i*1000)+"}",new String(zip.get(row[4]),"UTF-8"));
        }
    }
    @Test public void shutterAndKTransitionsAreCapturedBetweenPeriodicSamples() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        log.frame(frame(false),"open",1000);
        log.frame(frame(true),"closed",1050);
        log.frame(frame(false),"reopen",1100);
        byte[] nextK=frame(false); nextK[30]=2;
        log.frame(nextK,"K2",1150);
        log.frame(nextK,"same",1200);
        String[] index=traceIndex(entries(log)); assertEquals(5,index.length);
        assertEquals("1050,1,0",index[2].substring(0,index[2].indexOf(",measurement-trace/")));
        assertEquals("1150,0,2",index[4].substring(0,index[4].indexOf(",measurement-trace/")));
    }
    @Test public void traceEvictsByAgeAndByCountAndReconnectClearsTheTimeline() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        for(int i=0;i<=420;i++) log.frame(frame(false),"{}",i*1000);
        String[] byAge=traceIndex(entries(log));
        assertEquals(302,byAge.length); assertTrue(byAge[1].startsWith("120000,"));
        log.clearCapture(); assertFalse(entries(log).containsKey("measurement-trace/index.csv"));
        for(int i=0;i<500;i++) log.frame(frame(i%2==0),"{}",i);
        String[] byCount=traceIndex(entries(log));
        assertEquals(361,byCount.length); assertTrue(byCount[1].startsWith("140,"));
        log.frame(frame(false),"new clock",0);
        String[] reset=traceIndex(entries(log)); assertEquals(2,reset.length);
        assertTrue(reset[1].startsWith("0,"));
    }
    @Test public void traceRejectsInvalidTimeAndDoesNotInventMissingMeasurements() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        assertThrows(IllegalArgumentException.class,()->log.frame(frame(false),"{}",-1));
        log.frame(frame(false),null,100);
        Map<String,byte[]> zip=entries(log); String[] row=traceIndex(zip)[1].split(",",-1);
        assertEquals("",row[4]); assertTrue(zip.containsKey(row[3]));
        assertFalse(zip.containsKey("measurement-trace/sample-000001.json"));
    }
    private String[] traceIndex(Map<String,byte[]> zip) throws Exception {
        assertNotNull("Continuous measurements must survive until diagnostic export",zip.get("measurement-trace/index.csv"));
        return new String(zip.get("measurement-trace/index.csv"),"UTF-8").trim().split("\n");
    }
    @Test public void displayPairMetadataDoesNotReplaceWorkerTemperatureAndClearsOnReconnect() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        log.frame(frame(false),"{\"thermal_elapsed_ms\":100}");
        log.fusionSnapshot("{\"thermal_elapsed_ms\":90,\"rgb_elapsed_ms\":110}");
        Map<String,byte[]> zip=entries(log);
        assertEquals("{\"thermal_elapsed_ms\":100}",new String(zip.get("last-measurement.json"),"UTF-8"));
        assertEquals("{\"thermal_elapsed_ms\":90,\"rgb_elapsed_ms\":110}",new String(zip.get("last-fusion-display.json"),"UTF-8"));
        assertFalse(zip.containsKey("rgb.raw"));
        log.clearCapture(); assertFalse(entries(log).containsKey("last-fusion-display.json"));
        assertThrows(IllegalArgumentException.class,()->log.fusionSnapshot(null));
    }
    private Map<String,byte[]> entries(DiagnosticLog log) throws IOException {
        ByteArrayOutputStream output=new ByteArrayOutputStream(); log.export(output);
        Map<String,byte[]> result=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(output.toByteArray()))) {
            ZipEntry entry; byte[] buffer=new byte[4096];
            while((entry=zip.getNextEntry())!=null) {
                ByteArrayOutputStream bytes=new ByteArrayOutputStream(); int n;
                while((n=zip.read(buffer))!=-1) bytes.write(buffer,0,n);
                result.put(entry.getName(),bytes.toByteArray());
            }
        }
        return result;
    }
    private byte[] frame(boolean closed) {
        byte[] bytes=new byte[Protocol.FRAME_BYTES];
        bytes[0]=0x55; bytes[1]=(byte)0xaa; bytes[4]=120; bytes[6]=92;
        bytes[24]=(byte)(closed?1:0); return bytes;
    }
    @Test public void failedCurveValidationDoesNotDiscardEarlierResponses() throws Exception {
        DiagnosticLog log=new DiagnosticLog("CB360 verification 0.1.1 / test phone");
        byte[] table={1,0,2,0}, k=new byte[44160], curves=new byte[6800];
        Arrays.fill(k,(byte)7); Arrays.fill(curves,(byte)0xff);
        log.page(490,new byte[]{2}); log.page(488,new byte[]{2,0});
        log.page(487,table); log.page(300,new byte[51201]);
        log.calibrationK(k); log.page(462,curves);
        log.add("设备曲线格式不匹配");
        table[0]=99; k[0]=99; curves[0]=99;
        Map<String,byte[]> zip=entries(log);
        assertArrayEquals(new byte[]{2},zip.get("control/page-490.bin"));
        assertArrayEquals(new byte[]{1,0,2,0},zip.get("control/page-487.bin"));
        assertEquals(7,zip.get("calibration-k-le16.raw")[0]);
        assertEquals((byte)0xff,zip.get("control/page-462.bin")[0]);
        assertEquals(51201,zip.get("control/page-300.bin").length);
    }
    @Test public void keepsClosedAndReopenedFramesEvenAfterNewLiveFrames() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        byte[] closed=frame(true), reopened=frame(false), latest=frame(false);
        closed[300]=11; reopened[300]=22; latest[300]=33;
        log.frame(closed); log.frame(reopened); log.frame(latest);
        closed[300]=0; reopened[300]=0;
        Map<String,byte[]> zip=entries(log);
        assertEquals(11,zip.get("last-shutter-closed-frame-le16.raw")[300]);
        assertEquals(22,zip.get("first-shutter-reopened-frame-le16.raw")[300]);
        assertEquals(33,zip.get("last-frame-120x93-le16.raw")[300]);
    }
    @Test public void reconnectClearsOldCalibrationAndShutterFrames() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        log.page(490,new byte[]{2}); log.calibrationK(new byte[44160]); log.frame(frame(true));
        log.clearCapture(); log.frame(frame(false));
        Map<String,byte[]> zip=entries(log);
        assertFalse(zip.containsKey("control/page-490.bin"));
        assertFalse(zip.containsKey("calibration-k-le16.raw"));
        assertFalse(zip.containsKey("last-shutter-closed-frame-le16.raw"));
        assertFalse(zip.containsKey("first-shutter-reopened-frame-le16.raw"));
        assertTrue(zip.containsKey("last-frame-120x93-le16.raw"));
    }
    @Test public void newShutterCycleDoesNotExportReopenedFrameFromPreviousCycle() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        log.frame(frame(true)); log.frame(frame(false));
        log.frame(frame(true));
        Map<String,byte[]> zip=entries(log);
        assertTrue(zip.containsKey("last-shutter-closed-frame-le16.raw"));
        assertFalse(zip.containsKey("first-shutter-reopened-frame-le16.raw"));
    }
    @Test public void rejectsUnboundedAndUnrelatedCaptures() {
        DiagnosticLog log=new DiagnosticLog("test");
        assertThrows(IllegalArgumentException.class,()->log.page(128,new byte[2048]));
        assertThrows(IllegalArgumentException.class,()->log.page(462,new byte[65536]));
        assertThrows(IllegalArgumentException.class,()->log.calibrationK(new byte[331202]));
        assertThrows(IllegalArgumentException.class,()->log.frame(new byte[10]));
    }
    @Test public void exportsMeasurementWithItsMatchingShutterFrameAndClearsOldReopen() throws Exception {
        DiagnosticLog log=new DiagnosticLog("test");
        log.frame(frame(true),"{\"state\":\"closed\"}");
        log.frame(frame(false),"{\"state\":\"reopened\"}");
        log.frame(frame(false),"{\"state\":\"live\"}");
        Map<String,byte[]> zip=entries(log);
        assertEquals("{\"state\":\"live\"}",new String(zip.get("last-measurement.json"),"UTF-8"));
        assertEquals("{\"state\":\"closed\"}",new String(zip.get("last-shutter-closed-measurement.json"),"UTF-8"));
        assertEquals("{\"state\":\"reopened\"}",new String(zip.get("first-shutter-reopened-measurement.json"),"UTF-8"));
        log.frame(frame(true),"{}");
        assertFalse(entries(log).containsKey("first-shutter-reopened-measurement.json"));
    }
}
