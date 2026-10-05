package com.zane.cb360;
import java.io.IOException;

public final class UsbReader {
    public interface Transfer { int read(byte[] buffer, int offset, int length, int timeoutMs); }
    public interface Clock { long now(); }
    public interface Cancel { boolean canceled(); }
    private final Transfer transfer;
    private final Clock clock;
    public UsbReader(Transfer transfer, Clock clock) { this.transfer=transfer; this.clock=clock; }
    public byte[] exact(int length, long deadline, Cancel canceled) throws IOException {
        if(length<1 || length>65535) throw new IllegalArgumentException("读取长度无效");
        byte[] result=new byte[length]; int offset=0;
        while(offset<length) {
            if(canceled.canceled()) throw new IOException("USB 读取已取消 "+offset+"/"+length);
            long remaining=deadline-clock.now();
            if(remaining<=0) throw new IOException("USB 响应超时 "+offset+"/"+length);
            int n=transfer.read(result,offset,Math.min(16384,length-offset),(int)Math.max(1,Math.min(100,remaining)));
            if(n>length-offset) throw new IOException("USB 响应长度异常");
            if(n>0) offset+=n;
        }
        return result;
    }
}
