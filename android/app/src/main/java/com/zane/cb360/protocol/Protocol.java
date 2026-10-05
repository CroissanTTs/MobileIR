package com.zane.cb360.protocol;

import java.nio.charset.StandardCharsets;

/** Calibration reads and the factory active detector selection used by this app. */
public final class Protocol {
    public static final int WIDTH = 120, HEIGHT = 92, VISIBLE_HEIGHT = 90;
    public static final int HEADER_BYTES = 240, FRAME_BYTES = 22320;
    static final int HEADER_SIGNATURE_BYTES = 8;
    private static final byte[] READ_PREFIX = "GetArmParam=".getBytes(StandardCharsets.US_ASCII);

    private Protocol() { }

    /** Factory active detector selection; saving a profile uses a separate command absent here. */
    public static byte[] detectIndexCommand(int index,int count) {
        Cb360Calibration.checkedCount(count);
        if(index<0 || index>=count) throw new IllegalArgumentException("设备档位越界");
        byte[] prefix="SetDetectIndex=".getBytes(StandardCharsets.US_ASCII);
        byte[] command=new byte[prefix.length+2]; System.arraycopy(prefix,0,command,0,prefix.length);
        command[prefix.length]=(byte)index; command[prefix.length+1]=(byte)(index>>>8); return command;
    }

    /** Builds an allowed page read with a zero offset; no flash-write command exists here. */
    public static byte[] readCommand(int page, int length) {
        boolean allowed;
        switch (page) {
            case 488: allowed = length == 2; break;
            case 487: allowed = length >= 2 && length <= 30 && length % 2 == 0; break;
            case 490: allowed = length == 1; break;
            case 462:
                // Keep old read sizes for diagnostic replay; active CB360 uses the factory packet rule.
                allowed = length >= 6800 && length <= 51000 && length % 3400 == 0;
                for(int count=2;count<=10;count++) allowed |= length==Cb360Calibration.curveReadLength(count);
                break;
            case 300: case 325: case 350: case 375: case 400: case 425: case 450:
                allowed = length == 51201; break;
            default: allowed = false;
        }
        if (!allowed) throw new IllegalArgumentException("读取页或长度不在允许范围内");
        byte[] command = new byte[READ_PREFIX.length + 6];
        System.arraycopy(READ_PREFIX, 0, command, 0, READ_PREFIX.length);
        command[12] = (byte) page;
        command[13] = (byte) (page >>> 8);
        command[16] = (byte) length;
        command[17] = (byte) (length >>> 8);
        return command;
    }

    /** Checks the magic and the two geometry words, without reading beyond the input. */
    public static boolean validHeader(byte[] data, int offset) {
        return data != null && offset >= 0 && offset <= data.length - HEADER_SIGNATURE_BYTES
                && (data[offset] & 0xff) == 0x55 && (data[offset + 1] & 0xff) == 0xaa
                && unsignedShort(data, offset + 4) == WIDTH
                && unsignedShort(data, offset + 6) == HEIGHT;
    }

    /** Converts exactly all complete little-endian words; a partial word is an error. */
    public static short[] shorts(byte[] bytes) {
        if (bytes == null || bytes.length % 2 != 0) throw new IllegalArgumentException("参数数据必须为完整双字节值");
        short[] values = new short[bytes.length / 2];
        for (int i = 0; i < values.length; i++) values[i] = (short) unsignedShort(bytes, i * 2);
        return values;
    }

    private static int unsignedShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8);
    }
}
