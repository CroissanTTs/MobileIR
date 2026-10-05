package com.zane.cb360;

/**
 * Stable raw-orientation visible-light snapshot, separate from thermal measurements.
 * Pixels are never rotated/mirrored or reused by the producer. Consumers must treat pixels as read-only.
 */
public final class RgbFrame {
    public final int width,height; public final int[] pixels; public final long time;
    public final int sensorOrientation; public final boolean frontFacing;
    public final long capturedAtWallMs,captureTimestampNs;
    /** Only REALTIME camera timestamps are directly comparable to elapsedRealtimeNanos. */
    public final boolean timestampReliable;
    public RgbFrame(int width,int height,int[] pixels,long time,int sensorOrientation,boolean frontFacing) {
        this(width,height,pixels,time,sensorOrientation,frontFacing,0,0,false,false);
    }
    public RgbFrame(int width,int height,int[] pixels,long time,int sensorOrientation,boolean frontFacing,long capturedAtWallMs,long captureTimestampNs,boolean timestampReliable) {
        this(width,height,pixels,time,sensorOrientation,frontFacing,capturedAtWallMs,captureTimestampNs,timestampReliable,false);
    }
    static RgbFrame takeOwnership(CameraImageMath.Pixels image,long time,int sensorOrientation,boolean frontFacing,long wall,long timestamp,boolean reliable) {
        return new RgbFrame(image.width,image.height,image.argb,time,sensorOrientation,frontFacing,wall,timestamp,reliable,true);
    }
    private RgbFrame(int width,int height,int[] pixels,long time,int sensorOrientation,boolean frontFacing,long wall,long timestamp,boolean reliable,boolean owned) {
        if(width<=0 || height<=0 || pixels==null || (long)width*height!=pixels.length || (sensorOrientation!=0 && sensorOrientation!=90 && sensorOrientation!=180 && sensorOrientation!=270))
            throw new IllegalArgumentException("Invalid RGB frame");
        this.width=width; this.height=height; this.pixels=owned?pixels:pixels.clone(); this.time=time; this.sensorOrientation=sensorOrientation; this.frontFacing=frontFacing;
        capturedAtWallMs=wall; captureTimestampNs=timestamp; timestampReliable=reliable;
    }
}
