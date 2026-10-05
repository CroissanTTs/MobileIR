package com.zane.cb360;

import java.nio.ByteBuffer;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CameraImageMathTest {
    private static CameraImageMath.Plane plane(byte[] bytes,int row,int pixel) {
        return new CameraImageMath.Plane(ByteBuffer.wrap(bytes),row,pixel);
    }
    @Test public void paddedRowsAndUnmappedLastRowPaddingAreNotRead() {
        CameraImageMath.Pixels image=CameraImageMath.yuv420(plane(new byte[]{0,(byte)255,99,99,81,(byte)145},4,1),
                plane(new byte[]{(byte)128},1,1),plane(new byte[]{(byte)128},1,1),2,2,0,0,2,2,640,480);
        assertArrayEquals(new int[]{0xff000000,0xffffffff,0xff515151,0xff919191},image.argb);
    }
    @Test public void separateInterleavedChromaViewsPreserveUvOrder() {
        byte[] uv={(byte)85,(byte)255,(byte)44,(byte)21};
        ByteBuffer u=ByteBuffer.wrap(uv); u.limit(3);
        ByteBuffer v=ByteBuffer.wrap(uv); v.position(1);
        CameraImageMath.Pixels image=CameraImageMath.yuv420(plane(new byte[]{76,76,(byte)150,(byte)150,76,76,(byte)150,(byte)150},4,1),
                new CameraImageMath.Plane(u,4,2),new CameraImageMath.Plane(v,4,2),4,2,0,0,4,2,640,480);
        assertEquals(0xfffe0000,image.argb[0]); assertEquals(0xff00ff01,image.argb[2]);
        assertEquals(0,u.position()); assertEquals(1,v.position());
    }
    @Test public void cropUsesAbsoluteChromaCoordinatesEvenAtOddOffsets() {
        byte[] y={16,16,16,16,16,76,(byte)150,(byte)150,16,76,(byte)150,(byte)150,16,16,16,16};
        CameraImageMath.Pixels image=CameraImageMath.yuv420(plane(y,4,1),plane(new byte[]{85,44,85,44},2,1),
                plane(new byte[]{(byte)255,21,(byte)255,21},2,1),4,4,1,1,3,3,640,480);
        assertEquals(2,image.width); assertEquals(2,image.height);
        assertArrayEquals(new int[]{0xfffe0000,0xff00ff01,0xfffe0000,0xff00ff01},image.argb);
    }
    @Test public void positionedBuffersAndLumaPixelStrideAreRespected() {
        ByteBuffer y=ByteBuffer.wrap(new byte[]{9,0,9,(byte)255}); y.position(1);
        CameraImageMath.Pixels image=CameraImageMath.yuv420(new CameraImageMath.Plane(y,4,2),
                plane(new byte[]{(byte)128},1,1),plane(new byte[]{(byte)128},1,1),2,1,0,0,2,1,640,480);
        assertArrayEquals(new int[]{0xff000000,0xffffffff},image.argb); assertEquals(1,y.position());
    }
    @Test public void oversizedFrameIsDownsampledWithoutAllocatingFullArgbImage() {
        byte[] y=new byte[8*6]; java.util.Arrays.fill(y,(byte)255);
        byte[] uv=new byte[4*3]; java.util.Arrays.fill(uv,(byte)128);
        CameraImageMath.Pixels image=CameraImageMath.yuv420(plane(y,8,1),plane(uv,4,1),plane(uv,4,1),8,6,0,0,8,6,4,3);
        assertEquals(4,image.width); assertEquals(3,image.height); assertEquals(12,image.argb.length);
        for(int color:image.argb) assertEquals(0xffffffff,color);
    }
    @Test public void boundsRespectLongAndShortSidesWithoutUpscaling() {
        assertArrayEquals(new int[]{480,640},CameraImageMath.boundedSize(1080,1440,640,480));
        assertArrayEquals(new int[]{640,360},CameraImageMath.boundedSize(1920,1080,640,480));
        assertArrayEquals(new int[]{120,90},CameraImageMath.boundedSize(120,90,640,480));
    }
    @Test public void cameraFullRangeNeutralSamplesDoNotLoseShadowOrHighlightLevels() {
        CameraImageMath.Pixels image=CameraImageMath.yuv420(plane(new byte[]{16,(byte)235},2,1),plane(new byte[]{(byte)128},1,1),plane(new byte[]{(byte)128},1,1),2,1,0,0,2,1,640,480);
        assertArrayEquals(new int[]{0xff101010,0xffebebeb},image.argb);
    }
    @Test public void selectsLargestBoundedSupportedStream() {
        assertArrayEquals(new int[]{640,480},CameraImageMath.selectStreamSize(new int[][]{{1920,1080},{320,240},{640,360},{640,480}},640,480));
    }
    @Test public void noBoundedSupportedStreamFallsBackToSmallestAndStillBoundsOutput() {
        assertArrayEquals(new int[]{800,600},CameraImageMath.selectStreamSize(new int[][]{{1920,1080},{800,600},{1280,720}},640,480));
        assertArrayEquals(new int[]{640,480},CameraImageMath.boundedSize(800,600,640,480));
    }
    @Test public void previewFpsSelectsAdvertisedFifteenToThirtyOnly() {
        assertArrayEquals(new int[]{15,30},CameraImageMath.selectPreviewFps(new int[][]{{7,30},{30,60},{30,30},{15,30},{15,15}}));
        assertArrayEquals(new int[]{15,15},CameraImageMath.selectPreviewFps(new int[][]{{7,30},{15,15}}));
    }
    @Test public void unboundedFpsDoesNotInventAnUnsupportedRequest() {
        assertNull(CameraImageMath.selectPreviewFps(new int[][]{{7,30},{30,60}}));
    }
    @Test(expected=IllegalArgumentException.class) public void truncatedMappedPixelIsRejected() {
        CameraImageMath.yuv420(plane(new byte[]{16},2,1),plane(new byte[]{(byte)128},1,1),plane(new byte[]{(byte)128},1,1),2,2,0,0,2,2,640,480);
    }
    @Test(expected=IllegalArgumentException.class) public void cropOutsideSourceIsRejected() {
        CameraImageMath.yuv420(plane(new byte[]{16},1,1),plane(new byte[]{(byte)128},1,1),plane(new byte[]{(byte)128},1,1),1,1,0,0,2,1,640,480);
    }
    @Test public void publicFrameConstructorTakesDefensiveSnapshot() {
        int[] pixels={0xff123456}; RgbFrame frame=new RgbFrame(1,1,pixels,123,90,false); pixels[0]=0;
        assertEquals(0xff123456,frame.pixels[0]); assertEquals(123,frame.time); assertEquals(90,frame.sensorOrientation); assertFalse(frame.frontFacing);
    }
}
