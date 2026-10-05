package com.zane.cb360;

import java.util.Arrays;

/** Display-only spatial smoothing of the current frame. Never owns measurement Y16. */
final class ThermalDisplayFilter {
    private static final int WIDTH=120,HEIGHT=90;
    static final class Result {
        final float[] signal;
        final float sigma;
        final boolean historyUsed;
        Result(float[] signal,float sigma,boolean historyUsed) {
            this.signal=signal; this.sigma=sigma; this.historyUsed=historyUsed;
        }
    }
    // Kept for callers that reset the renderer's mapping context; spatial filtering has no history.
    void reset() { }
    Result apply(short[] source,boolean enhanced,long now) {
        float sigma=noiseSigma(source);
        float[] signal=new float[source.length];
        float limit=3*Math.max(.5f,sigma);
        if(enhanced) {
            for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
                float center=source[y*WIDTH+x],total=2*center,weightSum=2;
                for(int dy=-1;dy<=1;dy++) for(int dx=-1;dx<=1;dx++) {
                    if(dx==0 && dy==0) continue;
                    int xx=x+dx,yy=y+dy;
                    if(xx<0 || xx>=WIDTH || yy<0 || yy>=HEIGHT) continue;
                    float value=source[yy*WIDTH+xx],difference=value-center;
                    if(Math.abs(difference)>=limit) continue;
                    float range=1-difference*difference/(limit*limit);
                    float weight=(dx!=0 && dy!=0?.5f:1f)*range*range;
                    total+=weight*value; weightSum+=weight;
                }
                signal[y*WIDTH+x]=total/weightSum;
            }
            // The first scale supplies a less noisy range guide for a wider spatial pass.
            // A raw noisy centre would otherwise reject useful neighbours on a flat wall.
            float[] fine=signal;
            signal=new float[source.length];
            for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
                float center=fine[y*WIDTH+x],total=0,weightSum=0;
                for(int dy=-2;dy<=2;dy++) for(int dx=-2;dx<=2;dx++) {
                    int xx=x+dx,yy=y+dy;
                    if(xx<0 || xx>=WIDTH || yy<0 || yy>=HEIGHT) continue;
                    float value=fine[yy*WIDTH+xx],difference=value-center;
                    if(Math.abs(difference)>=limit) continue;
                    float range=1-difference*difference/(limit*limit);
                    float weight=(3-Math.abs(dx))*(3-Math.abs(dy))*range*range;
                    total+=weight*value; weightSum+=weight;
                }
                signal[y*WIDTH+x]=total/weightSum;
            }
        } else for(int i=0;i<signal.length;i++) signal[i]=source[i];
        return new Result(signal,sigma,false);
    }

    /** Boost supported spatial detail, never the per-pixel high-frequency residual. */
    static float[] localContrast(float[] signal,short[] source,float sigma) {
        int stride=WIDTH+1;
        double[] integral=new double[(WIDTH+1)*(HEIGHT+1)];
        for(int y=0;y<HEIGHT;y++) {
            double row=0;
            for(int x=0;x<WIDTH;x++) {
                row+=signal[y*WIDTH+x]; integral[(y+1)*stride+x+1]=integral[y*stride+x+1]+row;
            }
        }
        float[] result=signal.clone();
        // The band uses averages of already denoised pixels, so its noise is below
        // the raw-pixel estimate. Half raw sigma rejects unsupported wall texture.
        float threshold=Math.max(.25f,.5f*sigma),maximum=2*Math.max(.5f,sigma);
        for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
            float background=mean(integral,x,y,4),band=mean(integral,x,y,1)-background;
            if(Math.abs(band)<=threshold) continue;
            // A supported band must also agree with this observed pixel. Otherwise an
            // isolated hot pixel could brighten its unchanged surrounding background.
            if((source[y*WIDTH+x]-background)*band<=0) continue;
            float confidence=1-threshold*threshold/(band*band);
            float boost=Math.max(-maximum,Math.min(maximum,1.25f*band*confidence));
            // Range limits come from actual nearby pixels. Strong edges and isolated hot
            // pixels cannot create an overshooting halo beyond the observed local range.
            float minimum=Float.POSITIVE_INFINITY,maximumSignal=Float.NEGATIVE_INFINITY;
            for(int yy=Math.max(0,y-1);yy<=Math.min(HEIGHT-1,y+1);yy++)
                for(int xx=Math.max(0,x-1);xx<=Math.min(WIDTH-1,x+1);xx++) {
                    float value=source[yy*WIDTH+xx]; minimum=Math.min(minimum,value); maximumSignal=Math.max(maximumSignal,value);
                }
            result[y*WIDTH+x]=Math.max(minimum,Math.min(maximumSignal,signal[y*WIDTH+x]+boost));
        }
        return result;
    }
    private static float mean(double[] integral,int x,int y,int radius) {
        int left=Math.max(0,x-radius),top=Math.max(0,y-radius);
        int right=Math.min(WIDTH,x+radius+1),bottom=Math.min(HEIGHT,y+radius+1),stride=WIDTH+1;
        return (float)((integral[bottom*stride+right]-integral[top*stride+right]
                -integral[bottom*stride+left]+integral[top*stride+left])/((right-left)*(bottom-top)));
    }
    private static float noiseSigma(short[] source) {
        float[] residuals=new float[WIDTH*HEIGHT/4]; int index=0;
        for(int y=0;y<HEIGHT;y+=2) for(int x=0;x<WIDTH;x+=2) {
            int i=y*WIDTH+x;
            residuals[index++]=Math.abs((source[i]-source[i+1]-source[i+WIDTH]+source[i+WIDTH+1])*.5f);
        }
        Arrays.sort(residuals);
        return residuals[residuals.length/2]/.67449f;
    }
}
