package com.zane.cb360;

import android.os.SystemClock;
import com.zane.cb360.protocol.*;
import com.zane.cb360.protocol.Cb360Calibration;
import com.zane.cb360.protocol.Protocol;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import org.json.*;

/** Worker-thread-only independent CB360 processing, calibration and measurement state. */
public final class ThermalProcessor implements AutoCloseable {
    public static final class Settings {
        public final float distance;
        public final boolean autoRegion;
        public final int rotation;
        public final int point;
        public final long generation;
        public final ThermalPalette palette;
        public final boolean detail,stabilize,comparison;
        public final ThermalTool tool;
        public final MeasurementRegion faceRegion;
        public final MeasurementRegion region;
        public final boolean windowLocked;
        public final boolean observationOnly,distanceDeclaredBeyondRange;
        public final int brightness,contrast;
        public final boolean fixedTemperature;
        public final TemperatureProfile temperatureProfile;
        public final boolean adaptiveRainbow;
        public Settings(float distance) {
            this(distance,true,90);
        }
        public Settings(float distance,boolean autoRegion,int rotation) {
            this(distance,autoRegion,rotation,45*120+60,0);
        }
        public Settings(float distance,boolean autoRegion,int rotation,int point,long generation) {
            this(distance,autoRegion,rotation,point,generation,ThermalPalette.RAINBOW,true);
        }
        public Settings(float distance,boolean autoRegion,int rotation,int point,long generation,ThermalPalette palette,boolean detail) {
            this(distance,autoRegion?ThermalTool.CENTER:ThermalTool.POINT,rotation,point,generation,palette,detail,MeasurementRegion.DEFAULT,false);
        }
        private Settings(float distance,ThermalTool tool,int rotation,int point,long generation,ThermalPalette palette,boolean detail,
                         MeasurementRegion region,boolean windowLocked) {
            this(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,false,false,50,50,true,TemperatureProfile.OBJECT,false,true,MeasurementRegion.FACE_DEFAULT,false);
        }
        private Settings(float distance,ThermalTool tool,int rotation,int point,long generation,ThermalPalette palette,boolean detail,
                         MeasurementRegion region,boolean windowLocked,boolean observationOnly,boolean distanceDeclaredBeyondRange,
                         int brightness,int contrast,boolean fixedTemperature,TemperatureProfile temperatureProfile,boolean adaptiveRainbow,boolean stabilize,MeasurementRegion faceRegion,boolean comparison) {
            if(distance!=.5f && distance!=1f) throw new IllegalArgumentException("距离仅支持 0.5m 或 1m");
            new DisplayOrientation(rotation);
            if(point<0 || point>=10800 || generation<0) throw new IllegalArgumentException("测量设置无效");
            if(palette==null || tool==null || region==null || temperatureProfile==null || faceRegion==null) throw new IllegalArgumentException("工具或显示设置缺失");
            if(brightness<0 || brightness>100 || contrast<0 || contrast>100) throw new IllegalArgumentException("显示控制超出范围");
            this.distance=distance; this.autoRegion=tool==ThermalTool.CENTER || tool==ThermalTool.EXTREMES; this.rotation=rotation;
            this.point=autoRegion?45*120+60:tool==ThermalTool.REGION?region.centerPoint():tool==ThermalTool.FACE?faceRegion.centerPoint():point; this.generation=generation;
            this.palette=palette; this.detail=detail; this.stabilize=stabilize;
            this.tool=tool; this.faceRegion=faceRegion; this.region=region; this.windowLocked=windowLocked;
            this.observationOnly=observationOnly || distanceDeclaredBeyondRange; this.distanceDeclaredBeyondRange=distanceDeclaredBeyondRange;
            this.brightness=brightness; this.contrast=contrast;
            this.fixedTemperature=fixedTemperature;
            this.temperatureProfile=temperatureProfile;
            this.adaptiveRainbow=adaptiveRainbow; this.comparison=false;
        }
        public Settings withRotation(int degrees) {
            return new Settings(distance,tool,degrees,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withMeasurement(float distance,boolean autoRegion,int point,long generation) {
            return new Settings(distance,autoRegion?ThermalTool.CENTER:ThermalTool.POINT,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withAppearance(ThermalPalette palette,boolean detail) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withTool(ThermalTool tool,int point,MeasurementRegion region,long generation) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,tool==ThermalTool.FACE?TemperatureProfile.HUMAN_SURFACE:temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withDistance(float distance,long generation) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,false,false,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withWindowLock(boolean locked) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,locked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withObservation(boolean observe,boolean declaredBeyond,long generation) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observe,declaredBeyond,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withDisplayControls(int brightness,int contrast) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withTemperatureScale(boolean fixed) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixed,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withTemperatureProfile(TemperatureProfile profile) {
            ThermalTool next=profile==TemperatureProfile.HUMAN_SURFACE && temperatureProfile!=profile?ThermalTool.FACE:
                    tool==ThermalTool.FACE && profile==TemperatureProfile.OBJECT?ThermalTool.POINT:tool;
            return new Settings(distance,next,rotation,point,profile==temperatureProfile?generation:generation+1,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,profile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withAdaptiveRainbow(boolean enabled) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,enabled,stabilize,faceRegion,comparison);
        }
        public Settings withStabilization(boolean enabled) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,enabled,faceRegion,comparison);
        }
        public Settings withFaceRegion(MeasurementRegion faceRegion,long generation) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,comparison);
        }
        public Settings withComparison(boolean enabled) {
            return new Settings(distance,tool,rotation,point,generation,palette,detail,region,windowLocked,observationOnly,distanceDeclaredBeyondRange,brightness,contrast,fixedTemperature,temperatureProfile,adaptiveRainbow,stabilize,faceRegion,enabled);
        }
        public boolean sameMeasurement(Settings other) {
            return other!=null && distance==other.distance && autoRegion==other.autoRegion
                    && point==other.point && generation==other.generation && tool==other.tool && region.equals(other.region)
                    && observationOnly==other.observationOnly && distanceDeclaredBeyondRange==other.distanceDeclaredBeyondRange
                    && temperatureProfile==other.temperatureProfile && faceRegion.equals(other.faceRegion);
        }
        public boolean permitsSceneCorrection(Settings analyzed) { return !observationOnly && sameMeasurement(analyzed); }
    }
    public static final class Frame {
        public final int[] pixels;
        public final float temperature;
        public final String reason,diagnostic;
        public final long time;
        public final int x,y;
        public final boolean corrected;
        public final boolean autoRegion;
        public final MeasurementQuality.Snapshot quality;
        public final Settings settings;
        public final ThermalTools.Summary measurements;
        public final long capturedAtWallMs;
        public final AutoCapturePolicy.Snapshot automation;
        public final TemperatureColourMap.Result temperatureColors;
        public final AdaptiveRainbow.Result adaptiveColors;
        public final AlgorithmComparison comparison;
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings) {
            this(pixels,temperature,reason,time,x,y,corrected,diagnostic,autoRegion,quality,settings,null,0);
        }
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings,ThermalTools.Summary measurements,long capturedAtWallMs) {
            this(pixels,temperature,reason,time,x,y,corrected,diagnostic,autoRegion,quality,settings,measurements,capturedAtWallMs,null);
        }
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings,ThermalTools.Summary measurements,long capturedAtWallMs,
                     AutoCapturePolicy.Snapshot automation) {
            this(pixels,temperature,reason,time,x,y,corrected,diagnostic,autoRegion,quality,settings,measurements,capturedAtWallMs,automation,null);
        }
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings,ThermalTools.Summary measurements,long capturedAtWallMs,
                     AutoCapturePolicy.Snapshot automation,TemperatureColourMap.Result temperatureColors) {
            this(pixels,temperature,reason,time,x,y,corrected,diagnostic,autoRegion,quality,settings,measurements,capturedAtWallMs,automation,temperatureColors,null);
        }
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings,ThermalTools.Summary measurements,long capturedAtWallMs,
                     AutoCapturePolicy.Snapshot automation,TemperatureColourMap.Result temperatureColors,AdaptiveRainbow.Result adaptiveColors) {
            this(pixels,temperature,reason,time,x,y,corrected,diagnostic,autoRegion,quality,settings,measurements,capturedAtWallMs,automation,temperatureColors,adaptiveColors,null);
        }
        public Frame(int[] pixels,float temperature,String reason,long time,int x,int y,boolean corrected,String diagnostic,
                     boolean autoRegion,MeasurementQuality.Snapshot quality,Settings settings,ThermalTools.Summary measurements,long capturedAtWallMs,
                     AutoCapturePolicy.Snapshot automation,TemperatureColourMap.Result temperatureColors,AdaptiveRainbow.Result adaptiveColors,AlgorithmComparison comparison) {
            this.pixels=pixels; this.temperature=temperature; this.reason=reason; this.time=time;
            this.x=x; this.y=y; this.corrected=corrected; this.diagnostic=diagnostic; this.autoRegion=autoRegion; this.quality=quality;
            this.settings=settings;
            this.measurements=measurements; this.capturedAtWallMs=capturedAtWallMs;
            this.automation=automation;
            this.temperatureColors=temperatureColors;
            this.adaptiveColors=adaptiveColors;
            this.comparison=null;
        }
        public boolean canShowMeasurements() {
            return corrected && settings!=null && !settings.observationOnly &&
                    (automation==null?reason==null:automation.mode==AutoCapturePolicy.Mode.MEASURING);
        }
        public boolean canShowTemperature() {
            return canShowMeasurements() && reason==null && !Float.isNaN(temperature) && !Float.isInfinite(temperature)
                    && temperature>=TemperatureReadout.MIN_C && temperature<=TemperatureReadout.MAX_C;
        }
        public boolean matchesSettings(Settings current) {
            return settings.sameMeasurement(current) && autoRegion==current.autoRegion && y*120+x==current.point;
        }
        public boolean matchesAppearance(Settings current) {
            return current!=null && settings.palette==current.palette && settings.detail==current.detail && settings.windowLocked==current.windowLocked
                    && settings.brightness==current.brightness && settings.contrast==current.contrast && settings.fixedTemperature==current.fixedTemperature && settings.temperatureProfile==current.temperatureProfile
                    && settings.adaptiveRainbow==current.adaptiveRainbow && settings.stabilize==current.stabilize && settings.comparison==current.comparison;
        }
    }
    private final Cb360Calibration calibration;
    private final DiagnosticLog log;
    private final HostCalibration host;
    private final Cb360Reference reference=new Cb360Reference();
    private final ThermalRenderer renderer=new ThermalRenderer();
    private IndependentImageCore independentImage;
    private IndependentTemperatureCore independentTemperature;
    private short[] independentReference;
    private String independentFailure;
    private String imageFrameFailure;
    private String independentTemperatureFailure;
    private final MeasurementQuality quality=new MeasurementQuality();
    private final AutoCapturePolicy automation=new AutoCapturePolicy();
    private Settings lastMeasurement;
    private int kIndex=-1,requiredIndex=-1,activeIndex=-1;
    private boolean disabled,parametersValid,shutterClosed;
    private SensorCalibrationState latestParameters;
    private String failure;
    private boolean displayReady;
    private int displayK=-1;
    private float displayDistance=Float.NaN;
    public volatile Settings settings=new Settings(1f);

    public ThermalProcessor(Cb360Calibration calibration,DiagnosticLog log,String calibrationFailure) {
        this.calibration=calibration; this.log=log; this.failure=calibrationFailure;
        host=calibration==null?null:Cb360Parameters.host(calibration);
        if(calibration!=null) {
            try { independentTemperature=new IndependentTemperatureCore(calibration.curveTable(),calibration.count,host); }
            catch(IllegalArgumentException e) { independentTemperatureFailure=e.getMessage(); }
        }
    }
    public void setAutoCalibrationLevel(AutoCalibrationLevel level) { automation.setLevel(level); }
    public int requiredIndex() { return requiredIndex; }
    public int activeIndex() { return activeIndex; }
    public int profileCount() { return calibration==null?0:calibration.count; }
    public boolean canStartCorrection() {
        return !disabled && parametersValid && requiredIndex==activeIndex && !shutterClosed;
    }
    public boolean wantsShutter(long now,Settings current) {
        return canStartCorrection() && automation.correctionAllowed(now)
                && (!reference.valid(latestParameters,now) || reference.needsFullNuc(latestParameters,now)
                    || sceneCorrectionRequested(current) || reference.refreshDue(latestParameters,now,automation.level()));
    }
    public String automaticCorrectionReason(long now,Settings current) {
        if(sceneCorrectionRequested(current)) return automation.snapshot().correctionReason;
        String problem=reference.reason(latestParameters,now);
        if(problem!=null) return problem;
        if(reference.needsFullNuc(latestParameters,now)) return "完整校正基线未确认或累计内部温漂达到门槛";
        return reference.refreshDue(latestParameters,now,automation.level())?"自动校正频率设置：提前刷新快门参考":null;
    }
    public Cb360ShutterCycle.Mode correctionMode(long now,Settings current,boolean forceFull) {
        return reference.correctionMode(latestParameters,now,forceFull || sceneCorrectionRequested(current));
    }
    public void beginCorrection(Cb360ShutterCycle.Mode mode) { reference.beginCycle(mode); }
    public void correctionFinished(Cb360ShutterCycle.Mode mode) { reference.completeCycle(mode); }
    public boolean hasShutterReference() { return reference.hasReference(); }
    public boolean sceneCorrectionRequested(Settings current) {
        return current!=null && current.permitsSceneCorrection(lastMeasurement) && automation.snapshot().requestCorrection;
    }
    public void correctionStarted(long now,boolean sceneCorrection) { automation.correctionStarted(now,sceneCorrection); }
    public void invalidateReference() { reference.beginCycle(); }
    public Frame process(byte[] bytes) {
        long now=SystemClock.elapsedRealtime();
        long wallTime=System.currentTimeMillis();
        short[] header=Protocol.shorts(Arrays.copyOf(bytes,Protocol.HEADER_BYTES));
        short[] raw=Protocol.shorts(Arrays.copyOfRange(bytes,Protocol.HEADER_BYTES,bytes.length));
        Settings s=settings;
        int selected=s.point,x=selected%120,y=selected/120;
        short[] displayY16=null; float temp=Float.NaN;
        IndependentTemperatureMap temperatureMap=null;
        String reason=failure==null?"未读取到设备校准数据":failure;
        boolean corrected=false; int signal=0,probeStep=0; short avg=0,y16Point=0,centerY16=0;
        SensorCalibrationState p=null; Cb360PointTemperature.Result reading=null;
        ThermalTools.Summary measurements=null;
        SceneMeasurementHealth.Report sceneHealth=null;
        float[] displayTemperatures=null;
        String scaleReason=s.fixedTemperature || s.adaptiveRainbow?(s.observationOnly?"远景或距离未知，摄氏温标不可用":"等待有效校准与快门参考"):null;
        parametersValid=false; requiredIndex=-1; imageFrameFailure=null; activeIndex=header[15]; shutterClosed=header[12]==1;
        if(calibration!=null && !disabled) {
            try {
                p=Cb360Parameters.from(header,calibration,s.distance); latestParameters=p;
                reference.sessionBaseline(p);
                requiredIndex=calibration.desiredIndex(Math.round(p.fRealTimeFocusTemp*100),activeIndex);
                parametersValid=true;
                if(kIndex!=activeIndex) {
                    kIndex=activeIndex; reference.beginCycle();
                    if(independentReference!=null) updateIndependentReference(independentReference);
                    log.add("本地 K 同步设备活动档位 "+kIndex);
                }
                if(requiredIndex!=activeIndex) {
                    reason="正在同步设备校准档位，请稍候";
                } else {
                    if(reference.observe(p,shutterClosed,now)) updateIndependentReference(raw);
                    reference.apply(p);
                    if(independentFailure!=null) reason=independentError(independentFailure);
                    else if(reference.hasReference() && !shutterClosed) {
                        IndependentImageCore.Result signals=null;
                        if(independentImage!=null && independentFailure==null) {
                            try { signals=independentImage.process(raw); }
                            catch(IllegalArgumentException e) { imageFrameFailure=e.getMessage(); reason=independentError(imageFrameFailure); }
                        } else reason=independentError(independentFailure==null?"图像校准参考不可用":independentFailure);
                        if(signals!=null) {
                            short[] y16=signals.y16;
                            displayY16=y16; corrected=true;
                            avg=(short)signals.avgB; centerY16=y16[y*120+x];
                            y16Point=centerY16; signal=y16Point-avg;
                            IndependentTemperatureCore.Evaluator evaluator=null;
                            if(independentTemperature!=null) {
                                try {
                                    probeStep=Cb360Parameters.probeStep(calibration,p);
                                    evaluator=independentTemperature.frame(p); independentTemperatureFailure=null;
                                }
                                catch(IllegalArgumentException e) { independentTemperatureFailure=e.getMessage(); }
                            }
                            temperatureMap=evaluator==null?null:new IndependentTemperatureMap(evaluator::value);
                            final IndependentTemperatureCore.Evaluator currentEvaluator=evaluator;
                            final IndependentTemperatureMap forward=temperatureMap;
                            final String unavailable=independentError(independentTemperatureFailure==null?"温度核心不可用":independentTemperatureFailure);
                            final short currentAvg=avg;
                            final int step=probeStep;
                            final boolean valid=reference.valid(p,now),closed=shutterClosed;
                            Map<Short,Cb360PointTemperature.Result> cache=new HashMap<>();
                            ThermalTools.Reader reader=value->{
                                Cb360PointTemperature.Result cachedReading=cache.get(value);
                                if(cachedReading==null) {
                                    cachedReading=s.observationOnly?new Cb360PointTemperature.Result(Float.NaN,"手动声明观察距离，仅显示相对冷暖",Float.NaN,Float.NaN,Float.NaN,Cb360PointTemperature.Problem.UNKNOWN):
                                            valid && forward==null?new Cb360PointTemperature.Result(Float.NaN,unavailable,Float.NaN,Float.NaN,Float.NaN,Cb360PointTemperature.Problem.NONFINITE):
                                            Cb360PointTemperature.calculate(value,currentAvg,valid,closed,step,forward==null?relative->Float.NaN:forward);
                                    if(cachedReading.problem==Cb360PointTemperature.Problem.NONFINITE) {
                                        String cause=currentEvaluator==null?unavailable:domainReason(currentEvaluator,value-currentAvg,step);
                                        cachedReading=new Cb360PointTemperature.Result(Float.NaN,cause,cachedReading.nativeValue,cachedReading.below,cachedReading.above,cachedReading.problem);
                                    }
                                    cache.put(value,cachedReading);
                                }
                                return cachedReading;
                            };
                            reading=reader.read(y16Point);
                            measurements=ThermalTools.calculate(y16,selected,s.region,s.tool,s.temperatureProfile,s.faceRegion,reader);
                            temp=measurements.primaryValue; reason=measurements.primaryReason;
                            if(valid && !s.observationOnly && measurements.hasRecoverableProblem())
                                sceneHealth=SceneMeasurementHealth.check(y16,reader);
                            if((s.fixedTemperature || s.adaptiveRainbow) && !s.observationOnly && valid && !closed) {
                                if(temperatureMap!=null) {
                                    displayTemperatures=temperatureMap.temperatures(y16,avg);
                                    scaleReason=null;
                                } else scaleReason=unavailable;
                            }
                        }
                    } else reason=shutterClosed?"快门校正中，请稍候":"等待自动快门校正，请稍候";
                }
            } catch(IllegalArgumentException e) {
                parametersValid=false; requiredIndex=-1; reference.beginCycle(); reason=independentError(e.getMessage());
            } catch(RuntimeException e) {
                disabled=true; requiredIndex=-1; reference.beginCycle();
                failure="独立算法运行失败："+e.getClass().getSimpleName(); reason=failure;
                log.add(failure+" "+e.getMessage());
            }
        }
        if(reason!=null) temp=Float.NaN;
        String measurementReason=reason;
        boolean ready=corrected && p!=null && !shutterClosed && reference.valid(p,now);
        boolean hardwareRecoverable=canStartCorrection();
        Cb360PointTemperature.Problem problem=measurements!=null?measurements.primaryProblem:
                shutterClosed?Cb360PointTemperature.Problem.SHUTTER:Cb360PointTemperature.Problem.REFERENCE;
        boolean widespreadFault=sceneHealth!=null && sceneHealth.widespreadSensorFault();
        // Recovery describes global readiness; each point keeps its own validity and display bound.
        // A directed range result is evidence, but a broad sensor fault still blocks every reading.
        boolean independentEvidence=measurements!=null && measurements.hasMeasurementEvidence() && !widespreadFault;
        if(widespreadFault && !SceneMeasurementHealth.recoverable(problem)) problem=Cb360PointTemperature.Problem.NONFINITE;
        AutoCapturePolicy.Snapshot automatic=automation.update(now,s.generation,ready,hardwareRecoverable,
                s.observationOnly,s.distanceDeclaredBeyondRange,problem,independentEvidence,widespreadFault);
        if(automatic.mode!=AutoCapturePolicy.Mode.MEASURING) {
            temp=Float.NaN;
            reason=measurementReason!=null && (disabled || calibration==null || !parametersValid || measurementReason.startsWith("独立算法"))?
                    measurementReason+"；暂时观察相对冷暖":automatic.message;
        }
        if(!s.sameMeasurement(lastMeasurement)) quality.restart();
        lastMeasurement=s;
        MeasurementQuality.Snapshot checked=quality.update(now,temp,s.generation,reason);
        // Both sides of a shutter/reference transition must release display history.
        // Point/rotation changes keep it; distance and active K change its context.
        if(!ready || !displayReady || displayK!=activeIndex || displayDistance!=s.distance) renderer.reset();
        displayReady=ready; displayK=activeIndex; displayDistance=s.distance;
        renderer.setStabilizationEnabled(s.stabilize);
        TemperatureColourMap.Result temperatureColors=null;
        AdaptiveRainbow.Result adaptiveColors=null;
        int[] pixels;
        if(s.adaptiveRainbow) {
            ThermalRenderer.LevelFrame levels=renderer.renderLevels(raw,displayY16,s.detail,now,s.windowLocked,s.brightness,s.contrast);
            boolean safeScale=ready && displayTemperatures!=null && !s.observationOnly;
            adaptiveColors=AdaptiveRainbow.render(levels,displayTemperatures,safeScale); pixels=adaptiveColors.pixels;
        } else if(s.fixedTemperature && ready && displayTemperatures!=null) {
            temperatureColors=TemperatureColourMap.render(displayTemperatures,s.temperatureProfile);
            if(temperatureColors.mapped) { pixels=temperatureColors.pixels; renderer.reset(); }
            else {
                scaleReason="当前画面不在可验证的固定温标信号范围内";
                pixels=renderer.renderFrame(raw,displayY16,ThermalPalette.WHITE_HOT,s.detail,now,false,50,50);
            }
        } else pixels=renderer.renderFrame(raw,displayY16,s.fixedTemperature?ThermalPalette.WHITE_HOT:s.palette,s.detail,now,
                !s.fixedTemperature && s.windowLocked,s.fixedTemperature?50:s.brightness,s.fixedTemperature?50:s.contrast);
        String diagnostic=snapshot(now,header,p,x,y,corrected,y16Point,centerY16,avg,signal,probeStep,reading,reason,s,checked,measurements,automatic,sceneHealth,measurementReason,
                temperatureColors,scaleReason,adaptiveColors);
        return new Frame(pixels,temp,reason,now,x,y,corrected,diagnostic,s.autoRegion,checked,s,measurements,wallTime,automatic,temperatureColors,adaptiveColors);
    }
    private void updateIndependentReference(short[] raw) {
        try {
            short[] gain=calibration.kFor(kIndex);
            if(independentImage==null) independentImage=new IndependentImageCore(raw,gain);
            else independentImage.setCalibration(raw,gain);
            // Image validation commits first. Rejected B cannot replace the
            // validated backup or confirm usable reference/full-NUC metadata.
            independentReference=raw.clone();
            independentFailure=null;
        } catch(IllegalArgumentException e) {
            independentFailure=e.getMessage(); reference.beginCycle();
        }
    }
    private static String independentError(String reason) { return "独立算法："+reason; }
    private static String domainReason(IndependentTemperatureCore.Evaluator evaluator,int relative,int step) {
        if(relative<Short.MIN_VALUE || relative>Short.MAX_VALUE) return independentError("差分信号超出范围");
        int status=evaluator.evaluate((short)relative).status;
        if(relative-step>=Short.MIN_VALUE) status|=evaluator.evaluate((short)(relative-step)).status;
        if(relative+step<=Short.MAX_VALUE) status|=evaluator.evaluate((short)(relative+step)).status;
        return independentError((status & IndependentTemperatureCore.SIGNAL_WRAP)!=0?"差分校正超出信号范围":
                (status & IndependentTemperatureCore.OUTSIDE_FPA)!=0?"内部温度超出 FPA 校准范围":
                (status & IndependentTemperatureCore.OUTSIDE_CURVE)!=0?"目标或相邻信号超出校准曲线范围":"温度正算结果无效");
    }
    private String snapshot(long now,short[] header,SensorCalibrationState p,int x,int y,boolean corrected,
                            short selected,short center,short avg,int signal,int probeStep,Cb360PointTemperature.Result reading,String reason,
                            Settings s,MeasurementQuality.Snapshot checked,ThermalTools.Summary measurements,
                            AutoCapturePolicy.Snapshot automatic,SceneMeasurementHealth.Report sceneHealth,String measurementReason,
                            TemperatureColourMap.Result temperatureColors,String scaleReason,AdaptiveRainbow.Result adaptiveColors) {
        try {
            JSONObject result=new JSONObject();
            result.put("elapsed_ms",now); result.put("firmware",header[1]&65535);
            result.put("processing_ms",SystemClock.elapsedRealtime()-now); result.put("algorithm","independent");
            result.put("temperature_native_calls",0); result.put("temperature_display_native_calls",0);
            result.put("independent_image_available",independentImage!=null && independentFailure==null && imageFrameFailure==null);
            result.put("independent_image_corrected",corrected); result.put("raw_fallback",!corrected);
            String imageReason=imageFrameFailure!=null?imageFrameFailure:independentFailure;
            result.put("independent_image_reason",imageReason==null?JSONObject.NULL:imageReason);
            result.put("independent_temperature_available",independentTemperature!=null && independentTemperatureFailure==null);
            result.put("independent_temperature_reason",independentTemperatureFailure==null?JSONObject.NULL:independentTemperatureFailure);
            result.put("active_k_index",activeIndex); result.put("requested_k_index",requiredIndex); result.put("local_k_index",kIndex);
            result.put("shutter_closed",shutterClosed); result.put("reference_valid",p!=null && reference.valid(p,now));
            result.put("x",x); result.put("y",y); result.put("corrected",corrected);
            result.put("selected_y16",corrected?center:JSONObject.NULL);
            result.put("measurement_y16",corrected?selected:JSONObject.NULL);
            result.put("measurement_mode",s.tool.name());
            result.put("region_radius_pixels",s.tool==ThermalTool.SURROUND?8:0);
            result.put("measurements",measurementSnapshot(measurements));
            result.put("measurement_generation",s.generation);
            result.put("observation_only",s.observationOnly); result.put("distance_manually_declared_beyond_range",s.distanceDeclaredBeyondRange);
            JSONObject auto=new JSONObject(); auto.put("mode",automatic.mode.name()); auto.put("message",automatic.message);
            auto.put("scene_correction_attempts",automatic.attempts); auto.put("scene_correction_requested",automatic.requestCorrection);
            auto.put("scene_correction_reason",automatic.correctionReason==null?JSONObject.NULL:automatic.correctionReason);
            result.put("automatic_capture",auto);
            if(sceneHealth!=null) {
                JSONObject health=new JSONObject(); health.put("probes",sceneHealth.probes); health.put("valid",sceneHealth.valid);
                health.put("out_of_range",sceneHealth.outOfRange); health.put("recoverable_faults",sceneHealth.recoverableFaults);
                result.put("scene_measurement_health",health);
            }
            result.put("display_rotation_degrees",s.rotation);
            result.put("display_source",corrected?"corrected_y16":"raw_preview");
            boolean fixedMapped=temperatureColors!=null && temperatureColors.mapped;
            result.put("display_palette",adaptiveColors!=null?"RAINBOW_AUTO":fixedMapped?"FIXED_"+temperatureColors.profile.name():s.fixedTemperature?ThermalPalette.WHITE_HOT.name():s.palette.name());
            result.put("requested_display_palette",s.palette.name()); result.put("detail_contrast",!fixedMapped && s.detail);
            result.put("adaptive_rainbow_requested",s.adaptiveRainbow);
            result.put("display_stabilization",s.stabilize);
            result.put("adaptive_rainbow_mode",adaptiveColors==null?JSONObject.NULL:adaptiveColors.mode.name());
            result.put("adaptive_rainbow_guided_pixels",adaptiveColors==null?0:adaptiveColors.guidedPixels);
            result.put("adaptive_rainbow_unknown_pixels",adaptiveColors==null?0:adaptiveColors.unknownPixels);
            result.put("adaptive_rainbow_status",adaptiveColors==null?JSONObject.NULL:adaptiveColors.status);
            result.put("adaptive_rainbow_legend",adaptiveColors==null?JSONObject.NULL:"relative signal; no fixed Celsius thresholds");
            result.put("adaptive_rainbow_temperature_approximate",false);
            result.put("fixed_temperature_scale_requested",s.fixedTemperature);
            result.put("requested_temperature_profile",s.temperatureProfile.name());
            result.put("display_temperature_profile",fixedMapped?temperatureColors.profile.name():JSONObject.NULL);
            result.put("fixed_temperature_scale_ready",temperatureColors!=null && temperatureColors.mapped);
            result.put("temperature_scale_reason",scaleReason==null?JSONObject.NULL:scaleReason);
            result.put("temperature_scale_approximate",false);
            result.put("temperature_map_source","independent_forward");
            result.put("temperature_model_accuracy","sensor-state estimate; absolute accuracy unverified");
            result.put("temperature_scale_display_knots_c",JSONObject.NULL);
            result.put("temperature_scale_method","exact independent forward; not a hardware range declaration");
            result.put("temperature_scale_valid_pixels",temperatureColors==null?0:temperatureColors.validPixels);
            result.put("temperature_scale_low_pixels",temperatureColors==null?0:temperatureColors.lowPixels);
            result.put("temperature_scale_over_pixels",temperatureColors==null?0:temperatureColors.overPixels);
            result.put("temperature_scale_unknown_pixels",temperatureColors==null?10800:temperatureColors.unknownPixels);
            boolean relativeDisplay=s.adaptiveRainbow || !s.fixedTemperature;
            result.put("display_window_locked",relativeDisplay && s.windowLocked);
            result.put("requested_display_window_locked",s.windowLocked);
            result.put("display_brightness",relativeDisplay?s.brightness:50); result.put("display_contrast",relativeDisplay?s.contrast:50);
            result.put("display_signal_low",relativeDisplay?number(renderer.windowLow()):JSONObject.NULL);
            result.put("display_signal_high",relativeDisplay?number(renderer.windowHigh()):JSONObject.NULL);
            result.put("display_noise_sigma",fixedMapped?JSONObject.NULL:number(renderer.noiseSigma()));
            result.put("display_detail_weight",fixedMapped?0:number(renderer.detailWeight()));
            result.put("display_history_used",renderer.historyUsed());
            result.put("avg_b",corrected?avg:JSONObject.NULL); result.put("relative_signal",corrected?signal:JSONObject.NULL);
            result.put("probe_step",probeStep);
            result.put("native_surface_c",number(reading==null?Float.NaN:reading.nativeValue));
            result.put("native_below_c",number(reading==null?Float.NaN:reading.below));
            result.put("native_above_c",number(reading==null?Float.NaN:reading.above));
            result.put("reason",reason==null?JSONObject.NULL:reason);
            result.put("measurement_reason",measurementReason==null?JSONObject.NULL:measurementReason);
            JSONObject stability=new JSONObject(); stability.put("state",checked.state.name());
            stability.put("samples",checked.samples); stability.put("continuous_ms",checked.continuousMs);
            stability.put("mean_c",number(checked.mean)); stability.put("min_c",number(checked.min)); stability.put("max_c",number(checked.max));
            stability.put("standard_deviation_c",number(checked.standardDeviation)); stability.put("range_c",number(checked.range));
            stability.put("slope_c_per_second",number(checked.slopeCPerSecond));
            stability.put("stable_slope_limit_c_per_second",MeasurementQuality.STABLE_SLOPE_C_PER_SECOND);
            stability.put("stability_threshold_c",MeasurementQuality.STABLE_RANGE); stability.put("accuracy",checked.accuracy);
            stability.put("reference_temperature_c",JSONObject.NULL); result.put("quality_check",stability);
            result.put("module",fields(p)); result.put("host",fields(host));
            return result.toString(2);
        } catch(JSONException | IllegalAccessException e) { log.add("测温诊断快照失败："+e); return "{}"; }
    }
    private static Object number(float value) { return Float.isNaN(value) || Float.isInfinite(value)?JSONObject.NULL:value; }
    private static Object sampleSnapshot(ThermalTools.Sample sample) throws JSONException {
        if(sample==null) return JSONObject.NULL;
        JSONObject result=new JSONObject(); result.put("x",sample.x); result.put("y",sample.y);
        result.put("surface_c",number(sample.value)); result.put("reason",sample.reason==null?JSONObject.NULL:sample.reason);
        result.put("problem",sample.problem.name());
        return result;
    }
    private static Object measurementSnapshot(ThermalTools.Summary summary) throws JSONException {
        if(summary==null) return JSONObject.NULL;
        JSONObject result=new JSONObject(); result.put("primary_c",number(summary.primaryValue));
        result.put("primary_problem",summary.primaryProblem.name());
        result.put("center",sampleSnapshot(summary.center)); result.put("selected",sampleSnapshot(summary.selected));
        result.put("highest",sampleSnapshot(summary.hot)); result.put("lowest",sampleSnapshot(summary.cold));
        JSONArray surround=new JSONArray(); for(ThermalTools.Sample sample:summary.surrounding) surround.put(sampleSnapshot(sample));
        JSONArray region=new JSONArray(); for(ThermalTools.Sample sample:summary.regionSamples) region.put(sampleSnapshot(sample));
        result.put("surround_samples",surround); result.put("region_samples",region);
        result.put("surround_mean_c",number(summary.surroundMean)); result.put("surround_valid",summary.surroundValid);
        result.put("region_sample_mean_c",number(summary.regionMean)); result.put("region_sample_valid",summary.regionValid);
        JSONArray bounds=new JSONArray(); bounds.put(summary.region.left); bounds.put(summary.region.top); bounds.put(summary.region.right); bounds.put(summary.region.bottom);
        result.put("region_inclusive_bounds",bounds);
        if(summary.face!=null) {
            FaceRegionMeasurement.Result face=summary.face; JSONObject details=new JSONObject();
            details.put("status",face.status.name()); details.put("pixels",face.area); details.put("valid_pixels",face.validCount);
            details.put("mean_surface_c",number(face.mean));
            details.put("signal_conversions",face.conversions); details.put("semantic_face_recognition",false);
            details.put("complete",face.complete); details.put("cool_pixels",face.coolCount); details.put("high_pixels",face.highCount); details.put("invalid_pixels",face.invalidCount);
            details.put("selection","user_rectangle");
            details.put("reason",face.reason==null?JSONObject.NULL:face.reason); result.put("face_thermal_region",details);
        }
        return result;
    }
    private static Object fields(Object value) throws IllegalAccessException,JSONException {
        if(value==null) return JSONObject.NULL;
        JSONObject result=new JSONObject();
        for(Field field:value.getClass().getFields()) {
            Object v=field.get(value);
            if(v instanceof Float) v=number((Float)v);
            else if(v instanceof Character) v=(int)(Character)v;
            else if(v instanceof float[]) { JSONArray a=new JSONArray(); for(float f:(float[])v) a.put(number(f)); v=a; }
            result.put(field.getName(),v);
        }
        return result;
    }
    @Override public void close() {
        disabled=true; parametersValid=false; requiredIndex=-1;
        independentImage=null; independentTemperature=null; independentReference=null; latestParameters=null;
        reference.beginCycle(); renderer.reset(); quality.restart(); automation.reset();
        lastMeasurement=null; imageFrameFailure=null; displayReady=false;
    }
}
