package com.zane.cb360;

import java.util.Arrays;

/** Median of the visible neighborhood, before the unchanged factory point-temperature call. */
public final class RegionSignal {
    private RegionSignal() { }
    public static short median(short[] y16,int x,int y) {
        if(y16==null || y16.length!=10800 || x<0 || x>=120 || y<0 || y>=90)
            throw new IllegalArgumentException("区域测温坐标或尺寸不符");
        short[] samples=new short[9]; int count=0;
        for(int row=Math.max(0,y-1);row<=Math.min(89,y+1);row++)
            for(int col=Math.max(0,x-1);col<=Math.min(119,x+1);col++) samples[count++]=y16[row*120+col];
        Arrays.sort(samples,0,count); return samples[count/2];
    }
}
