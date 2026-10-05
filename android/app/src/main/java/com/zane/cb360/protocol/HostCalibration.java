// SPDX-License-Identifier: MIT
package com.zane.cb360.protocol;

/** Device calibration axes and optical defaults for the independent CB360 core. */
public final class HostCalibration {
    public int ucFocusNum;
    public char usCurveTemperatureNumber;
    public float[] gFocusArray = new float[10];
    public int ucDistanceNum = 1;
    public float[] gDistanceArray = {1.2f};
    public float fEmissivity = 0.98f;
    public float fTransmittance = 1.0f;
    public float fReflectTemp = 23.0f;
    public float fMinTemp = 0.0f;
    public float fMaxTemp = 60.0f;
}
