package com.zane.cb360;
import java.util.ArrayList;
import java.util.List;

/** Drops whole old pairs within a USB burst, retaining shutter timing and active-K transitions. */
final class StreamingFrameBatch {
    private StreamingFrameBatch() { }
    static List<byte[]> latest(List<byte[]> input) {
        List<byte[]> result=new ArrayList<>();
        for(int start=0;start<input.size();) {
            byte[] first=input.get(start); int end=start+1;
            while(end<input.size() && state(first)==state(input.get(end))) end++;
            if((first[24]&255)==1 && end-start>1) result.add(first);
            result.add(input.get(end-1)); start=end;
        }
        return result;
    }
    private static int state(byte[] frame) {
        if(frame==null || frame.length!=22320) throw new IllegalArgumentException("USB 热图帧尺寸不符");
        return (frame[24]&255)|((frame[25]&255)<<8)|((frame[30]&255)<<16)|((frame[31]&255)<<24);
    }
}
