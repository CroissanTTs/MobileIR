package com.zane.cb360;

import android.hardware.usb.*;
import android.os.SystemClock;
import com.zane.cb360.protocol.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** One bounded, cancellable USB session. All transfers and native calls run on its worker. */
public final class UsbSession implements Runnable {
    public static final int VID=0x0525,PID=0xa4a0;
    private final UsbManager manager;
    public final UsbDevice device;
    private final DiagnosticLog log;
    private UsbDeviceConnection connection;
    private UsbInterface usbInterface;
    private UsbEndpoint in,out;
    private UsbReader reader;
    private ThermalProcessor processor;
    private volatile boolean running=true;
    private final AtomicInteger calibrationRequest=new AtomicInteger();
    public volatile boolean finished;
    public volatile String status="正在打开设备";
    public volatile ThermalProcessor.Frame frame;
    public volatile int frameCount;
    public volatile ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
    public volatile AutoCalibrationLevel autoCalibrationLevel=AutoCalibrationLevel.DEFAULT;
    public UsbSession(UsbManager manager,UsbDevice device,DiagnosticLog log) { this.manager=manager; this.device=device; this.log=log; }
    public void stop() { running=false; frame=null; }
    public boolean isRunning() { return running; }
    public void calibrate() { calibrationRequest.compareAndSet(0,1); frame=null; }
    public void calibrateFully() { calibrationRequest.set(2); frame=null; }
    private void state(String message) { status=message; log.add(message); }
    @Override public void run() {
        try {
            if(!running) return;
            log.clearCapture();
            open();
            send("StopX=1"); drain();
            byte[] parameter=null;
            try {
                send("GetParamLine=1"); parameter=reader.exact(240,SystemClock.elapsedRealtime()+2000,()->!running);
                log.parameters(parameter);
                if(!Protocol.validHeader(parameter,0)) throw new IOException("参数行不是已知 120×92 格式");
                log.add("参数行验证通过；固件版本 "+(Protocol.shorts(parameter)[1]&65535));
            } catch(IOException e) {
                log.add("参数行读取："+e.getMessage()+"；尝试实时帧识别"); drain();
            }
            Cb360Calibration calibration=null; String failure=null;
            if(parameter!=null && Protocol.validHeader(parameter,0)) {
                try {
                    state("正在读取设备校准数据");
                    int module=readPage(490,1,2000)[0]&255;
                    int count=Cb360Calibration.checkedCount(Protocol.shorts(readPage(488,2,2000))[0]&65535);
                    short[] temperatures=Protocol.shorts(readPage(487,count*2,2000));
                    int total=count*120*92*2;
                    byte[] k=new byte[total];
                    for(int offset=0,index=0;offset<total;offset+=51200,index++) {
                        byte[] chunk=readPage(300+25*index,51201,5000);
                        System.arraycopy(chunk,0,k,offset,Math.min(51200,total-offset));
                    }
                    log.calibrationK(k);
                    short[] curves=Cb360Calibration.decodeCurveResponse(count,readPage(462,Cb360Calibration.curveReadLength(count),5000));
                    calibration=new Cb360Calibration(temperatures,Protocol.shorts(k),curves);
                    log.add("已读取 CB360 校准表："+count+" 个 FPA 档位，每档两条 600 点曲线；模块类型 "+module);
                } catch(IOException | IllegalArgumentException e) {
                    failure=e instanceof IOException?"测温数据读取失败，请重新连接或导出诊断":"测温数据格式未通过检查，请导出诊断";
                    log.add("设备校准校验未通过："+e.getMessage());
                    send("StopX=1"); drain();
                }
            } else failure="参数行未确认；仅尝试原始帧预览";
            processor=new ThermalProcessor(calibration,log,failure);
            if(!running) return;
            send("StartX=1"); state(calibration==null?"已开始接收热像 · 暂无温度":"采集中 · 等待快门校准");
            stream();
        } catch(IOException | RuntimeException e) {
            if(running) state("连接停止："+e.getMessage());
        } finally {
            running=false; frame=null;
            if(connection!=null) {
                try { send("ShutterOn=1"); } catch(IOException e) { log.add("停止时打开快门："+e.getMessage()); }
                try { send("StopX=1"); } catch(IOException e) { log.add("停止数据流："+e.getMessage()); }
                if(processor!=null) processor.close();
                if(usbInterface!=null) connection.releaseInterface(usbInterface);
                connection.close();
            }
            finished=true;
            if(!status.startsWith("连接停止")) state("已断开连接");
        }
    }
    private void open() throws IOException {
        if(device.getVendorId()!=VID || device.getProductId()!=PID) throw new IOException("USB 标识未确认，未发送命令");
        for(int i=0;i<device.getInterfaceCount();i++) {
            UsbInterface candidate=device.getInterface(i);
            if(candidate.getAlternateSetting()!=1 || candidate.getEndpointCount()!=2) continue;
            UsbEndpoint input=null,output=null;
            for(int j=0;j<candidate.getEndpointCount();j++) {
                UsbEndpoint endpoint=candidate.getEndpoint(j);
                if(endpoint.getType()==UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if(endpoint.getDirection()==UsbConstants.USB_DIR_IN) input=endpoint; else output=endpoint;
                }
            }
            if(input!=null && output!=null) { usbInterface=candidate; in=input; out=output; break; }
        }
        if(usbInterface==null) throw new IOException("找不到 CB360 双 bulk 端点（alternate=1）");
        connection=manager.openDevice(device);
        if(connection==null) throw new IOException("无法打开 USB，检查授权和占用");
        if(!connection.claimInterface(usbInterface,true) || !connection.setInterface(usbInterface)) throw new IOException("无法选择 USB 接口");
        reader=new UsbReader((b,o,n,t)->connection.bulkTransfer(in,b,o,n,t),SystemClock::elapsedRealtime);
        log.add("USB 接口 "+usbInterface.getId()+" alt=1 in="+in.getAddress()+" out="+out.getAddress());
    }
    private byte[] readPage(int page,int length,int timeout) throws IOException {
        if(!running) throw new IOException("已取消");
        byte[] command=Protocol.readCommand(page,length);
        log.add("读取校准页 "+page+"，请求 "+length+" 字节");
        send(command);
        byte[] response=reader.exact(length,SystemClock.elapsedRealtime()+timeout,()->!running);
        log.page(page,response); log.add("校准页 "+page+" 接收完整 "+response.length+" 字节");
        return response;
    }
    private void send(String command) throws IOException { send(command.getBytes(StandardCharsets.US_ASCII)); }
    private void send(byte[] command) throws IOException {
        int n=connection.bulkTransfer(out,command,command.length,100);
        if(n!=command.length) throw new IOException("USB 指令发送失败 "+n+"/"+command.length);
    }
    private void drain() {
        byte[] buffer=new byte[16384]; long deadline=SystemClock.elapsedRealtime()+1000;
        while(running && SystemClock.elapsedRealtime()<deadline) if(connection.bulkTransfer(in,buffer,buffer.length,50)<=0) break;
    }
    private void stream() throws IOException {
        FrameAssembler assembler=new FrameAssembler(); byte[] buffer=new byte[16384];
        long started=SystemClock.elapsedRealtime(),lastFrame=started,lastCalibrationAttempt=0;
        Cb360ShutterCycle shutter=new Cb360ShutterCycle();
        Cb360ShutterCycle.Mode shutterMode=null;
        long shutterStartedAt=-1,bReadyAt=-1,nucSentAt=-1;
        int pendingIndex=-1; long indexDeadline=0;
        while(running) {
            long now=SystemClock.elapsedRealtime();
            String shutterCommand=shutter.next(now);
            if(shutterCommand!=null) {
                send(shutterCommand);
                long sentAt=SystemClock.elapsedRealtime();
                if("DoNUC=1".equals(shutterCommand)) { shutter.afterNucSent(sentAt); nucSentAt=sentAt; }
                else if("ShutterOn=1".equals(shutterCommand)) {
                    processor.correctionFinished(shutterMode);
                    log.add("快门周期结束 mode="+shutterMode+" closed_ms="+(sentAt-shutterStartedAt)
                            +" stable_b="+(bReadyAt>=0)+" b_ready_elapsed="+bReadyAt+" nuc_elapsed="+nucSentAt);
                }
                log.add("快门命令 "+shutterCommand+" elapsed="+sentAt);
            }
            if(pendingIndex>=0) {
                if(processor.activeIndex()==pendingIndex) {
                    log.add("活动档位已确认 "+pendingIndex+" elapsed="+now); pendingIndex=-1;
                } else if(now>=indexDeadline) throw new IOException("设备没有确认校准档位切换，请导出诊断");
            }
            int needed=processor.requiredIndex();
            if(pendingIndex<0 && !shutter.active() && needed>=0 && needed!=processor.activeIndex()) {
                processor.invalidateReference(); frame=null;
                send(Protocol.detectIndexCommand(needed,processor.profileCount()));
                pendingIndex=needed; indexDeadline=now+2500;
                state("正在切换设备校准档位 "+needed);
                log.add("发送 SetDetectIndex="+needed+" elapsed="+now);
            }
            ThermalProcessor.Settings controlSettings=settings;
            processor.setAutoCalibrationLevel(autoCalibrationLevel);
            boolean requested=calibrationRequest.get()>0 || (processor.wantsShutter(now,controlSettings) && now-lastCalibrationAttempt>5000);
            if(requested && !shutter.active() && pendingIndex<0 && needed>=0 && processor.canStartCorrection()) {
                int manual=calibrationRequest.getAndSet(0);
                String correctionReason=manual==2?"用户完整校正":manual==1?"用户快速校正，按参考条件选择":processor.automaticCorrectionReason(now,controlSettings);
                boolean sceneCorrection=manual==0 && processor.sceneCorrectionRequested(controlSettings);
                shutterMode=processor.correctionMode(now,controlSettings,manual==2);
                lastCalibrationAttempt=now; processor.beginCorrection(shutterMode); frame=null;
                send("ShutterOff=1"); long closedAt=SystemClock.elapsedRealtime(); shutter.begin(closedAt,shutterMode);
                shutterStartedAt=closedAt; bReadyAt=nucSentAt=-1;
                processor.correctionStarted(closedAt,sceneCorrection);
                state(shutterMode==Cb360ShutterCycle.Mode.FULL_NUC?"完整快门校正中，约 3 秒":"快速快门刷新中");
                log.add("快门命令 ShutterOff=1 elapsed="+closedAt+" mode="+shutterMode+" reason="+correctionReason);
            }
            int received=connection.bulkTransfer(in,buffer,buffer.length,100);
            java.util.List<byte[]> burst=received>0?new java.util.ArrayList<>(assembler.feed(buffer,received)):new java.util.ArrayList<>();
            if(settings.comparison && received>0) {
                // Only coalesce complete frames already assembled from a successful read.
                // A short-timeout bulk transfer can consume a partial frame but return -1;
                // speculative drain reads would then discard bytes and lose synchronization.
                java.util.List<byte[]> newest=StreamingFrameBatch.latest(burst);
                if(newest.size()!=burst.size()) log.add("双图对照丢弃积压旧帧 "+(burst.size()-newest.size())+"，两路同步");
                burst=newest;
            }
            for(byte[] bytes:burst) {
                processor.settings=settings;
                processor.setAutoCalibrationLevel(autoCalibrationLevel);
                ThermalProcessor.Frame processed=processor.process(bytes);
                if(shutter.active() && processor.hasShutterReference()) {
                    long capturedAt=SystemClock.elapsedRealtime();
                    shutter.referenceCaptured(capturedAt);
                    if(bReadyAt<0) { bReadyAt=capturedAt; log.add("快门稳定 B 已更新 elapsed="+capturedAt+" mode="+shutterMode); }
                }
                log.frame(bytes,processed.diagnostic,processed.time);
                if(!running) break;
                frame=processed; frameCount++; lastFrame=SystemClock.elapsedRealtime();
                if(!shutter.active() && pendingIndex<0) status=processed.reason==null?"采集中 · 实验表面温度":processed.reason;
                if(frameCount==1) log.add("第一帧通过同步与尺寸校验，22320 字节");
                if(frameCount%25==0) log.add("选点="+frame.x+","+frame.y+" 实验温度="+frame.temperature+" 状态="+(frame.reason==null?"待参考核验":frame.reason));
            }
            if(SystemClock.elapsedRealtime()-lastFrame>(frameCount==0?6000:3000))
                throw new IOException(frameCount==0?"没有收到已知格式热像帧，请导出诊断":"热像帧超时，请重新连接");
        }
    }
}
