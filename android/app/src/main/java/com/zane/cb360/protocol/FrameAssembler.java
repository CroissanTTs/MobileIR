package com.zane.cb360.protocol;

import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;

/** Single-stream assembler. A frame is published only after the following header confirms its length. */
public final class FrameAssembler {
    private final byte[] buffer = new byte[3 * Protocol.FRAME_BYTES];
    private int size;

    public List<byte[]> feed(byte[] data, int length) {
        if (data == null || length < 0 || length > data.length) throw new IllegalArgumentException("输入数据长度无效");
        List<byte[]> frames = new ArrayList<>();
        int consumed = 0;
        while (consumed < length) {
            // Process huge transfers in bounded pieces instead of allocating in proportion to input.
            int copied = Math.min(length - consumed, buffer.length - size);
            System.arraycopy(data, consumed, buffer, size, copied);
            size += copied;
            consumed += copied;
            extract(frames);
        }
        return frames;
    }

    public int bufferedBytes() { return size; }

    private void extract(List<byte[]> frames) {
        int candidate = 0;
        while (candidate <= size - Protocol.HEADER_SIGNATURE_BYTES) {
            if (!Protocol.validHeader(buffer, candidate)) {
                candidate++;
                continue;
            }
            int next = candidate + Protocol.FRAME_BYTES;
            if (next > size - Protocol.HEADER_SIGNATURE_BYTES) {
                discard(candidate);
                return;
            }
            if (Protocol.validHeader(buffer, next)) {
                frames.add(Arrays.copyOfRange(buffer, candidate, next));
                discard(next);
                candidate = 0;
            } else {
                // A missing byte or a bad header invalidates this candidate; scan inside it for recovery.
                candidate++;
            }
        }
        // Retain enough trailing bytes for every split of the eight-byte signature.
        discard(Math.max(0, size - (Protocol.HEADER_SIGNATURE_BYTES - 1)));
    }

    private void discard(int length) {
        if (length == 0) return;
        System.arraycopy(buffer, length, buffer, 0, size - length);
        size -= length;
    }
}
