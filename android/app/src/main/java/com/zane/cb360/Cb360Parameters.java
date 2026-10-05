package com.zane.cb360;

import com.zane.cb360.protocol.*;
import com.zane.cb360.protocol.Cb360Calibration;

/** CB360's active Module/Host entrance, distinct from the retained old MobIR MeasureParam entrance. */
public final class Cb360Parameters {
    private Cb360Parameters() { }
    public static HostCalibration host(Cb360Calibration calibration) {
        HostCalibration host=new HostCalibration(); host.ucFocusNum=calibration.count;
        short[] t=calibration.temperatureTable();
        for(int i=0;i<t.length;i++) host.gFocusArray[i]=t[i]/100f;
        host.usCurveTemperatureNumber=(char)Cb360Calibration.CURVE_LENGTH;
        return host;
    }
    public static SensorCalibrationState from(short[] h,Cb360Calibration calibration,float distance) {
        if(h==null || h.length!=120 || h[0]!=(short)0xaa55 || h[2]!=120 || h[3]!=92)
            throw new IllegalArgumentException("参数行格式不匹配");
        if(h[15]<0 || h[15]>=calibration.count) throw new IllegalArgumentException("设备活动档位越界");
        if(h[12]!=0 && h[12]!=1) throw new IllegalArgumentException("快门状态未知");
        if(distance!=.5f && distance!=1f) throw new IllegalArgumentException("请选择 0.5m 或 1m 距离补偿档");
        if(h[80]<=0 || h[83]<=0) throw new IllegalArgumentException("设备近远测温系数缺失");
        SensorCalibrationState p=new SensorCalibrationState();
        p.fRealTimeShutterTemp=sensor(h[9]); p.fRealTimeLensTemp=sensor(h[10]);
        // CB360 sensor conversion is distinct from other product layouts.
        p.fRealTimeFocusTemp=SensorTemperature.fpa(h[11])/100f;
        if(!calibration.covers(Math.round(p.fRealTimeFocusTemp*100))) throw new IllegalArgumentException("内部温度超出可用 FPA 校准区间");
        p.fNearB=h[79]/100f; p.fNearKf=h[80]/10000f;
        p.fFarB=h[82]/100f; p.fFarKf=h[83]/10000f;
        if(h[86]>=9000 && h[86]<=11000) { p.fNearB2=h[85]/100f; p.fNearKf2=h[86]/10000f; }
        if(h[88]>=9000 && h[88]<=11000) { p.fFarB2=h[87]/100f; p.fFarKf2=h[88]/10000f; }
        p.fRealDistance=distance; p.ucFocusGear=h[15]; p.bOrdinaryShutter=h[12]; p.bKjCalc=10000;
        return p;
    }
    /** Crosses the calibration 0.1℃ signal steps after positive gain scaling. */
    public static int probeStep(Cb360Calibration calibration,SensorCalibrationState p) {
        double scale=Math.min((double)p.fNearKf*p.fNearKf2,(double)p.fFarKf*p.fFarKf2);
        if(Double.isNaN(scale) || Double.isInfinite(scale) || scale<=0) throw new IllegalArgumentException("设备测温比例系数无效");
        double step=Math.max(64,Math.ceil((calibration.maxCurveStep()+2)/scale)+2);
        if(step>=Short.MAX_VALUE) throw new IllegalArgumentException("设备测温比例系数超出可核验范围");
        return (int)step;
    }
    private static boolean finite(float value) { return !Float.isNaN(value) && !Float.isInfinite(value); }
    private static float sensor(short adc) {
        int c=SensorTemperature.sensor(adc);
        if(c<0 || c>=6000) throw new IllegalArgumentException("内部传感器温度超出已验证区间");
        return c/100f;
    }
}
