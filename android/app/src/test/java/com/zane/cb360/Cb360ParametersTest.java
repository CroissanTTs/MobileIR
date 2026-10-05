package com.zane.cb360;

import com.zane.cb360.protocol.*;
import com.zane.cb360.protocol.*;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class Cb360ParametersTest {
    private short[] header() throws Exception { return Arrays.copyOf(Protocol.shorts(Cb360CalibrationTest.captured("open-frame-le16.raw")),120); }
    @Test public void parsesActualNearFarCoefficientsAndFactoryFallbacks() throws Exception {
        SensorCalibrationState p=Cb360Parameters.from(header(),Cb360CalibrationTest.calibration(),1f);
        assertEquals(.35f,p.fNearB,.00001f); assertEquals(.9499f,p.fNearKf,.00001f);
        assertEquals(.45f,p.fFarB,.00001f); assertEquals(.99f,p.fFarKf,.00001f);
        assertEquals(0f,p.fNearB2,0); assertEquals(1f,p.fNearKf2,0);
        assertEquals(0f,p.fFarB2,0); assertEquals(1f,p.fFarKf2,0);
        assertEquals(SensorTemperature.fpa(header()[11])/100f,p.fRealTimeFocusTemp,.0001f);
    }
    @Test public void initializesTheFactoryHostTemperatureAxisAndFpaTable() throws Exception {
        HostCalibration h=Cb360Parameters.host(Cb360CalibrationTest.calibration());
        assertEquals(6,h.ucFocusNum); assertEquals(600,h.usCurveTemperatureNumber);
        assertArrayEquals(new float[]{13.22f,17.83f,22.47f,27.11f,31.76f,36.44f,0,0,0,0},h.gFocusArray,.0001f);
        assertEquals(0f,h.fMinTemp,0); assertEquals(60f,h.fMaxTemp,0);
    }
    @Test public void refusesInvalidActiveConfigAndMissingPrimaryCoefficient() throws Exception {
        Cb360Calibration c=Cb360CalibrationTest.calibration(); short[] h=header(); h[15]=6;
        assertThrows(IllegalArgumentException.class,()->Cb360Parameters.from(h,c,1f));
        h[15]=0; h[83]=-1;
        assertThrows(IllegalArgumentException.class,()->Cb360Parameters.from(h,c,1f));
        assertThrows(IllegalArgumentException.class,()->Cb360Parameters.from(header(),c,2f));
    }
    @Test public void selectsFactoryUpperFpaProfileAndEmitsExactTransientCommand() throws Exception {
        Cb360Calibration c=Cb360CalibrationTest.calibration();
        assertEquals(3,c.desiredIndex(2495,0)); assertEquals(2,c.desiredIndex(2250,2));
        assertEquals(3,c.desiredIndex(2300,2));
        byte[] command=Protocol.detectIndexCommand(3,6);
        assertArrayEquals(new byte[]{83,101,116,68,101,116,101,99,116,73,110,100,101,120,61,3,0},command);
        assertThrows(IllegalArgumentException.class,()->Protocol.detectIndexCommand(6,6));
        assertThrows(IllegalArgumentException.class,()->Protocol.detectIndexCommand(-1,6));
    }
    @Test public void scalesSaturationProbeBeyondNormalFactoryQuantizationSteps() throws Exception {
        Cb360Calibration calibration=Cb360CalibrationTest.calibration();
        SensorCalibrationState p=Cb360Parameters.from(header(),calibration,1f);
        assertEquals(7,calibration.maxCurveStep()); assertEquals(64,Cb360Parameters.probeStep(calibration,p));
        p.fNearKf=.01f;
        assertTrue(Cb360Parameters.probeStep(calibration,p)>900);
        p.fNearKf=.000001f;
        assertThrows(IllegalArgumentException.class,()->Cb360Parameters.probeStep(calibration,p));
    }
}
