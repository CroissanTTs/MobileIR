package com.zane.cb360.protocol;

import java.util.Arrays;

/** CB360 2.0.12 layout: each FPA profile has K and two adjacent 600-point distance curves. */
public final class Cb360Calibration {
    public static final int CURVE_LENGTH=600, DISTANCE_COUNT=2, K_LENGTH=11040;
    public final int count;
    private final short[] temperatures,k,curves;
    private final int maxCurveStep;
    public Cb360Calibration(short[] temperatures,short[] k,short[] curves) {
        if(temperatures==null || k==null || curves==null) throw new IllegalArgumentException("设备校准数据缺失");
        count=checkedCount(temperatures.length);
        if(k.length!=count*K_LENGTH || curves.length!=count*DISTANCE_COUNT*CURVE_LENGTH)
            throw new IllegalArgumentException("不是 CB360 双距离 600 点校准格式");
        this.temperatures=temperatures.clone(); this.k=k.clone(); this.curves=curves.clone();
        for(int p=0;p<count;p++) {
            if(this.temperatures[p]<-2000 || this.temperatures[p]>6000
                    || (p>0 && this.temperatures[p]<=this.temperatures[p-1]))
                throw new IllegalArgumentException("设备 FPA 温度档位表无效");
            boolean zero=true,erased=true;
            for(int j=p*K_LENGTH;j<(p+1)*K_LENGTH;j++) { zero &= this.k[j]==0; erased &= this.k[j]==-1; }
            if(zero || erased) throw new IllegalArgumentException("设备 K 档位为空白");
        }
        int maxStep=0;
        for(int p=0;p<curveCount();p++) {
            int start=p*CURVE_LENGTH;
            if(this.curves[start]<=0) throw new IllegalArgumentException("设备测温曲线为空白或无效");
            for(int j=start+1;j<start+CURVE_LENGTH;j++) {
                if(this.curves[j]<=this.curves[j-1]) throw new IllegalArgumentException("设备测温曲线格式未通过检查，请导出诊断");
                maxStep=Math.max(maxStep,this.curves[j]-this.curves[j-1]);
            }
        }
        maxCurveStep=maxStep;
    }
    public static int checkedCount(int count) {
        // HostCalibration JNI exposes an array of ten FPA temperatures.
        if(count<2 || count>10) throw new IllegalArgumentException("CB360 FPA 档位数必须为 2 至 10");
        return count;
    }
    public static int curveReadLength(int count) {
        int n=checkedCount(count)*CURVE_LENGTH*DISTANCE_COUNT*2;
        return n%64==0?n+1:n;
    }
    public static short[] decodeCurveResponse(int count,byte[] response) {
        if(response==null || response.length!=curveReadLength(count)) throw new IllegalArgumentException("CB360 曲线响应长度不符");
        return Protocol.shorts(Arrays.copyOf(response,checkedCount(count)*CURVE_LENGTH*DISTANCE_COUNT*2));
    }
    public int curveCount() { return count*DISTANCE_COUNT; }
    public int maxCurveStep() { return maxCurveStep; }
    public short[] temperatureTable() { return temperatures.clone(); }
    public short[] kTable() { return k.clone(); }
    public short[] curveTable() { return curves.clone(); }
    public short[] kFor(int index) {
        if(index<0 || index>=count) throw new IllegalArgumentException("设备 K 档位越界");
        return Arrays.copyOfRange(k,index*K_LENGTH,(index+1)*K_LENGTH);
    }
    public boolean covers(int t) { return t>temperatures[0] && t<temperatures[count-1]; }
    public int desiredIndex(int t,int active) {
        if(!covers(t)) throw new IllegalArgumentException("内部温度超出可用 FPA 校准区间");
        for(int i=1;i<count;i++) if(t<temperatures[i]) {
            // Factory changeR selects the upper bracket, retaining a neighboring active profile within 0.5℃.
            if(active==i-1 && t-temperatures[i-1]<50) return active;
            if(active==i+1 && temperatures[i]-t<50) return active;
            return i;
        }
        return count-1;
    }
}
