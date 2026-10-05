package com.zane.cb360;

import java.util.HashMap;
import java.util.Map;

/** Calculates inspection readings from corrected sensor signals, before display filtering. */
public final class ThermalTools {
    private static final int WIDTH=120,HEIGHT=90,SURROUND_RADIUS=8;
    private ThermalTools() {}

    public interface Reader { Cb360PointTemperature.Result read(short signal); }

    public static final class Sample {
        public final int x,y;
        public final float value;
        public final String reason;
        public final Cb360PointTemperature.Problem problem;
        private Sample(int x,int y,float value,String reason,Cb360PointTemperature.Problem problem) {
            this.x=x; this.y=y; this.value=value; this.reason=reason;
            this.problem=problem;
        }
        private boolean valid() { return reason==null && problem==Cb360PointTemperature.Problem.NONE && !Float.isNaN(value) && !Float.isInfinite(value); }
    }

    /** Values and samples are fixed; sample arrays are owned by this calculation. */
    public static final class Summary {
        public final Sample center,selected,hot,cold;
        public final Sample[] surrounding,regionSamples;
        public final float surroundMean,regionMean,primaryValue;
        public final int surroundValid,regionValid;
        public final String primaryReason;
        public final Cb360PointTemperature.Problem primaryProblem;
        public final ThermalTool tool;
        public final MeasurementRegion region;
        public final FaceRegionMeasurement.Result face;

        private Summary(Sample center,Sample selected,Sample hot,Sample cold,Sample[] surrounding,
                        Sample[] regionSamples,float surroundMean,float regionMean,float primaryValue,
                        int surroundValid,int regionValid,String primaryReason,ThermalTool tool,
                        MeasurementRegion region,FaceRegionMeasurement.Result face) {
            this.center=center; this.selected=selected; this.hot=hot; this.cold=cold;
            this.surrounding=surrounding.clone(); this.regionSamples=regionSamples.clone();
            this.surroundMean=surroundMean; this.regionMean=regionMean; this.primaryValue=primaryValue;
            this.surroundValid=surroundValid; this.regionValid=regionValid;
            this.primaryReason=primaryReason; this.tool=tool; this.region=region; this.face=face;
            this.primaryProblem=tool==ThermalTool.POINT?selected.problem:tool==ThermalTool.SURROUND?meanProblem(surrounding,surroundValid):
                    tool==ThermalTool.REGION?meanProblem(regionSamples,regionValid):tool==ThermalTool.FACE?
                    face.problem:center.problem;
        }

        /** A real finite conversion or a directed native range bound is independent scene evidence. */
        public boolean hasMeasurementEvidence() {
            if(face!=null && face.ready()) return true;
            if(evidence(center) || evidence(selected) || evidence(hot) || evidence(cold)) return true;
            for(Sample sample:surrounding) if(evidence(sample)) return true;
            for(Sample sample:regionSamples) if(evidence(sample)) return true;
            return false;
        }
        public boolean hasRecoverableProblem() {
            if(recoverable(center) || recoverable(selected) || recoverable(hot) || recoverable(cold)) return true;
            for(Sample sample:surrounding) if(recoverable(sample)) return true;
            for(Sample sample:regionSamples) if(recoverable(sample)) return true;
            return false;
        }
        private static boolean evidence(Sample sample) {
            return sample!=null && (sample.valid() || sample.problem==Cb360PointTemperature.Problem.RANGE_LOW
                    || sample.problem==Cb360PointTemperature.Problem.RANGE_HIGH);
        }
        private static boolean recoverable(Sample sample) {
            return sample!=null && SceneMeasurementHealth.recoverable(sample.problem);
        }
    }

    public static Summary calculate(short[] signals,int point,MeasurementRegion region,ThermalTool tool,Reader reader) {
        return calculate(signals,point,region,tool,TemperatureProfile.OBJECT,reader);
    }

    public static Summary calculate(short[] signals,int point,MeasurementRegion region,ThermalTool tool,
                                    TemperatureProfile profile,Reader reader) {
        return calculate(signals,point,region,tool,profile,region,reader);
    }

