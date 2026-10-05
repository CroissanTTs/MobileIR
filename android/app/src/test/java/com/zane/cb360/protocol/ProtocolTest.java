package com.zane.cb360.protocol;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class ProtocolTest {
    private byte[] frame(int seed) {
        byte[] frame=new byte[Protocol.FRAME_BYTES];
        Arrays.fill(frame,(byte)seed);
        frame[0]=0x55; frame[1]=(byte)0xaa; frame[4]=120; frame[5]=0; frame[6]=92; frame[7]=0;
        return frame;
    }
    private byte[] concat(byte[]... arrays) {
        int n=0; for(byte[] a:arrays) n+=a.length;
        byte[] result=new byte[n]; int p=0;
        for(byte[] a:arrays) { System.arraycopy(a,0,result,p,a.length); p+=a.length; }
        return result;
    }
    private Calibration calibration() {
        short[] k=new short[22080]; Arrays.fill(k,(short)8192);
        short[] curves=new short[3400];
        for(int c=0;c<2;c++) for(int i=0;i<1700;i++) curves[c*1700+i]=(short)(1000+i);
        return new Calibration(new short[]{1000,4000},k,curves);
    }
    @Test public void commandHasExactLittleEndianLayout() {
        assertArrayEquals(new byte[]{71,101,116,65,114,109,80,97,114,97,109,61,(byte)232,1,0,0,2,0}, Protocol.readCommand(488,2));
        assertEquals(18,Protocol.readCommand(300,51201).length);
    }
    @Test public void refusesUnrelatedFlashPagesAndOversizeRead() {
        assertThrows(IllegalArgumentException.class,()->Protocol.readCommand(128,2048));
        assertThrows(IllegalArgumentException.class,()->Protocol.readCommand(488,32));
        assertThrows(IllegalArgumentException.class,()->Protocol.readCommand(462,65536));
    }
    @Test public void doesNotEmitWithoutConfirmingNextFrame() {
        FrameAssembler a=new FrameAssembler(); byte[] one=frame(1);
        assertTrue(a.feed(one,one.length).isEmpty());
        assertArrayEquals(one,a.feed(frame(2),Protocol.FRAME_BYTES).get(0));
    }
    @Test public void handlesArbitraryFragmentsAndFalseMarkers() {
        byte[] first=frame(7); first[400]=0x55; first[401]=(byte)0xaa;
        byte[] all=concat(new byte[]{0x55,(byte)0xaa,1,2,3},first,frame(8),frame(9));
        FrameAssembler assembler=new FrameAssembler(); List<byte[]> received=new ArrayList<>();
        for(int p=0;p<all.length;p+=137) {
            byte[] chunk=Arrays.copyOfRange(all,p,Math.min(p+137,all.length)); received.addAll(assembler.feed(chunk,chunk.length));
        }
        assertEquals(2,received.size()); assertArrayEquals(first,received.get(0)); assertArrayEquals(frame(8),received.get(1));
        assertTrue(assembler.bufferedBytes()<=3*Protocol.FRAME_BYTES);
    }
    @Test public void recoversAfterLostByteWithoutEmittingCorruptFrame() {
        byte[] all=concat(Arrays.copyOf(frame(1),Protocol.FRAME_BYTES-1),frame(2),frame(3));
        List<byte[]> result=new FrameAssembler().feed(all,all.length);
        assertEquals(1,result.size()); assertArrayEquals(frame(2),result.get(0));
    }
    @Test public void rejectsWrongGeometry() {
        byte[] bad=frame(1); bad[4]=121;
        assertFalse(Protocol.validHeader(bad,0));
    }
    @Test public void boundedNoiseAndSplitHeaderDoNotLoseSync() {
        FrameAssembler assembler=new FrameAssembler();
        assembler.feed(new byte[Protocol.FRAME_BYTES*10],Protocol.FRAME_BYTES*10);
        assertTrue(assembler.bufferedBytes()<Protocol.FRAME_BYTES);
        byte[] all=concat(frame(1),frame(2));
        assertTrue(assembler.feed(new byte[]{all[0]},1).isEmpty());
        assertEquals(1,assembler.feed(Arrays.copyOfRange(all,1,all.length),all.length-1).size());
    }
    @Test public void calibrationBoundsAndBlankData() {
        assertEquals(15,Calibration.checkedCount(15));
        assertThrows(IllegalArgumentException.class,()->Calibration.checkedCount(65535));
        assertThrows(IllegalArgumentException.class,()->Calibration.checkedCount(1));
        assertThrows(IllegalArgumentException.class,()->new Calibration(new short[]{1000,4000},new short[22080],new short[3400]));
        Calibration c=calibration();
        assertEquals(11040,c.kFor(1).length);
        assertThrows(IllegalArgumentException.class,()->c.kFor(2));
        assertTrue(c.covers(2500)); assertFalse(c.covers(5000));
    }
    @Test public void rejectsBadCalibrationLengthsAndNonIncreasingTable() {
        Calibration c=calibration();
        assertThrows(IllegalArgumentException.class,()->new Calibration(new short[]{4000,1000},c.k,c.curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,new short[5],c.curves));
        short[] blank=new short[22080]; Arrays.fill(blank,(short)-1);
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,blank,c.curves));
        short[] corrupt=c.curves.clone(); corrupt[800]=0;
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,c.k,corrupt));
    }
    @Test public void temperaturesRequireAllPrerequisitesAndFreshFrame() {
        assertNull(ReadingGate.reason(true,true,false,true,36.5f,0));
        assertNotNull(ReadingGate.reason(false,true,false,true,36.5f,0));
        assertNotNull(ReadingGate.reason(true,false,false,true,36.5f,0));
        assertNotNull(ReadingGate.reason(true,true,true,true,36.5f,0));
        assertNotNull(ReadingGate.reason(true,true,false,false,36.5f,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,Float.NaN,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,Float.POSITIVE_INFINITY,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,50,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,36.5f,1501));
        assertNotNull(ReadingGate.reason(true,true,false,true,36.5f,-1));
    }

    @Test public void onlyExactCalibrationReadLengthsAreAllowed() {
        for (int length=2; length<=30; length+=2) assertEquals(18,Protocol.readCommand(487,length).length);
        assertEquals(18,Protocol.readCommand(490,1).length);
        for (int count=2; count<=15; count++) assertEquals(18,Protocol.readCommand(462,count*3400).length);
        for (int page : new int[]{300,325,350,375,400,425,450}) {
            byte[] command=Protocol.readCommand(page,51201);
            assertEquals(1,command[16]&255); assertEquals(200,command[17]&255);
        }
        for (int[] request : new int[][]{{-1,2},{65536,2},{487,0},{487,1},{487,31},{490,2},{462,2},{462,3400},{462,51002},{300,51200},{301,51201}}) {
            assertThrows(IllegalArgumentException.class,()->Protocol.readCommand(request[0],request[1]));
        }
    }

    @Test public void headerValidationChecksBoundsAndLittleEndianGeometry() {
        byte[] all=concat(new byte[]{1,2,3},frame(1));
        assertTrue(Protocol.validHeader(all,3));
        assertFalse(Protocol.validHeader(all,0));
        assertFalse(Protocol.validHeader(all,-1));
        assertFalse(Protocol.validHeader(all,Integer.MAX_VALUE));
        assertFalse(Protocol.validHeader(all,all.length-7));
        assertFalse(Protocol.validHeader(null,0));
        byte[] bad=frame(1); bad[5]=1; assertFalse(Protocol.validHeader(bad,0));
        bad=frame(1); bad[7]=1; assertFalse(Protocol.validHeader(bad,0));
        bad=frame(1); bad[0]=(byte)0xaa; bad[1]=0x55; assertFalse(Protocol.validHeader(bad,0));
    }

    @Test public void shortsPreserveSignedLittleEndianWordsAndRejectOddInput() {
        assertArrayEquals(new short[]{0,32767,Short.MIN_VALUE,-1,0x1234},Protocol.shorts(new byte[]{0,0,-1,127,0,-128,-1,-1,0x34,0x12}));
        assertArrayEquals(new short[0],Protocol.shorts(new byte[0]));
        assertThrows(IllegalArgumentException.class,()->Protocol.shorts(new byte[]{1}));
        assertThrows(IllegalArgumentException.class,()->Protocol.shorts(null));
    }

    @Test public void splitGeometryAndOneByteFeedsKeepTheUnconfirmedFrame() {
        byte[] first=frame(1), second=frame(2), all=concat(first,second);
        for (int split=1;split<8;split++) {
            FrameAssembler a=new FrameAssembler();
            assertTrue(a.feed(Arrays.copyOfRange(all,0,split),split).isEmpty());
            List<byte[]> received=a.feed(Arrays.copyOfRange(all,split,all.length),all.length-split);
            assertEquals(1,received.size()); assertArrayEquals(first,received.get(0));
            assertEquals(Protocol.FRAME_BYTES,a.bufferedBytes());
        }
        FrameAssembler a=new FrameAssembler(); List<byte[]> received=new ArrayList<>();
        for (byte value:all) received.addAll(a.feed(new byte[]{value},1));
        assertEquals(1,received.size()); assertArrayEquals(first,received.get(0));
        assertEquals(Protocol.FRAME_BYTES,a.bufferedBytes());
    }

    @Test public void hugeInputReturnsIndependentFramesAndKeepsOnlyLast() {
        byte[][] frames=new byte[20][];
        for(int i=0;i<frames.length;i++) frames[i]=frame(i+1);
        byte[] input=concat(frames); FrameAssembler a=new FrameAssembler();
        List<byte[]> received=a.feed(input,input.length);
        assertEquals(19,received.size()); assertEquals(Protocol.FRAME_BYTES,a.bufferedBytes());
        input[100]=0; received.get(0)[100]=0;
        assertArrayEquals(frames[1],received.get(1));
        assertArrayEquals(frames[19],a.feed(frame(21),Protocol.FRAME_BYTES).get(0));
    }

    @Test public void misplacedFullHeaderInsideDamagedFrameDoesNotBecomeAFrame() {
        byte[] damaged=Arrays.copyOf(frame(1),Protocol.FRAME_BYTES-1);
        System.arraycopy(frame(7),0,damaged,300,8);
        byte[] all=concat(damaged,frame(2),frame(3));
        List<byte[]> received=new FrameAssembler().feed(all,all.length);
        assertEquals(1,received.size()); assertArrayEquals(frame(2),received.get(0));
    }

    @Test public void wrongNextGeometryIsRescannedBeforePublishing() {
        byte[] bad=frame(2); bad[6]=91;
        byte[] all=concat(frame(1),bad,frame(3),frame(4));
        List<byte[]> received=new FrameAssembler().feed(all,all.length);
        assertEquals(1,received.size()); assertArrayEquals(frame(3),received.get(0));
    }

    @Test public void feedRejectsInvalidLengthsWithoutChangingPendingData() {
        FrameAssembler a=new FrameAssembler(); a.feed(frame(1),Protocol.FRAME_BYTES);
        assertThrows(IllegalArgumentException.class,()->a.feed(null,0));
        assertThrows(IllegalArgumentException.class,()->a.feed(new byte[5],-1));
        assertThrows(IllegalArgumentException.class,()->a.feed(new byte[5],6));
        assertTrue(a.feed(new byte[]{99},0).isEmpty());
        assertArrayEquals(frame(1),a.feed(frame(2),Protocol.FRAME_BYTES).get(0));
    }

    @Test public void calibrationRejectsBlankIndividualProfilesAndCurvePlateaus() {
        Calibration c=calibration(); short[] k=c.k.clone();
        Arrays.fill(k,11040,k.length,(short)0);
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,k,c.curves));
        Arrays.fill(k,11040,k.length,(short)-1);
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,k,c.curves));
        short[] curves=c.curves.clone(); curves[1900]=curves[1899];
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,c.k,curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(c.temperatures,c.k,new short[3401]));
        assertThrows(IllegalArgumentException.class,()->new Calibration(new short[]{1000,1000},c.k,c.curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(new short[]{-5001,4000},c.k,c.curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(new short[]{1000,15001},c.k,c.curves));
    }

    @Test public void calibrationCopiesInputsAndReturnsIndependentKProfiles() {
        Calibration source=calibration();
        short[] temperatures=source.temperatures.clone(), k=source.k.clone(), curves=source.curves.clone();
        Calibration c=new Calibration(temperatures,k,curves);
        temperatures[0]=30000; k[0]=0; curves[0]=0;
        assertEquals(1000,c.temperatures[0]); assertEquals(8192,c.k[0]); assertEquals(1000,c.curves[0]);
        c.temperatures[0]=30000; c.k[0]=0;
        assertTrue(c.covers(1000)); assertTrue(c.covers(4000));
        assertFalse(c.covers(999)); assertFalse(c.covers(4001));
        short[] first=c.kFor(0); assertEquals(8192,first[0]); first[0]=0;
        assertEquals(8192,c.kFor(0)[0]);
        assertThrows(IllegalArgumentException.class,()->c.kFor(-1));
        assertThrows(IllegalArgumentException.class,()->c.kFor(Integer.MAX_VALUE));
    }

    @Test public void calibrationAcceptsFullCountRangeAndRejectsNullArrays() {
        Calibration source=calibration();
        assertThrows(IllegalArgumentException.class,()->new Calibration(null,source.k,source.curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(source.temperatures,null,source.curves));
        assertThrows(IllegalArgumentException.class,()->new Calibration(source.temperatures,source.k,null));
        for(int count=2;count<=15;count++) {
            short[] temperatures=new short[count], k=new short[count*11040], curves=new short[count*1700];
            Arrays.fill(k,(short)8192);
            for(int p=0;p<count;p++) { temperatures[p]=(short)(-5000+p*1000); for(int i=0;i<1700;i++) curves[p*1700+i]=(short)(1000+i); }
            assertEquals(count,new Calibration(temperatures,k,curves).count);
        }
        for(int count:new int[]{-1,0,1,16,Integer.MAX_VALUE}) assertThrows(IllegalArgumentException.class,()->Calibration.checkedCount(count));
    }

    @Test public void readingGateAcceptsOnlyInclusiveVerificationBoundaries() {
        assertNull(ReadingGate.reason(true,true,false,true,28f,1500));
        assertNull(ReadingGate.reason(true,true,false,true,40f,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,Math.nextDown(28f),0));
        assertNotNull(ReadingGate.reason(true,true,false,true,Math.nextUp(40f),0));
        assertNotNull(ReadingGate.reason(true,true,false,true,Float.NEGATIVE_INFINITY,0));
        assertNotNull(ReadingGate.reason(true,true,false,true,36.5f,Long.MAX_VALUE));
    }

    @Test public void calibrationRejectsStrictlyIncreasingNegativeCurveProfile() {
        Calibration source=calibration(); short[] curves=source.curves.clone();
        for(int i=0;i<1700;i++) curves[i]=(short)(i-1700);
        assertThrows(IllegalArgumentException.class,()->new Calibration(source.temperatures,source.k,curves));
    }

    @Test public void calibrationRejectsStrictlyIncreasingCurveProfileStartingAtZero() {
        Calibration source=calibration(); short[] curves=source.curves.clone();
        for(int i=0;i<1700;i++) curves[1700+i]=(short)i;
        assertThrows(IllegalArgumentException.class,()->new Calibration(source.temperatures,source.k,curves));
    }

    @Test public void nativeTemperatureTableCopySurvivesPublicAndReturnedArrayMutation() {
        Calibration c=calibration(); c.temperatures[0]=30000;
        short[] nativeTable=c.temperatureTable();
        assertArrayEquals(new short[]{1000,4000},nativeTable);
        nativeTable[0]=0;
        assertArrayEquals(new short[]{1000,4000},c.temperatureTable());
    }

    @Test public void nativeCurveTableCopySurvivesPublicAndReturnedArrayMutation() {
        Calibration c=calibration(); c.curves[0]=-1;
        short[] nativeCurves=c.curveTable();
        assertEquals(1000,nativeCurves[0]); assertEquals(3400,nativeCurves.length);
        nativeCurves[0]=0;
        assertEquals(1000,c.curveTable()[0]);
    }
}
