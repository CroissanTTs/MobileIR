package com.zane.cb360;

import java.util.HashMap;
import java.util.Map;

/** Exact statistics of a user-selected rectangle. The face guide is display-only. */
public final class FaceRegionMeasurement {
    private static final int MAX_READS=2048;
    public enum Status { READY, EMPTY, BUDGET, UNAVAILABLE }
    private FaceRegionMeasurement() {}
    public static final class Result {
        public final Status status;
        public final MeasurementRegion region;
        public final int area,validCount,coolCount,highCount,invalidCount,conversions;
        public final boolean complete;
        public final float mean;
        public final Cb360PointTemperature.Problem problem;
        public final String reason;
        private Result(Status status,MeasurementRegion region,int valid,int cool,int high,int invalid,int conversions,
                       float mean,Cb360PointTemperature.Problem problem,String reason) {
            this.status=status;this.region=region;area=(region.right-region.left+1)*(region.bottom-region.top+1);
            validCount=valid;coolCount=cool;highCount=high;invalidCount=invalid;this.conversions=conversions;
            complete=status==Status.READY||status==Status.EMPTY;this.mean=mean;this.problem=problem;this.reason=reason;
        }
        public boolean ready() { return status==Status.READY; }
        public boolean contains(int x,int y) { return x>=region.left && x<=region.right && y>=region.top && y<=region.bottom; }
        public String countLabel() { return complete?"有效 "+validCount+" / "+area+" 像素":"统计未完成"; }
        public String details() {
            if(!complete)return reason;
            return countLabel()+" · 方框内全像素统计\n30＜T≤40℃ · 排除 ≤30℃ "+coolCount+
                    " / >40℃ "+highCount+" / 无效 "+invalidCount+" 个像素"+(reason==null?"":"\n"+reason);
        }
    }
    static Result unavailable(MeasurementRegion region) {
        return new Result(Status.UNAVAILABLE,region,0,0,0,0,0,Float.NaN,
                Cb360PointTemperature.Problem.UNKNOWN,"请切换到人体表面场景");
    }
    public static Result calculate(short[] signals,MeasurementRegion region,ThermalTools.Reader reader) {
        if(signals==null || signals.length!=10800 || region==null || reader==null)
            throw new IllegalArgumentException("人脸方框输入无效");
        Map<Short,Cb360PointTemperature.Result> cache=new HashMap<>();
        int valid=0,cool=0,high=0,invalid=0,belowDisplay=0;double sum=0;
        for(int y=region.top;y<=region.bottom;y++)for(int x=region.left;x<=region.right;x++) {
            short signal=signals[y*120+x];
            if(!cache.containsKey(signal)) {
                if(cache.size()>=MAX_READS)return new Result(Status.BUDGET,region,0,0,0,0,cache.size(),
                        Float.NaN,Cb360PointTemperature.Problem.UNKNOWN,"方框过大或信号复杂，请缩小方框后重试");
                cache.put(signal,reader.read(signal));
            }
            Cb360PointTemperature.Result value=cache.get(signal);
            if(value!=null && value.problem==Cb360PointTemperature.Problem.RANGE_HIGH){high++;continue;}
            if(value!=null && value.problem==Cb360PointTemperature.Problem.RANGE_LOW){cool++;belowDisplay++;continue;}
            if(value==null || value.reason!=null || value.problem!=Cb360PointTemperature.Problem.NONE ||
                    Float.isNaN(value.value)||Float.isInfinite(value.value)){invalid++;continue;}
            if(value.value>40){high++;continue;}
            if(value.value<=30){cool++;if(value.value<28)belowDisplay++;continue;}
            sum+=value.value;valid++;
        }
        int area=(region.right-region.left+1)*(region.bottom-region.top+1);
        Cb360PointTemperature.Problem problem=valid>0?Cb360PointTemperature.Problem.NONE:
                high==area?Cb360PointTemperature.Problem.RANGE_HIGH:belowDisplay==area?
                Cb360PointTemperature.Problem.RANGE_LOW:Cb360PointTemperature.Problem.UNKNOWN;
        String reason=valid>0?null:high==area?"框内温度 >40℃，均温不可用":belowDisplay==area?
                "框内温度 <28℃，均温不可用":"框内无 30～40℃ 有效温度，请调整方框";
        return new Result(valid>0?Status.READY:Status.EMPTY,region,valid,cool,high,invalid,cache.size(),
                valid>0?(float)(sum/valid):Float.NaN,problem,reason);
    }
}
