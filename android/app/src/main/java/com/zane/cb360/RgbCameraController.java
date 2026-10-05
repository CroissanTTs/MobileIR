package com.zane.cb360;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Range;
import android.util.Size;
import java.util.Collections;

/**
 * Opt-in phone-camera RGB sampling. All Camera2 work and YUV conversion run away from USB/UI work.
 * Caller owns runtime CAMERA permission and must stop when its preview is no longer in use.
 */
public final class RgbCameraController {
    public interface Listener {
        void onFrame(RgbFrame frame);
        void onStatus(String message);
        void onError(String message);
    }
    private static final int MAX_LONG=640,MAX_SHORT=480;
    private final Context context;
    private final Listener listener;
    private final Handler callbacks=new Handler(Looper.getMainLooper());
    private final Object lock=new Object();
    private long generation;
    private boolean requested;
    private CameraLens requestedLens=CameraLens.BACK;
    private Run run;
    private Runnable releasedCallback;

    public RgbCameraController(Context owner,Listener listener) {
        if(owner==null || listener==null) throw new IllegalArgumentException("Context and RGB listener are required");
        Context application=owner.getApplicationContext(); context=application==null?owner:application; this.listener=listener;
    }
    /** Idempotent asynchronous start. A prior closing device is released before opening a replacement. */
    public void start() {
        start(CameraLens.BACK);
    }
    /** Selects exactly this lens. Switching invalidates the old run before it is closed. */
    public void start(CameraLens lens) {
        if(lens==null) throw new IllegalArgumentException("必须指定前置或后置摄像头");
        synchronized(lock) {
            if(requested && requestedLens==lens) return;
            requestedLens=lens; requested=true; generation++;
            if(run==null) launchLocked();
            else { Run closing=run; closing.pendingFrame=null; closing.worker.post(closing::shutdown); }
        }
    }
    /** Read-only catalog query. A service/metadata failure reports unavailable, never another lens. */
    public boolean supportsLens(CameraLens lens) {
        if(lens==null) return false;
        try {
            CameraManager manager=(CameraManager)context.getSystemService(Context.CAMERA_SERVICE);
            return manager!=null && select(manager,lens)!=null;
        } catch(CameraAccessException | RuntimeException e) { return false; }
    }
    /** Invalidates queued callbacks immediately; camera, reader and worker resources close asynchronously. */
    public void stop() {
        synchronized(lock) {
            requested=false; generation++;
            if(run!=null) { Run closing=run; closing.worker.post(closing::shutdown); }
        }
    }
    /** Used for language recreation: the next Activity starts only after CameraDevice.onClosed. */
    public void stopAndThen(Runnable released) {
        synchronized(lock) {
            stop();
            if(run==null) callbacks.post(released);
            else releasedCallback=released;
        }
    }
    private void launchLocked() {
        run=new Run(generation,requestedLens); Run opening=run; opening.worker.post(opening::open);
    }
    private boolean current(Run candidate) {
        synchronized(lock) { return requested && run==candidate && generation==candidate.token; }
    }
    private void deliver(Run source,String message,boolean error) {
        callbacks.post(()->{
            synchronized(lock) { if(generation!=source.token) return; }
            if(error) listener.onError(message); else listener.onStatus(message);
        });
    }
    private void fail(Run source,String message) {
        synchronized(lock) {
            if(run==source && generation==source.token && requested) { requested=false; deliver(source,message,true); }
        }
        source.shutdown();
    }
    private void finished(Run source) {
        synchronized(lock) {
            if(run!=source) return;
            run=null;
            if(releasedCallback!=null) { Runnable released=releasedCallback; releasedCallback=null; callbacks.post(released); }
            if(requested) launchLocked();
        }
    }
    private final class Run {
        final long token;
        final CameraLens lens;
        final HandlerThread thread;
        final Handler worker;
        CameraDevice device;
        CameraCaptureSession session;
        ImageReader reader;
        CameraCharacteristics characteristics;
        boolean opening,awaitingDeviceClose,stopped,finished;
        boolean timestampReliable;
        boolean frontFacing;
        int sensorOrientation;
        // Guarded by lock. Only one main-thread frame delivery may be queued for this run.
        RgbFrame pendingFrame;
        boolean frameDeliveryQueued;

