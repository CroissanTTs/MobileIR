package com.zane.cb360;

/** Strict catalog selection, separate from Android camera resources. */
final class CameraSelection {
    private CameraSelection() {}
    static int index(CameraLens lens,int[] facing,boolean[] usableYuv) {
        if(lens==null || facing==null || usableYuv==null || facing.length!=usableYuv.length)
            throw new IllegalArgumentException("镜头目录无效");
        for(int i=0;i<facing.length;i++) if(facing[i]==lens.facing && usableYuv[i]) return i;
        return -1;
    }
}
