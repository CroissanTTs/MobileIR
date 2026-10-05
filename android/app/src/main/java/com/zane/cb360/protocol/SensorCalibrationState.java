// SPDX-License-Identifier: MIT
package com.zane.cb360.protocol;

/** One frame of sensor, shutter-reference and compensation state; no JNI ABI. */
public final class SensorCalibrationState {
    public int bChangeRangeFlag;
    public int bKjCalc;
    public int bNucShutterFlag;
    public int bOrdinaryShutter;
    public float fCoefA1;
    public float fCoefA2;
    public float fCoefB1;
    public float fCoefB2;
    public float fCoefC1;
    public float fCoefC2;
    public float fCurrentLensTemp;
    public float fCurrentShutterTemp;
    public float fHighLensCorrK;
    public float fHighShutterCorrCoff;
    public float fHighShutterCorrCoff1;
    public float fHighShutterCorrCoff2;
    public float fInitHighLensCorrK;
    public float fInitLowLensCorrK;
    public float fLastFocusTemp;
    public float fLastLensTemp;
    public float fLastShutterTemp;
    public float fLowLensCorrK;
    public float fLowShutterCorrCoff;
    public float fLowShutterCorrCoff1;
    public float fLowShutterCorrCoff2;
    public float fOrinalShutterTemp;
    public float fRealTimeFocusTemp;
    public float fRealTimeLensTemp;
    public float fRealTimeShutterTemp;
    public short sCurrentShutterValue;
    public short sLastShutterValue;
    public int ucFocusGear;
    public int ucMtGear;
    public float fNearKf = 1.0f;
    public float fNearB = 0.0f;
    public float fFarKf = 1.0f;
    public float fFarB = 0.0f;
    public float fNearKf2 = 1.0f;
    public float fNearB2 = 0.0f;
    public float fFarKf2 = 1.0f;
    public float fFarB2 = 0.0f;
    public float fRealDistance = 1.0f;
    public int bLensCorrection = 1;
    public int bShutterCorrection = 0;
    public int bDistanceCompensate = 1;
    public int bEmissCorrection = 0;
    public int bTranssCorrection = 0;
    public float fEmissivity = 0.98f;
    public float fTransmittance = 1.0f;
    public float fReflectivity = 23.0f;
    public float fMinTemp = 0.0f;
    public float fMaxTemp = 60.0f;
    public int ucMtVersion = 1;
}