        Run(long token,CameraLens lens) {
            this.token=token; this.lens=lens; thread=new HandlerThread("CB360-RGB-"+token); thread.start(); worker=new Handler(thread.getLooper());
        }
        @SuppressLint("MissingPermission")
        void open() {
            if(!current(this)) { shutdown(); return; }
            if(context.checkPermission(Manifest.permission.CAMERA,Process.myPid(),Process.myUid())!=PackageManager.PERMISSION_GRANTED) {
                fail(this,"可见光相机未授权，请允许相机权限后重试"); return;
            }
            CameraManager manager=(CameraManager)context.getSystemService(Context.CAMERA_SERVICE);
            if(manager==null) { fail(this,"此设备没有可用的相机服务"); return; }
            try {
                SelectedCamera selected=select(manager,lens);
                if(selected==null) { fail(this,"未找到支持可见光预览的"+lens.label); return; }
                characteristics=selected.characteristics;
                Integer facing=characteristics.get(CameraCharacteristics.LENS_FACING);
                if(facing==null || facing!=lens.facing) { fail(this,"相机镜头信息与所选"+lens.label+"不一致"); return; }
                frontFacing=facing==CameraCharacteristics.LENS_FACING_FRONT;
                Size[] supported=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(ImageFormat.YUV_420_888);
                int[][] sizes=new int[supported.length][2]; for(int i=0;i<supported.length;i++) { sizes[i][0]=supported[i].getWidth(); sizes[i][1]=supported[i].getHeight(); }
                int[] size=CameraImageMath.selectStreamSize(sizes,MAX_LONG,MAX_SHORT);
                Integer orientation=characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION); sensorOrientation=orientation==null?0:orientation;
                Integer source=characteristics.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE);
                timestampReliable=source!=null && source==CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME;
                reader=ImageReader.newInstance(size[0],size[1],ImageFormat.YUV_420_888,3);
                reader.setOnImageAvailableListener(this::readLatest,worker);
                deliver(this,"正在打开"+lens.label,false);
                opening=true;
                manager.openCamera(selected.id,deviceCallback,worker);
            } catch(CameraAccessException | SecurityException | IllegalArgumentException | IllegalStateException e) {
                opening=false; fail(this,"可见光相机无法打开："+errorDetail(e));
            }
        }
        final CameraDevice.StateCallback deviceCallback=new CameraDevice.StateCallback() {
            @Override public void onOpened(CameraDevice camera) {
                opening=false; device=camera;
                if(stopped || !current(Run.this)) { shutdown(); return; }
                try {
                    camera.createCaptureSession(Collections.singletonList(reader.getSurface()),sessionCallback,worker);
                } catch(CameraAccessException | IllegalArgumentException | IllegalStateException e) {
                    fail(Run.this,"可见光预览无法配置："+errorDetail(e));
                }
            }
            @Override public void onDisconnected(CameraDevice camera) {
                opening=false; device=camera; fail(Run.this,"可见光相机已断开，请重新选择融合模式");
            }
            @Override public void onError(CameraDevice camera,int error) {
                opening=false; device=camera; fail(Run.this,cameraError(error));
            }
            @Override public void onClosed(CameraDevice camera) {
                opening=false; awaitingDeviceClose=false; device=null;
                if(!stopped) fail(Run.this,"可见光相机已关闭");
                finishIfReleased();
            }
        };
        final CameraCaptureSession.StateCallback sessionCallback=new CameraCaptureSession.StateCallback() {
            @Override public void onConfigured(CameraCaptureSession capture) {
                if(stopped || !current(Run.this) || device==null || reader==null) { capture.close(); return; }
                session=capture;
                try {
                    CaptureRequest.Builder request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW); request.addTarget(reader.getSurface());
                    int[] af=characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
                    if(contains(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)) request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                    else if(contains(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)) request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
                    if(contains(characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES),CaptureRequest.CONTROL_AE_MODE_ON)) request.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON);
                    if(contains(characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES),CaptureRequest.CONTROL_AWB_MODE_AUTO)) request.set(CaptureRequest.CONTROL_AWB_MODE,CaptureRequest.CONTROL_AWB_MODE_AUTO);
                    Range<Integer> fps=previewFps(characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES));
                    if(fps!=null) request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,fps);
                    capture.setRepeatingRequest(request.build(),null,worker);
                    deliver(Run.this,lens.label+" · 可见光采集已启动",false);
                } catch(CameraAccessException | IllegalArgumentException | IllegalStateException e) {
                    fail(Run.this,"可见光采集无法启动："+errorDetail(e));
                }
            }
            @Override public void onConfigureFailed(CameraCaptureSession capture) {
                capture.close(); fail(Run.this,"此相机不支持当前可见光采集配置");
            }
        };
        void readLatest(ImageReader source) {
            Image image=null; String failure=null;
            try {
                image=source.acquireLatestImage();
                if(image==null || stopped || !current(this)) return;
                long received=SystemClock.elapsedRealtime(),receivedWall=System.currentTimeMillis();
                Image.Plane[] planes=image.getPlanes();
                if(image.getFormat()!=ImageFormat.YUV_420_888 || planes.length!=3) throw new IllegalArgumentException("不支持的相机图像格式");
                Rect crop=image.getCropRect();
                CameraImageMath.Pixels pixels=CameraImageMath.yuv420(plane(planes[0]),plane(planes[1]),plane(planes[2]),image.getWidth(),image.getHeight(),crop.left,crop.top,crop.right,crop.bottom,MAX_LONG,MAX_SHORT);
                long timestamp=image.getTimestamp(),capture=timestamp/1000000L;
                boolean comparable=timestampReliable && timestamp>0 && capture<=received && received-capture<10000;
                long time=comparable?capture:received,wall=receivedWall-(received-time);
                offerFrame(RgbFrame.takeOwnership(pixels,time,sensorOrientation,frontFacing,wall,timestamp,comparable));
            } catch(IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) {
                if(!stopped && current(this)) failure="可见光图像读取失败："+errorDetail(e);
            } finally { if(image!=null) image.close(); }
            if(failure!=null) fail(this,failure);
        }
        void offerFrame(RgbFrame frame) {
            synchronized(lock) {
                if(!current(this)) return;
                pendingFrame=frame;
                if(frameDeliveryQueued) return;
                frameDeliveryQueued=true;
            }
            callbacks.post(()->{
                RgbFrame latest;
                synchronized(lock) {
                    latest=pendingFrame; pendingFrame=null; frameDeliveryQueued=false;
                    if(!current(this)) return;
                }
                if(latest!=null) listener.onFrame(latest);
            });
        }
        void shutdown() {
            stopped=true;
            synchronized(lock) { pendingFrame=null; }
            if(session!=null) { session.close(); session=null; }
            if(device!=null) { CameraDevice closing=device; device=null; awaitingDeviceClose=true; closing.close(); }
            if(reader!=null) { reader.setOnImageAvailableListener(null,null); reader.close(); reader=null; }
            // Keep the event looper alive until an outstanding open/close callback can release its device.
            finishIfReleased();
        }
        void finishIfReleased() {
            if(!stopped || opening || awaitingDeviceClose || finished) return;
            finished=true; thread.quitSafely(); finished(this);
        }
    }
    private static final class SelectedCamera {
        final String id; final CameraCharacteristics characteristics;
        SelectedCamera(String id,CameraCharacteristics characteristics) { this.id=id;this.characteristics=characteristics; }
    }
    private static SelectedCamera select(CameraManager manager,CameraLens lens) throws CameraAccessException {
        String[] ids=manager.getCameraIdList();
        int[] facing=new int[ids.length]; boolean[] usableYuv=new boolean[ids.length];
        CameraCharacteristics[] characteristics=new CameraCharacteristics[ids.length];
        for(int i=0;i<ids.length;i++) {
            CameraCharacteristics candidate=manager.getCameraCharacteristics(ids[i]);characteristics[i]=candidate;
            Integer direction=candidate.get(CameraCharacteristics.LENS_FACING);facing[i]=direction==null?-1:direction;
            if(facing[i]==lens.facing) {
                StreamConfigurationMap map=candidate.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                Size[] sizes=map==null?null:map.getOutputSizes(ImageFormat.YUV_420_888);
                usableYuv[i]=sizes!=null && sizes.length>0;
            }
            // Stop at the first usable requested facing, preserving back-camera enumeration behavior.
            if(usableYuv[i]) break;
        }
        int selected=CameraSelection.index(lens,facing,usableYuv);
        return selected<0?null:new SelectedCamera(ids[selected],characteristics[selected]);
    }
    private static CameraImageMath.Plane plane(Image.Plane plane) { return new CameraImageMath.Plane(plane.getBuffer(),plane.getRowStride(),plane.getPixelStride()); }
    private static boolean contains(int[] values,int expected) { if(values!=null) for(int value:values) if(value==expected) return true; return false; }
    private static Range<Integer> previewFps(Range<Integer>[] ranges) {
        if(ranges==null) return null;
        int[][] values=new int[ranges.length][];
        for(int i=0;i<ranges.length;i++) if(ranges[i]!=null) values[i]=new int[]{ranges[i].getLower(),ranges[i].getUpper()};
        int[] selected=CameraImageMath.selectPreviewFps(values);
        return selected==null?null:new Range<>(selected[0],selected[1]);
    }
    private static String errorDetail(Exception error) { String detail=error.getMessage(); return detail==null?error.getClass().getSimpleName():detail; }
    private static String cameraError(int error) {
        switch(error) {
            case CameraDevice.StateCallback.ERROR_CAMERA_IN_USE: return "可见光相机正在被其他应用使用";
            case CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE: return "可见光相机资源不足，请关闭其他相机应用";
            case CameraDevice.StateCallback.ERROR_CAMERA_DISABLED: return "系统已禁用可见光相机";
            case CameraDevice.StateCallback.ERROR_CAMERA_DEVICE: return "可见光相机发生设备错误";
            case CameraDevice.StateCallback.ERROR_CAMERA_SERVICE: return "可见光相机服务发生错误";
            default: return "可见光相机无法使用（错误 "+error+"）";
        }
    }
}
