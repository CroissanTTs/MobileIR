package com.zane.cb360;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import com.zane.cb360.protocol.Protocol;

public final class DiagnosticLog {
    private final ArrayDeque<String> lines=new ArrayDeque<>();
    private final Map<String,byte[]> capture=new LinkedHashMap<>();
    private static final long TRACE_WINDOW_MS=300_000,TRACE_INTERVAL_MS=1000;
    private static final int TRACE_LIMIT=360;
    private final ArrayDeque<TraceSample> trace=new ArrayDeque<>();
    private long lastTimedFrameAt=-1,lastTraceAt=-1,traceSequence;
    private int lastTraceShutter=-1,lastTraceK=-1;
    private static final class TraceSample {
        final long sequence,elapsedMs;
        final int shutter,k;
        final byte[] raw,measurement;
        TraceSample(long sequence,long elapsedMs,int shutter,int k,byte[] raw,byte[] measurement) {
            this.sequence=sequence; this.elapsedMs=elapsedMs; this.shutter=shutter; this.k=k;
            this.raw=raw; this.measurement=measurement;
        }
    }
    private final String deviceInfo;
    private boolean previousFrameClosed;
    public DiagnosticLog(String deviceInfo) {
        this.deviceInfo=deviceInfo; add(deviceInfo);
    }
    public synchronized void add(String text) {
        if(lines.size()==250) lines.removeFirst();
        lines.addLast(String.format(Locale.ROOT,"%tT ",System.currentTimeMillis())+text);
    }
    public synchronized String text() {
        StringBuilder report=new StringBuilder();
        for(String line:lines) { if(report.length()>0) report.append('\n'); report.append(line); }
        return report.toString();
    }
    public synchronized void frame(byte[] bytes) {
        frame(bytes,null);
    }
    public synchronized void frame(byte[] bytes,String measurement,long elapsedMs) {
        if(elapsedMs<0) throw new IllegalArgumentException("诊断帧时间无效");
        captureFrame(bytes,measurement,elapsedMs);
    }
    /** Frame and algorithm parameters enter the export snapshot in the same critical section. */
    public synchronized void frame(byte[] bytes,String measurement) {
        captureFrame(bytes,measurement,-1);
    }
    private void captureFrame(byte[] bytes,String measurement,long elapsedMs) {
        if(bytes==null || bytes.length!=Protocol.FRAME_BYTES || !Protocol.validHeader(bytes,0))
            throw new IllegalArgumentException("诊断帧格式不符");
        byte[] raw=bytes.clone();
        capture.put("last-frame-120x93-le16.raw",raw);
        byte[] snapshot=measurement==null?null:measurement.getBytes(StandardCharsets.UTF_8);
        if(snapshot!=null) capture.put("last-measurement.json",snapshot);
        else capture.remove("last-measurement.json");
        int shutter=(bytes[24]&255)|((bytes[25]&255)<<8);
        if(shutter==1) {
            if(!previousFrameClosed) {
                capture.remove("first-shutter-reopened-frame-le16.raw");
                capture.remove("first-shutter-reopened-measurement.json");
            }
            capture.put("last-shutter-closed-frame-le16.raw",raw);
            if(snapshot!=null) capture.put("last-shutter-closed-measurement.json",snapshot);
            else capture.remove("last-shutter-closed-measurement.json");
        }
        else if(shutter==0 && previousFrameClosed) {
            capture.put("first-shutter-reopened-frame-le16.raw",raw);
            if(snapshot!=null) capture.put("first-shutter-reopened-measurement.json",snapshot);
            else capture.remove("first-shutter-reopened-measurement.json");
        }
        previousFrameClosed=shutter==1;
        if(elapsedMs>=0) {
            if(lastTimedFrameAt>=0 && elapsedMs<lastTimedFrameAt) clearTrace();
            lastTimedFrameAt=elapsedMs;
            while(!trace.isEmpty() && trace.peekFirst().elapsedMs<elapsedMs-TRACE_WINDOW_MS) trace.removeFirst();
            int k=(bytes[30]&255)|((bytes[31]&255)<<8);
            if(lastTraceAt<0 || elapsedMs-lastTraceAt>=TRACE_INTERVAL_MS || shutter!=lastTraceShutter || k!=lastTraceK) {
                if(trace.size()==TRACE_LIMIT) trace.removeFirst();
                trace.addLast(new TraceSample(++traceSequence,elapsedMs,shutter,k,raw,snapshot));
                lastTraceAt=elapsedMs;
            }
            lastTraceShutter=shutter; lastTraceK=k;
        }
    }
    /** Preserve complete responses immediately, including data later rejected by validation. */
    public synchronized void page(int page,byte[] bytes) {
        if(bytes==null) throw new IllegalArgumentException("诊断响应缺失");
        Protocol.readCommand(page,bytes.length);
        capture.put("control/page-"+page+".bin",bytes.clone());
        response(bytes);
    }
    public synchronized void parameters(byte[] bytes) {
        if(bytes==null || bytes.length!=Protocol.HEADER_BYTES) throw new IllegalArgumentException("参数行长度不符");
        capture.put("parameter-line-le16.raw",bytes.clone()); response(bytes);
    }
    public synchronized void calibrationK(byte[] bytes) {
        if(bytes==null || bytes.length<44160 || bytes.length>331200 || bytes.length%22080!=0)
            throw new IllegalArgumentException("诊断 K 数据长度不符");
        capture.put("calibration-k-le16.raw",bytes.clone());
    }
    public synchronized void response(byte[] bytes) {
        if(bytes==null || bytes.length>65535) throw new IllegalArgumentException("诊断响应长度不符");
        capture.put("last-control-response.bin",bytes.clone());
    }
    /** Display metadata is separate from the worker's same-frame temperature snapshot. No RGB pixels are exported. */
    public synchronized void fusionSnapshot(String json) {
        if(json==null) throw new IllegalArgumentException("融合诊断缺失");
        capture.put("last-fusion-display.json",json.getBytes(StandardCharsets.UTF_8));
    }
    private void clearTrace() {
        trace.clear(); lastTimedFrameAt=-1; lastTraceAt=-1; traceSequence=0;
        lastTraceShutter=-1; lastTraceK=-1;
    }
    public synchronized void clearCapture() { capture.clear(); previousFrameClosed=false; clearTrace(); }
    public void export(OutputStream output) throws IOException {
        String report; Map<String,byte[]> snapshot; List<TraceSample> timeline;
        // Values are immutable copies; transfers can continue after the snapshot is taken.
        synchronized(this) { report=text(); snapshot=new LinkedHashMap<>(capture); timeline=new ArrayList<>(trace); }
        try(ZipOutputStream zip=new ZipOutputStream(output)) {
            entry(zip,"session-info.txt",deviceInfo.getBytes(StandardCharsets.UTF_8));
            entry(zip,"diagnostic.txt",report.getBytes(StandardCharsets.UTF_8));
            for(Map.Entry<String,byte[]> item:snapshot.entrySet()) entry(zip,item.getKey(),item.getValue());
            if(!timeline.isEmpty()) {
                StringBuilder index=new StringBuilder("elapsed_ms,shutter_state,header_k_index,raw_file,measurement_file\n");
                for(TraceSample sample:timeline) {
                    String stem=String.format(Locale.ROOT,"measurement-trace/sample-%06d",sample.sequence);
                    String rawName=stem+".raw",jsonName=sample.measurement==null?"":stem+".json";
                    entry(zip,rawName,sample.raw);
                    if(sample.measurement!=null) entry(zip,jsonName,sample.measurement);
                    index.append(sample.elapsedMs).append(',').append(sample.shutter).append(',').append(sample.k)
                            .append(',').append(rawName).append(',').append(jsonName).append('\n');
                }
                entry(zip,"measurement-trace/index.csv",index.toString().getBytes(StandardCharsets.UTF_8));
            }
            entry(zip,"README.txt",("实验诊断数据，小端。原始帧包含120 shorts参数行和120×92 shorts数据。"
                    +"control/保留已完整读取的原始页响应，无论后续校验是否成功。page-490为模块类型，488为档位数，487为温度档位表，462为曲线响应；300/325等为K分块，可能含末尾协议字节。"
                    +"calibration-k为按原厂协议拼接的K数据。0.1.2的462页为FPA档位×两距离×600点short，多读的末字节不属于曲线。"
                    +"measurement.json与对应原始帧成对保存，包含活动/目标K、快门、Module/Host完整参数、Y16、avgB、相对信号及原生温度和饱和探针。"
                    +"measurement-trace/保存最近5分钟、最多360组的连续同帧原始数据与JSON：每秒采样，另记录快门状态/K档变化；index.csv给出同帧elapsed_ms和配对文件名。重连清空，不保存RGB图像。"
                    +"快门关闭及重新打开帧仅在观察到对应状态时保存。包含手机型号及USB描述符。实验表面温度准确度待实机参考核验。").getBytes(StandardCharsets.UTF_8));
        }
    }
    private static void entry(ZipOutputStream zip,String name,byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(name)); zip.write(data); zip.closeEntry();
    }
}