    public static Summary calculate(short[] signals,int point,MeasurementRegion region,ThermalTool tool,
                                    TemperatureProfile profile,MeasurementRegion faceRegion,Reader reader) {
        if(signals==null || signals.length!=WIDTH*HEIGHT)
            throw new IllegalArgumentException("测温帧必须为 120×90 像素");
        if(point<0 || point>=signals.length) throw new IllegalArgumentException("测温选点超出传感器范围");
        if(region==null || tool==null || profile==null || faceRegion==null || reader==null) throw new IllegalArgumentException("测量区域、工具及测温入口不能为空");

        // The factory reader may probe the curve several times. Convert each requested raw signal once.
        Map<Short,Cb360PointTemperature.Result> cache=new HashMap<>();
        Sample center=sample(signals,60,45,reader,cache);
        int x=point%WIDTH,y=point/WIDTH;
        Sample selected=sample(signals,x,y,reader,cache);
        Sample[] surrounding={sample(signals,x,y-SURROUND_RADIUS,reader,cache),
                sample(signals,x,y+SURROUND_RADIUS,reader,cache),
                sample(signals,x+SURROUND_RADIUS,y,reader,cache),
                sample(signals,x-SURROUND_RADIUS,y,reader,cache)};
        boolean body=profile==TemperatureProfile.HUMAN_SURFACE;
        int surroundValid=validCount(surrounding,body);
        float surroundMean=mean(surrounding,surroundValid,body);

        Sample[] regionSamples=new Sample[0];
        if(tool==ThermalTool.REGION) {
            int[] xs={region.left,Math.round((region.left+region.right)/2f),region.right};
            int[] ys={region.top,Math.round((region.top+region.bottom)/2f),region.bottom};
            regionSamples=new Sample[9]; int next=0;
            for(int sy:ys) for(int sx:xs) regionSamples[next++]=sample(signals,sx,sy,reader,cache);
        }
        int regionValid=validCount(regionSamples,false);
        float regionMean=mean(regionSamples,regionValid,false);

        MeasurementRegion activeRegion=tool==ThermalTool.FACE?faceRegion:region;
        boolean boxed=tool==ThermalTool.REGION||tool==ThermalTool.FACE;
        int left=boxed?activeRegion.left:0,top=boxed?activeRegion.top:0;
        int right=boxed?activeRegion.right:WIDTH-1,bottom=boxed?activeRegion.bottom:HEIGHT-1;
        int minIndex=top*WIDTH+left,maxIndex=minIndex;
        for(int sy=top;sy<=bottom;sy++) for(int sx=left;sx<=right;sx++) {
            int index=sy*WIDTH+sx;
            // Strict comparisons preserve the first pixel in sensor row order on a tie.
            if(signals[index]<signals[minIndex]) minIndex=index;
            if(signals[index]>signals[maxIndex]) maxIndex=index;
        }
        Sample hot=sample(signals,maxIndex%WIDTH,maxIndex/WIDTH,reader,cache);
        Sample cold=sample(signals,minIndex%WIDTH,minIndex/WIDTH,reader,cache);

        FaceRegionMeasurement.Result face=null;
        if(tool==ThermalTool.FACE) {
            face=profile==TemperatureProfile.HUMAN_SURFACE?FaceRegionMeasurement.calculate(signals,faceRegion,signal->{
                if(!cache.containsKey(signal)) cache.put(signal,reader.read(signal));
                return cache.get(signal);
            }):FaceRegionMeasurement.unavailable(faceRegion);
        }

        float primaryValue; String primaryReason;
        switch(tool) {
            case FACE: primaryValue=face.mean; primaryReason=face.reason; break;
            case POINT: primaryValue=selected.value; primaryReason=selected.reason; break;
            case SURROUND:
                primaryValue=surroundMean; primaryReason=meanReason("周边",surrounding,surroundValid); break;
            case REGION:
                primaryValue=regionMean; primaryReason=meanReason("区域",regionSamples,regionValid); break;
            default: primaryValue=center.value; primaryReason=center.reason; break;
        }
        return new Summary(center,selected,hot,cold,surrounding,regionSamples,surroundMean,regionMean,
                primaryValue,surroundValid,regionValid,primaryReason,tool,activeRegion,face);
    }

    private static Sample sample(short[] signals,int x,int y,Reader reader,Map<Short,Cb360PointTemperature.Result> cache) {
        if(x<0 || x>=WIDTH || y<0 || y>=HEIGHT)
            return new Sample(x,y,Float.NaN,"测点超出 120×90 传感器范围",Cb360PointTemperature.Problem.UNKNOWN);
        short signal=signals[y*WIDTH+x];
        if(!cache.containsKey(signal)) cache.put(signal,reader.read(signal));
        Cb360PointTemperature.Result result=cache.get(signal);
        if(result==null) return new Sample(x,y,Float.NaN,"测温算法返回无效结果",Cb360PointTemperature.Problem.UNKNOWN);
        if(result.reason!=null || result.problem!=Cb360PointTemperature.Problem.NONE)
            return new Sample(x,y,Float.NaN,result.reason!=null?result.reason:"测温读数不可用",
                    result.problem==null || result.problem==Cb360PointTemperature.Problem.NONE?Cb360PointTemperature.Problem.UNKNOWN:result.problem);
        if(Float.isNaN(result.value) || Float.isInfinite(result.value))
            return new Sample(x,y,Float.NaN,"测温算法返回无效数值",Cb360PointTemperature.Problem.NONFINITE);
        return new Sample(x,y,result.value,null,Cb360PointTemperature.Problem.NONE);
    }
    private static Cb360PointTemperature.Problem meanProblem(Sample[] samples,int count) {
        if(count>0) return Cb360PointTemperature.Problem.NONE;
        for(Sample sample:samples) if(!sample.valid()) return sample.problem;
        return Cb360PointTemperature.Problem.UNKNOWN;
    }

    private static boolean included(Sample sample,boolean body) {
        return sample.valid() && sample.value>=TemperatureReadout.MIN_C && sample.value<=TemperatureReadout.MAX_C && (!body || sample.value>30f);
    }

    private static int validCount(Sample[] samples,boolean body) {
        int count=0; for(Sample sample:samples) if(included(sample,body)) count++;
        return count;
    }

    private static float mean(Sample[] samples,int validCount,boolean body) {
        if(validCount==0) return Float.NaN;
        double sum=0; for(Sample sample:samples) if(included(sample,body)) sum+=sample.value;
        return (float)(sum/validCount);
    }

    private static String meanReason(String label,Sample[] samples,int validCount) {
        if(validCount>0) return null;
        return label+"均温有效 0/"+samples.length+" 点，没有符合条件的测点";
    }
}
