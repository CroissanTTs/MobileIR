package com.zane.cb360;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.usb.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Inspection UI over the existing bounded CB360 acquisition and native measurement session. */
public final class MainActivity extends Activity {
    private static final String PERMISSION="com.zane.cb360.USB_PERMISSION";
    private static final int CAMERA_PERMISSION_REQUEST=20;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private DiagnosticLog log;
    private UsbManager manager;
    private UsbSession session;
    private UsbDevice pendingDevice,requestedDevice,queuedUsbLaunch;
    private String requestedToken;
    private int permissionSerial;
    private boolean resumed,exporting,photoBusy,manualDisconnected;
    private int deniedDeviceId=-1,autoAttemptedDeviceId=-1;
    private long earliestFrameAt;
    private String clearedMessage;
    private ThermalView preview;
    private ThermalSurface thermalSurface;
    private TextView panelTitle;
    private View panelFooter;
    private int imageTab;
    private AutoCalibrationLevel autoCalibrationLevel=AutoCalibrationLevel.DEFAULT;
    private LinearLayout root,workspace,actions;
    private ThermalHeader thermalHeader;
    private ScrollView actionScroll,headerHost;
    private FrameLayout portraitActions;
    private FrameLayout actionHost;
    private int safeLeft,safeTop,safeRight,safeBottom;
    private TextView accuracy,colorMeaning;
    private ThermalViewport camera;
    private Dialog panel;
    private Dialog alignmentDialog;
    private CameraControls cameraControls;
    private CameraLens cameraLens=CameraLens.BACK;
    private ThermalFacing thermalFacing=ThermalFacing.OUTWARD;
    private InspectionScene inspectionScene=InspectionScene.OBJECT;
    private float objectDistance=1f;
    private LinearLayout panelRoot;
    private ScrollView panelScroll;
    
    private int panelTab=-1;
    private boolean measurementDetailsExpanded,advancedMeasurementExpanded;
    private View measurementDetailsAnchor;
    private TextView detailReason;
    private TextView status,temperature,reason,settingsLabel,mode,quality,centerValue,surroundValue,regionValue,hotValue,coldValue,spreadValue,faceValue;
    private Button connect,orientationLock,fullCalibration,cameraEntry;
    private CameraButton calibrate,freeze,photo,paletteAction;
    private final View[] toolRows=new View[ThermalTool.values().length];
    private final TextView[] toolSelections=new TextView[ThermalTool.values().length];
    private boolean autoDirection=true,showExtremumValues=true;
    private int mountingRotation=90,lastDisplayRotation=-1,layoutOrientation=-1,layoutWidth=-1,layoutDisplayRotation=-1;
    private SharedPreferences preferences;
    private AppLanguage language=AppLanguage.CHINESE;
    private boolean languageChanging;
    private String connectionMessage="USB · 插入设备自动连接";
    private ExpandedPreview expanded;
    private ThermalProcessor.Frame shown,frozen;
    private Bitmap pendingPhoto;
    private ThermalProcessor.Settings settings=new ThermalProcessor.Settings(1f);
    private int point=45*120+60;
    private FusionSettings fusionSettings=new FusionSettings();
    private FusionSettings.Mode lastRgbMode=FusionSettings.Mode.BLEND;
    private FusionControls fusionControls;
    private RgbCameraController rgbCamera;
    private FusionMath.Rgb latestRgb;
    private FusionImage shownFusion,frozenFusion;
    private boolean rgbStarted,rgbAttempted,cameraPermissionPending;
    private long lastFusionDrawAt,lastRgbPreviewAt;
    private String cameraStatus="纯热像模式，手机摄像头未开启";
    private final BroadcastReceiver permissionReceiver=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            if(!PERMISSION.equals(intent.getAction())) return;
            if(requestedToken==null || !requestedToken.equals(intent.getStringExtra("usb-request-token"))) return;
            UsbDevice requested=requestedDevice; requestedDevice=null; requestedToken=null;
            // Immutable callbacks may omit USB fill-in extras; verify permission with UsbManager.
            if(requested!=null && attached(requested) && manager.hasPermission(requested) && !manualDisconnected) {
                deniedDeviceId=-1; pendingDevice=requested; if(resumed) startPending();
            } else {
                if(requested!=null) deniedDeviceId=requested.getDeviceId();
                setConnectionStatus("USB 未授权 · 在设置中连接重试"); log.add("USB 授权未通过，不重复自动请求");
            }
            updateConnectionControls();
        }
    };
    private final BroadcastReceiver usbReceiver=new BroadcastReceiver() {
        @Override public void onReceive(Context context,Intent intent) {
            UsbDevice device=intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if(!supported(device)) return;
            if(UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
                manualDisconnected=false; deniedDeviceId=-1; autoAttemptedDeviceId=-1;
                log.add("CB360 已插入，自动连接"); if(resumed) requestConnect(false);
            } else if(UsbManager.ACTION_USB_DEVICE_DETACHED.equals(intent.getAction())) {
                if(queuedUsbLaunch!=null && sameDevice(queuedUsbLaunch,device)) queuedUsbLaunch=null;
                if(requestedDevice!=null && requestedDevice.getDeviceId()==device.getDeviceId()) { requestedDevice=null; requestedToken=null; }
                if(pendingDevice!=null && pendingDevice.getDeviceId()==device.getDeviceId()) pendingDevice=null;
                if(session!=null && session.device.getDeviceId()==device.getDeviceId()) stopSession(false);
                deniedDeviceId=-1; autoAttemptedDeviceId=-1; clearFrame("设备已拔出"); setConnectionStatus("USB · 设备已拔出");
                updateConnectionControls(); log.add("收到 CB360 拔出通知");
            }
        }
    };
    private final Runnable refresh=new Runnable() {
        @Override public void run() {
            syncDisplayOrientation();
            consumeUsbLaunch();
            if(session!=null) {
                String connection=session.frameCount>0?"USB 已连接 · "+(frozen==null?"实时采集":"后台采集"):"USB · "+session.status;
                if(!UiStrings.text(MainActivity.this,connection).contentEquals(status.getText())) setConnectionStatus(connection);
                if(session.finished) {
                    String finalStatus=session.status; session=null; clearFrame(finalStatus);
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    updateConnectionControls(); startPending();
                } else if(!session.isRunning()) { refreshWaiting("正在停止采集"); }
                else if(frozen==null) {
                    ThermalProcessor.Frame frame=session.frame;
                    if(currentFrame(frame)) {
                        if(frame!=shown || (shownFusion!=null && shownFusion.rgbUsed && SystemClock.elapsedRealtime()-shownFusion.rgbTime>FusionMath.MAX_RGB_AGE_MS)) renderFrame(frame);
                    }
                    else refreshWaiting(frame==null?session.status:!frame.matchesAppearance(settings)?settings.fixedTemperature?"等待"+settings.temperatureProfile.label+"新配色":"正在更新相对图像显示":"等待新的有效热成像");
                }
            } else startPending();
            refreshRgbPreview();
            if(resumed) preview.postOnAnimation(this);
        }
    };
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved); manager=(UsbManager)getSystemService(USB_SERVICE);
        preferences=getSharedPreferences("cb360-settings",MODE_PRIVATE);
        language=AppLanguage.fromPreference(preferences.getString(UiStrings.LANGUAGE_PREFERENCE,null));
        autoDirection=preferences.getBoolean("auto-direction",true);
        if(saved!=null) {
            manualDisconnected=saved.getBoolean("manual-disconnected",false);
            deniedDeviceId=saved.getInt("denied-device-id",-1);
            requestedDevice=saved.getParcelable("requested-device");
            requestedToken=saved.getString("requested-token");
            permissionSerial=saved.getInt("permission-serial",0);
            pendingDevice=saved.getParcelable("pending-device");
            queuedUsbLaunch=saved.getParcelable("queued-usb-launch");
        }
        showExtremumValues=preferences.getBoolean("show-extremum-values",true);
        thermalFacing=ThermalFacing.fromPreference(preferences.getString("thermal-facing",null));
        try { autoCalibrationLevel=AutoCalibrationLevel.valueOf(preferences.getString("auto-calibration-level","DEFAULT")); } catch(IllegalArgumentException e) { autoCalibrationLevel=AutoCalibrationLevel.DEFAULT; }
        try { cameraLens=CameraLens.valueOf(preferences.getString("camera-lens",CameraLens.BACK.name())); } catch(IllegalArgumentException e) { cameraLens=CameraLens.BACK; }
        float distance=preferences.getFloat("distance",1f); if(distance!=.5f && distance!=1f) distance=1f;
        TemperatureProfile legacyProfile="HUMAN_SURFACE".equals(preferences.getString("temperature-profile","OBJECT"))?TemperatureProfile.HUMAN_SURFACE:TemperatureProfile.OBJECT;
        String savedScene=preferences.getString("inspection-scene",null);
        inspectionScene=InspectionScene.restore(savedScene,legacyProfile,thermalFacing);
        objectDistance=preferences.getFloat("object-distance",legacyProfile==TemperatureProfile.OBJECT?distance:1f);
        if(objectDistance!=.5f && objectDistance!=1f)objectDistance=1f;
        distance=inspectionScene==InspectionScene.OBJECT?objectDistance:inspectionScene.name().equals(savedScene)?distance:.5f;
        thermalFacing=inspectionScene.facing;cameraLens=inspectionScene.lens;
        mountingRotation=preferences.getInt("rotation",90); if(mountingRotation!=0 && mountingRotation!=90 && mountingRotation!=180 && mountingRotation!=270) mountingRotation=90;
        point=Math.max(0,Math.min(10799,preferences.getInt("point",45*120+60)));
        ThermalTool tool;
        try { tool=ThermalTool.valueOf(preferences.getString("tool",ThermalTool.CENTER.name())); } catch(IllegalArgumentException e) { tool=ThermalTool.CENTER; }
        point=MeasurementChoices.restorePoint(tool,point);
        tool=MeasurementChoices.restoreTool(tool);
        MeasurementRegion region;
        try { region=new MeasurementRegion(preferences.getInt("roi-left",30),preferences.getInt("roi-top",22),preferences.getInt("roi-right",89),preferences.getInt("roi-bottom",67)); }
        catch(IllegalArgumentException e) { region=MeasurementRegion.DEFAULT; }
        MeasurementRegion faceRegion;
        try { faceRegion=new MeasurementRegion(preferences.getInt("face-left",38),preferences.getInt("face-top",29),preferences.getInt("face-right",81),preferences.getInt("face-bottom",60)); }
        catch(IllegalArgumentException e) { faceRegion=MeasurementRegion.FACE_DEFAULT; }
        settings=new ThermalProcessor.Settings(distance,true,PhoneOrientation.thermalRotation(mountingRotation,getWindowManager().getDefaultDisplay().getRotation(),thermalFacing),point,0)
                .withTool(tool,point,region,0).withFaceRegion(faceRegion,0).withAppearance(ThermalPalette.RAINBOW,preferences.getBoolean("detail-contrast",true))
                .withObservation(false,false,0).withDisplayControls(50,50).withWindowLock(false)
                .withTemperatureScale(false).withTemperatureProfile(inspectionScene.profile).withAdaptiveRainbow(true)
                .withStabilization(preferences.getBoolean("stabilization",true)).withComparison(false);
        if(settings.temperatureProfile==TemperatureProfile.HUMAN_SURFACE && legacyProfile==TemperatureProfile.HUMAN_SURFACE && preferences.contains("tool") && tool!=ThermalTool.FACE) settings=settings.withTool(tool,point,region,settings.generation);
        point=settings.point;
        try {
            fusionSettings=readCameraGeometry(cameraLens,FusionSettings.Mode.valueOf(preferences.getString("fusion-mode",FusionSettings.Mode.THERMAL.name())),preferences.getInt("fusion-mix",55));
        } catch(IllegalArgumentException e) { fusionSettings=new FusionSettings(); }
        fusionSettings=fusionSettings.withFacing(thermalFacing);
        try { lastRgbMode=FusionSettings.Mode.valueOf(preferences.getString("fusion-enabled-mode",FusionSettings.Mode.BLEND.name())); }
        catch(IllegalArgumentException e) { lastRgbMode=FusionSettings.Mode.BLEND; }
        if(lastRgbMode==FusionSettings.Mode.THERMAL) lastRgbMode=FusionSettings.Mode.BLEND;
        if(fusionSettings.mode!=FusionSettings.Mode.THERMAL) lastRgbMode=fusionSettings.mode;
        point=settings.point;
        saveSettings();
        log=new DiagnosticLog("CB360 "+BuildConfig.VERSION_NAME+" / "+Build.MANUFACTURER+" "+Build.MODEL+" / Android "+Build.VERSION.RELEASE+" / ABI "+android.text.TextUtils.join(",",Build.SUPPORTED_ABIS));
        rgbCamera=new RgbCameraController(this,new RgbCameraController.Listener() {
            @Override public void onFrame(RgbFrame frame) {
                if(!resumed || !rgbStarted || fusionSettings.mode==FusionSettings.Mode.THERMAL || frame.frontFacing!=(cameraLens==CameraLens.FRONT)) return;
                latestRgb=new FusionMath.Rgb(frame.width,frame.height,frame.pixels,frame.time,frame.sensorOrientation,frame.frontFacing,frame.timestampReliable);
                if(frozen==null && currentFrame(shown) && SystemClock.elapsedRealtime()-lastFusionDrawAt>=100) renderFrame(shown);
                else refreshRgbPreview();
            }
            @Override public void onStatus(String message) { updateCameraStatus(message); log.add("RGB："+message); }
            @Override public void onError(String message) {
                rgbStarted=false; latestRgb=null; updateCameraStatus(message); log.add("RGB："+message);
                if(frozen==null && currentFrame(shown)) renderFrame(shown);
                refreshRgbPreview();
            }
        });
        buildUi();
        if(manualDisconnected) setConnectionStatus("USB · 已手动断开");
        else if(requestedDevice!=null) setConnectionStatus("USB · 等待授权");
        updateConnectionControls();
        IntentFilter usbFilter=new IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED); usbFilter.addAction(UsbManager.ACTION_USB_DEVICE_DETACHED);
        if(Build.VERSION.SDK_INT>=33) {
            registerReceiver(permissionReceiver,new IntentFilter(PERMISSION),Context.RECEIVER_NOT_EXPORTED);
            registerReceiver(usbReceiver,usbFilter,Context.RECEIVER_EXPORTED);
        } else { registerReceiver(permissionReceiver,new IntentFilter(PERMISSION)); registerReceiver(usbReceiver,usbFilter); }
        setRequestedOrientation(autoDirection?ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR:ActivityInfo.SCREEN_ORIENTATION_LOCKED); syncDisplayOrientation(); enumerate(true);
        if(saved==null) handleUsbLaunch(getIntent());
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent); handleUsbLaunch(intent);
    }
    /** System chooser selection is explicit, but never substitutes for USB permission. */
    private void handleUsbLaunch(Intent intent) {
        if(intent==null || !UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) return;
        UsbDevice supplied;
        try { supplied=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra(UsbManager.EXTRA_DEVICE,UsbDevice.class):intent.getParcelableExtra(UsbManager.EXTRA_DEVICE); }
        catch(BadParcelableException | ClassCastException e) { log.add("忽略无效 USB 启动数据"); return; }
        UsbDevice live=liveDevice(supplied); if(live==null) return;
        manualDisconnected=false; deniedDeviceId=-1; autoAttemptedDeviceId=-1;
        if(pendingDevice!=null && !sameDevice(pendingDevice,live)) pendingDevice=null;
        if(requestedDevice!=null && (manager.hasPermission(live) || !sameDevice(requestedDevice,live))) { requestedDevice=null; requestedToken=null; }
        queuedUsbLaunch=live; log.add("从系统 USB 选择打开 Mobile IR"); consumeUsbLaunch();
    }
    private boolean sameDevice(UsbDevice a,UsbDevice b) {
        return supported(a) && supported(b) && a.getDeviceId()==b.getDeviceId()
                && a.getDeviceName()!=null && a.getDeviceName().equals(b.getDeviceName());
    }
    private UsbDevice liveDevice(UsbDevice supplied) {
        if(!supported(supplied)) return null;
        for(UsbDevice live:manager.getDeviceList().values()) if(sameDevice(live,supplied)) return live;
        return null;
    }
    private void consumeUsbLaunch() {
        if(languageChanging || queuedUsbLaunch==null || !resumed || exporting) return;
        UsbDevice live=liveDevice(queuedUsbLaunch); queuedUsbLaunch=null; if(live==null) return;
        if(session!=null && session.isRunning()) {
            if(sameDevice(session.device,live)) return;
            stopSession(false);
        }
        connectDevice(live,true);
    }
    private void buildUi() {
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(8),dp(4),dp(8),dp(4)); root.setBackgroundColor(UiTheme.BACKGROUND);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->updateLandscapeRails());
        thermalHeader=new ThermalHeader(this,this::openMeasurementDetails,this::configureScene,this::openSettings);
        headerHost=new ScrollView(this); headerHost.setVerticalScrollBarEnabled(false); headerHost.addView(thermalHeader,new FrameLayout.LayoutParams(-1,-2)); root.addView(headerHost,new LinearLayout.LayoutParams(-1,-2));
        status=text("USB · 插入设备自动连接",11,UiTheme.MUTED); status.setMaxLines(2);
        temperature=text("—",30,UiTheme.TEXT); mode=text("等待设备",13,UiTheme.MUTED);
        reason=text("将热成像设备连接至手机 USB-C 接口，并允许应用访问设备",12,UiTheme.MUTED); quality=text("",10,0xff65ddd4);
        workspace=new LinearLayout(this); workspace.setOrientation(LinearLayout.VERTICAL); root.addView(workspace,new LinearLayout.LayoutParams(-1,0,1));
        camera=new ThermalViewport(this); workspace.addView(camera,new LinearLayout.LayoutParams(-1,0,1));
        preview=new ThermalView(this); preview.setThermalRotation(settings.rotation); preview.setTool(settings.tool); preview.setExtremumValues(showExtremumValues); preview.listener=this::selectPoint; preview.regionListener=this::selectRegion;
        thermalSurface=new ThermalSurface(this,preview);
        camera.addView(thermalSurface,new FrameLayout.LayoutParams(-1,-1));
        colorMeaning=text("",10,0xffc0d1dd);
        actions=new LinearLayout(this); actions.setGravity(Gravity.CENTER);
        paletteAction=new CameraButton(this,CameraButton.Icon.PALETTE,"","图像与摄像头设置，叠加已关"); CameraButton measurement=new CameraButton(this,CameraButton.Icon.POINT,"","选择测量工具和查看详情");
        photo=new CameraButton(this,CameraButton.Icon.PHOTO,"","拍照保存当前热成像"); calibrate=new CameraButton(this,CameraButton.Icon.NUC,"","执行快门校正"); freeze=new CameraButton(this,CameraButton.Icon.FREEZE,"","定格当前热成像");
        freeze.setPrimaryAction(true);
        photo.setFloating(true); FrameLayout.LayoutParams photoParams=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.LEFT|Gravity.BOTTOM); photoParams.leftMargin=dp(8); photoParams.bottomMargin=dp(8); camera.addView(photo,photoParams);
        calibrate.setFloating(true); FrameLayout.LayoutParams calibrationParams=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.RIGHT|Gravity.BOTTOM); calibrationParams.rightMargin=dp(8); calibrationParams.bottomMargin=dp(8); camera.addView(calibrate,calibrationParams);
        camera.setFloatingActions(preview,photo,calibrate);
        actions.addView(measurement,new LinearLayout.LayoutParams(0,dp(72),1)); actions.addView(freeze,new LinearLayout.LayoutParams(0,dp(72),1)); actions.addView(paletteAction,new LinearLayout.LayoutParams(0,dp(72),1));
        actionHost=new FrameLayout(this); portraitActions=new FrameLayout(this); actionHost.addView(portraitActions,new FrameLayout.LayoutParams(-1,-1));
        actionScroll=new ScrollView(this); actionScroll.setFillViewport(true); actionScroll.setVerticalScrollBarEnabled(false); actionHost.addView(actionScroll,new FrameLayout.LayoutParams(-1,-1)); workspace.addView(actionHost,new LinearLayout.LayoutParams(-1,dp(72)));
        paletteAction.setOnClickListener(v->configureAppearance()); measurement.setOnClickListener(v->openMeasurements()); calibrate.setOnClickListener(v->calibrate()); freeze.setOnClickListener(v->toggleFreeze()); photo.setOnClickListener(v->savePhoto());
        accuracy=text("表面温度 · 绝对精度未核验",12,0xff8196a9);
        faceValue=text("拖动方框对准正脸",14,UiTheme.TEXT); centerValue=text("— ℃",16,0xffe0edf5); surroundValue=text("— ℃",16,0xffe0edf5); regionValue=text("选择区域工具",16,0xffe0edf5); hotValue=text("— ℃",16,0xffff968b); coldValue=text("— ℃",16,0xff7fc7ff); spreadValue=text("— ℃",16,0xff65ddd4); settingsLabel=text("",13,UiTheme.MUTED);
        updateBodyLayout(); updateSettingsLabel(); updateRgbControls(); updateConnectionControls(); clearFrame("将热成像设备连接至手机 USB-C 接口，并允许应用访问设备"); setContentView(root);
        if(Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            safeLeft=bars.left; safeTop=bars.top; safeRight=bars.right; safeBottom=bars.bottom;
            updateRootPadding(); updateLandscapeRails(); return insets;
        }); else getWindow().getDecorView().setSystemUiVisibility(0);
        root.requestApplyInsets();
    }
    private void updateBodyLayout() {
        resizePanel(); int orientation=getResources().getConfiguration().orientation,width=getResources().getDisplayMetrics().widthPixels;
        int displayRotation=getWindowManager().getDefaultDisplay().getRotation();
        if(orientation==layoutOrientation && width==layoutWidth && displayRotation==layoutDisplayRotation) return;
        layoutOrientation=orientation; layoutWidth=width; layoutDisplayRotation=displayRotation;
        boolean landscape=orientation==Configuration.ORIENTATION_LANDSCAPE,sideRail=landscape || width<dp(256);
        updateRootPadding();
        thermalHeader.setSideRail(landscape); headerHost.setFillViewport(landscape);
        root.setOrientation(landscape?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        headerHost.setLayoutParams(landscape?new LinearLayout.LayoutParams(dp(112),-1):new LinearLayout.LayoutParams(-1,-2));
        workspace.setLayoutParams(landscape?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        // Keep the original top/bottom bars on the same handset ends in either landscape direction.
        root.bringChildToFront(landscape && displayRotation==Surface.ROTATION_270?headerHost:workspace);
        workspace.bringChildToFront(landscape && displayRotation==Surface.ROTATION_270?camera:actionHost);
        workspace.setOrientation(sideRail?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        camera.setLayoutParams(sideRail?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        actionHost.setLayoutParams(sideRail?new LinearLayout.LayoutParams(dp(landscape?56:64),-1):new LinearLayout.LayoutParams(-1,dp(72))); actions.setOrientation(sideRail?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        for(int i=0;i<actions.getChildCount();i++) { View action=actions.getChildAt(i); action.setLayoutParams(sideRail?new LinearLayout.LayoutParams(-1,dp(landscape?56:64)):new LinearLayout.LayoutParams(0,dp(72),1)); }
        ViewGroup actionTarget=sideRail?actionScroll:portraitActions;
        if(actions.getParent()!=actionTarget) { if(actions.getParent() instanceof ViewGroup) ((ViewGroup)actions.getParent()).removeView(actions); actionTarget.addView(actions,sideRail?new FrameLayout.LayoutParams(-1,-2):new FrameLayout.LayoutParams(-1,-1)); }
        actionScroll.setVisibility(sideRail?View.VISIBLE:View.GONE); portraitActions.setVisibility(sideRail?View.GONE:View.VISIBLE);
        preview.setCompact(sideRail); updateSummary(); updateSceneButton();
        if(shown!=null) renderFrame(shown); if(fusionControls!=null) fusionControls.resize();
        updateLandscapeRails();
    }
    private void updateRootPadding() {
        boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        int horizontal=landscape?0:dp(8),vertical=landscape?0:dp(4);
        root.setPadding(horizontal+safeLeft,vertical+safeTop,horizontal+safeRight,vertical+safeBottom);
    }
    private void updateLandscapeRails() {
        if(preview==null || headerHost==null || getResources().getConfiguration().orientation!=Configuration.ORIENTATION_LANDSCAPE) return;
        int width=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight(),height=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        if(width<=0 || height<=0) return;
        int readingWidth=Math.max(dp(88),Math.min(dp(112),width-preview.widthToFillHeight(height)-dp(56)));
        ViewGroup.LayoutParams params=headerHost.getLayoutParams();
        if(params.width!=readingWidth) { params.width=readingWidth; headerHost.setLayoutParams(params); }
    }
    private void updateSummary() {
        if(thermalHeader==null) return;
        ThermalTools.Summary values=shown==null?null:shown.measurements; boolean numeric=shown!=null && shown.canShowMeasurements();
        thermalHeader.setAverageLabel(values!=null && values.face!=null?"人脸方框有效像素均温":"周边有效点均温");
        thermalHeader.setReadings(values!=null?TemperatureReadout.summaryAverage(values,numeric):"—",values!=null?TemperatureReadout.format(values.hot,numeric):"—",values!=null?TemperatureReadout.format(values.cold,numeric):"—");
    }
    private void showPanel(int tab,LinearLayout content) {
        if(panel!=null && !panel.isShowing()) { panel=null; panelRoot=null; panelScroll=null; panelFooter=null; panelTab=-1; }
        int scrollY=panelTab==tab && panelScroll!=null?panelScroll.getScrollY():0;
        if(panel==null) {
            Dialog dialog=new Dialog(this); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE); panel=dialog;
            panelRoot=new LinearLayout(this); panelRoot.setOrientation(LinearLayout.VERTICAL); panelRoot.setPadding(dp(14),dp(8),dp(14),dp(12)); panelRoot.setBackground(background(UiTheme.PANEL,20));
            LinearLayout heading=new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL);
            panelTitle=text("",20,UiTheme.TEXT); panelTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD); heading.addView(panelTitle,new LinearLayout.LayoutParams(0,dp(52),1));
            CameraButton close=new CameraButton(this,CameraButton.Icon.CLOSE,"","关闭面板"); heading.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48))); close.setOnClickListener(v->dialog.dismiss()); panelRoot.addView(heading);
            panelScroll=new ScrollView(this); panelScroll.setFillViewport(false); panelRoot.addView(panelScroll,new LinearLayout.LayoutParams(-1,0,1));
            dialog.setContentView(panelRoot);
            if(Build.VERSION.SDK_INT>=30) panelRoot.setOnApplyWindowInsetsListener((v,insets)->{ android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()); v.setPadding(dp(14)+bars.left,dp(8)+bars.top,dp(14)+bars.right,dp(12)+bars.bottom); return insets; });
            dialog.setOnDismissListener(unused->{ if(panel==dialog) { thermalHeader.setCompact(false); if(expanded!=null) expanded.setPanelOpen(false); detachPanelValues(); panel=null; panelRoot=null; panelScroll=null; panelFooter=null; panelTab=-1; cameraControls=null; detailReason=null; measurementDetailsAnchor=null; connect=null; fullCalibration=null; orientationLock=null; cameraEntry=null; for(int i=0;i<toolRows.length;i++) { toolRows[i]=null; toolSelections[i]=null; } } });
            dialog.show(); dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); WindowManager.LayoutParams attributes=dialog.getWindow().getAttributes(); attributes.dimAmount=.32f; dialog.getWindow().setAttributes(attributes);
        }
        thermalHeader.setCompact(true); if(expanded!=null) expanded.setPanelOpen(true);
        panelTab=tab;
        if(panelFooter!=null) { panelRoot.removeView(panelFooter); panelFooter=null; }
        panelTitle.setText(UiStrings.text(MainActivity.this,tab==0?"测量":tab==1?"图像":"设备"));
        ScrollView scroll=panelScroll; scroll.removeAllViews(); scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        scroll.post(()->{ if(panelScroll==scroll && panelTab==tab && scroll.getChildAt(0)==content) scroll.scrollTo(0,scrollY); }); resizePanel();
    }
    private void dismissPanel() { if(panel!=null) panel.dismiss(); }
    private void resizePanel() {
        if(panel==null) return; boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        if(panelTab==1 && imageTab==1 && cameraControls!=null) {
            // Short landscape sheets need their full scroll height for the shared scene row.
            if(getResources().getConfiguration().screenHeightDp>=320) {
                if(panelFooter==null) { panelFooter=cameraControls.takeAlignmentFooter(); panelRoot.addView(panelFooter,new LinearLayout.LayoutParams(-1,-2)); }
            } else {
                if(panelFooter!=null) { panelRoot.removeView(panelFooter); panelFooter=null; }
                cameraControls.scrollAlignmentFooter();
            }
        }
        panel.getWindow().setGravity(landscape?Gravity.END:Gravity.BOTTOM);
        panel.getWindow().setLayout(landscape?Math.min(dp(340),Math.round(getResources().getDisplayMetrics().widthPixels*.56f)):WindowManager.LayoutParams.MATCH_PARENT,landscape?WindowManager.LayoutParams.MATCH_PARENT:Math.round(getResources().getDisplayMetrics().heightPixels*.68f));
        if(panelRoot!=null) panelRoot.requestApplyInsets();
    }
    private void detachPanelValues() { View[] retained={status,centerValue,surroundValue,regionValue,hotValue,coldValue,spreadValue,faceValue,settingsLabel,colorMeaning,accuracy}; for(View value:retained) if(value!=null && value.getParent() instanceof ViewGroup) ((ViewGroup)value.getParent()).removeView(value); }
    private LinearLayout panelContent() { detachPanelValues(); cameraControls=null; detailReason=null; measurementDetailsAnchor=null; connect=null; fullCalibration=null; orientationLock=null; cameraEntry=null; for(int i=0;i<toolRows.length;i++) { toolRows[i]=null; toolSelections[i]=null; } LinearLayout content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); return content; }
    private void section(LinearLayout content,String label) { TextView name=text(label,15,UiTheme.TEXT); name.setTypeface(Typeface.DEFAULT,Typeface.BOLD); add(content,name,16,8); }
    private void addPanelButton(LinearLayout content,Button button) { LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,dp(48)); params.bottomMargin=dp(6); content.addView(button,params); }
    private void openMeasurementDetails() { measurementDetailsExpanded=true; openMeasurements(); ScrollView scroll=panelScroll; View anchor=measurementDetailsAnchor; scroll.post(()->{ if(panelScroll==scroll && measurementDetailsAnchor==anchor) scroll.smoothScrollTo(0,anchor.getTop()); }); }
    private void openMeasurements() {
        LinearLayout content=panelContent(); content.setPadding(0,dp(8),0,0);
        for(ThermalTool tool:MeasurementChoices.visibleTools(settings.temperatureProfile)) {
            LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(12),dp(8),dp(10),dp(8)); row.setMinimumHeight(dp(56)); row.setFocusable(true); row.setContentDescription(UiStrings.text(MainActivity.this,"选择"+MeasurementChoices.label(tool)+"测量工具"));
            LinearLayout labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL); TextView name=text(MeasurementChoices.label(tool),15,UiTheme.TEXT); name.setTypeface(Typeface.DEFAULT,Typeface.BOLD); labels.addView(name); TextView hint=text(toolHint(tool),12,UiTheme.MUTED); hint.setPadding(0,dp(3),0,0); labels.addView(hint); row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView selected=text("",13,UiTheme.ACCENT); selected.setGravity(Gravity.END); selected.setSingleLine(true); selected.setMinWidth(dp(36)); row.addView(selected,new LinearLayout.LayoutParams(-2,-2)); toolRows[tool.ordinal()]=row; toolSelections[tool.ordinal()]=selected;
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2); params.bottomMargin=dp(6); content.addView(row,params); row.setOnClickListener(v->selectTool(tool));
        }
        Button center=button("测点回到中心"); addPanelButton(content,center);
        center.setOnClickListener(v->{ point=MeasurementChoices.CENTER_POINT; selectTool(ThermalTool.POINT); });
        add(content,text("最高 / 最低自动标记；区域模式取选区，人脸工具取所选方框。",12,UiTheme.MUTED),6,4);
        if(settings.temperatureProfile==TemperatureProfile.HUMAN_SURFACE)
            add(content,text("人脸方框：将正脸放入方框，框内拖动移位、拖动四角缩放，框外拖动重新框选。虚线轮廓只作摆位参考，整个矩形参与统计。\n只统计框内 (30,40]℃ 有效像素；结果为所选范围的皮肤表面估算。",12,UiTheme.MUTED),8,8);
        section(content,"画面与读数"); Button full=button("打开大图预览"); addPanelButton(content,full); full.setOnClickListener(v->{ dismissPanel(); openExpanded(); });
        Button details=button(measurementDetailsExpanded?"收起测量详情":"查看测量详情"); measurementDetailsAnchor=details; addPanelButton(content,details); LinearLayout statistics=new LinearLayout(this); statistics.setOrientation(LinearLayout.VERTICAL); statistics.setVisibility(measurementDetailsExpanded?View.VISIBLE:View.GONE); content.addView(statistics,new LinearLayout.LayoutParams(-1,-2));
        TextView stateView=text("",13,0xffe1bd81); add(statistics,stateView,8,12); detailReason=stateView;
        addDetail(statistics,"中心点",centerValue); addDetail(statistics,"周边 4 点均温",surroundValue); if(settings.temperatureProfile==TemperatureProfile.HUMAN_SURFACE) addDetail(statistics,"人脸方框均温",faceValue); addDetail(statistics,"区域 9 点采样均温",regionValue); addDetail(statistics,"H 最高 · 当前范围",hotValue); addDetail(statistics,"L 最低 · 当前范围",coldValue); addDetail(statistics,"高低温差",spreadValue);
        add(statistics,text("区域均温取 9 个独立网格测点；周边均温取锚点上下左右各 8 像素的 4 点。只对 28～40℃ 内有效点求均值，至少 1 点；人体表面 A 另要求大于 30℃。\n稳定提示只描述近窗波动与趋势，不代表测温精度。",12,UiTheme.MUTED),12,8);
        details.setOnClickListener(v->{ measurementDetailsExpanded=!measurementDetailsExpanded; statistics.setVisibility(measurementDetailsExpanded?View.VISIBLE:View.GONE); details.setText(UiStrings.text(MainActivity.this,measurementDetailsExpanded?"收起测量详情":"查看测量详情")); });
        showPanel(0,content); updateToolChoices(); updateDetailReason();
    }
    private void addDetail(LinearLayout content,String label,TextView value) {
        if(value.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)value.getParent()).removeView(value);
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0,dp(10),0,dp(10)); TextView name=text(label,13,UiTheme.MUTED); row.addView(name,new LinearLayout.LayoutParams(-2,-2)); value.setGravity(Gravity.END); value.setPadding(dp(8),0,0,0); row.addView(value,new LinearLayout.LayoutParams(0,-2,1)); content.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    private void updateToolChoices() { for(ThermalTool tool:ThermalTool.values()) if(toolRows[tool.ordinal()]!=null) { boolean selected=settings.tool==tool; toolRows[tool.ordinal()].setSelected(selected); toolRows[tool.ordinal()].setBackground(background(selected?UiTheme.SELECTED:UiTheme.CONTROL,12)); toolSelections[tool.ordinal()].setText(UiStrings.text(MainActivity.this,selected?"已选":"")); } }
    private void updateDetailReason() { if(detailReason!=null) detailReason.setText(UiStrings.text(MainActivity.this,status.getText()+"\n"+(shown==null?reason.getText():(frozen!=null?"已定格 "+captureTime(shown)+"\n":"")+automationMessage(shown)+"\n"+toolHint(shown.settings.tool)+"\n"+quality.getText()+"\n"+temperatureMeaning(shown)+fusionMessage()+(shown.measurements!=null && shown.measurements.face!=null?"\n人脸方框 · "+shown.measurements.face.details():"")))); }
    private boolean currentFrame(ThermalProcessor.Frame frame) {
        return frame!=null && frame.time>earliestFrameAt && frame.matchesSettings(settings) && frame.matchesAppearance(settings) && SystemClock.elapsedRealtime()-frame.time<=1500;
    }
    private void renderFrame(ThermalProcessor.Frame frame) {
        clearedMessage=null;
        shown=frame;
        shownFusion=frozen!=null?frozenFusion:FusionMath.compose(frame.pixels,settings.rotation,PhoneOrientation.displayDegrees(getWindowManager().getDefaultDisplay().getRotation()),
                frame.time,latestRgb,fusionSettings,SystemClock.elapsedRealtime());
        log.fusionSnapshot(fusionDiagnostic(frame,shownFusion));
        lastFusionDrawAt=SystemClock.elapsedRealtime();
        preview.setInteractionEnabled(frozen==null); preview.show(frame,shownFusion); thermalSurface.show(frame,frozen!=null);
        boolean numeric=frame.canShowMeasurements(); temperature.setText(UiStrings.text(MainActivity.this,TemperatureReadout.primary(frame)));
        String anchor=frame.settings.tool==ThermalTool.FACE?"人脸方框表面均温":frame.settings.tool==ThermalTool.POINT?"测点温度":frame.settings.tool==ThermalTool.SURROUND?"周边 4 点均温":frame.settings.tool==ThermalTool.REGION?"区域 9 点均温":frame.settings.tool==ThermalTool.EXTREMES?"中心读数 · 高低温追踪":"中心温度";
        boolean hasScale=frame.settings.fixedTemperature && frame.temperatureColors!=null && frame.temperatureColors.mapped;
        mode.setText(UiStrings.text(MainActivity.this,(frozen==null?"":"定格 "+captureTime(frame)+" · ")+(numeric?anchor:frame.settings.fixedTemperature && !hasScale?"灰度 · "+automationMessage(frame):automationMessage(frame))));
        reason.setMaxLines(fusionSettings.mode==FusionSettings.Mode.THERMAL?2:4);
        reason.setText(UiStrings.text(MainActivity.this,automationMessage(frame)+fusionMessage())); quality.setText(UiStrings.text(MainActivity.this,numeric?qualityMessage(frame.quality):temperatureMeaning(frame)));
        quality.setTextColor(frame.quality!=null && frame.quality.state==MeasurementQuality.State.STABLE?0xff65ddd4:0xffe1bd81);
        ThermalTools.Summary s=frame.measurements;
        if(s!=null) {
            centerValue.setText(UiStrings.text(MainActivity.this,numeric?sampleReading(s.center):"— ℃")); hotValue.setText(UiStrings.text(MainActivity.this,numeric?sampleReading(s.hot):"— ℃")); coldValue.setText(UiStrings.text(MainActivity.this,numeric?sampleReading(s.cold):"— ℃"));
            surroundValue.setText(UiStrings.text(MainActivity.this,(TemperatureReadout.average(s.surroundMean,s.surroundValid,numeric))+" · "+s.surroundValid+"/4 有效"));
            faceValue.setText(UiStrings.text(MainActivity.this,s.face==null?"选择人脸方框工具":TemperatureReadout.summaryAverage(s,numeric)+" · "+s.face.countLabel()));
            regionValue.setText(UiStrings.text(MainActivity.this,frame.settings.tool==ThermalTool.REGION?(TemperatureReadout.average(s.regionMean,s.regionValid,numeric))+" · "+s.regionValid+"/9 有效":"选择区域后采样"));
            spreadValue.setText(UiStrings.text(MainActivity.this,numeric && s.hot!=null && s.cold!=null && s.hot.reason==null && s.cold.reason==null?reading(s.hot.value-s.cold.value,null):"— ℃"));
        } else clearSecondary();
        updateSummary(); updateSceneButton();
        updateDetailReason(); updateCaptureControls(); updateColorMeaning(); if(expanded!=null) renderExpanded();
        if(fusionControls!=null) { fusionControls.show(frame,latestRgb,shownFusion,settings.rotation,PhoneOrientation.displayDegrees(getWindowManager().getDefaultDisplay().getRotation())); lastRgbPreviewAt=SystemClock.elapsedRealtime(); }
    }
    private String fusionMessage() {
        if(fusionSettings.mode==FusionSettings.Mode.THERMAL) return "";
        return "\nRGB 颜色/边缘不代表温度\n"+(shownFusion!=null && shownFusion.rgbUsed?shownFusion.status:cameraStatus+"；"+(shownFusion==null?"等待双帧":shownFusion.status));
    }
    private String fusionDiagnostic(ThermalProcessor.Frame frame,FusionImage image) {
        try {
            org.json.JSONObject data=new org.json.JSONObject(); data.put("thermal_elapsed_ms",frame.time); data.put("thermal_captured_wall_ms",frame.capturedAtWallMs);
            data.put("requested_mode",fusionSettings.mode.name()); data.put("camera_status",cameraStatus);
            if(image!=null) {
                data.put("rgb_used",image.rgbUsed); data.put("rgb_elapsed_ms",image.rgbUsed?image.rgbTime:org.json.JSONObject.NULL);
                data.put("pair_time_difference_ms",image.rgbUsed?image.timeDifferenceMs:org.json.JSONObject.NULL);
                data.put("rgb_timestamp_realtime",image.timestampReliable); data.put("fusion_status",image.status);
                data.put("display_rotation",image.rotation); data.put("manual_registration_confirmed",image.aligned);
                data.put("rgb_offset_x",image.settings.offsetX); data.put("rgb_offset_y",image.settings.offsetY); data.put("rgb_scale",image.settings.scale);
                data.put("rgb_extra_rotation",image.settings.extraRotation); data.put("rgb_mirror",image.settings.mirror); data.put("display_mix",image.settings.mix);
            }
            data.put("inspection_scene",inspectionScene.name()); data.put("thermal_facing",thermalFacing.name()); data.put("temperature_source","CB360 only"); data.put("hardware_synchronized",false); data.put("frozen",frozen!=null);
            return data.toString(2);
        } catch(org.json.JSONException e) { return "{}"; }
    }
    private void updateColorMeaning() {
        if(colorMeaning!=null) colorMeaning.setText(UiStrings.text(MainActivity.this,fusionSettings.mode==FusionSettings.Mode.THERMAL?temperatureCaption(shown):"RGB 颜色/轮廓不代表温度"));
        if(accuracy!=null) accuracy.setText(UiStrings.text(MainActivity.this,temperatureCaption(shown)+(fusionSettings.mode==FusionSettings.Mode.THERMAL?"":" · RGB颜色不代表温度")));
    }
    private TemperatureProfile actualTemperatureProfile(ThermalProcessor.Frame frame) { return frame==null?settings.temperatureProfile:frame.temperatureColors!=null && frame.temperatureColors.mapped?frame.temperatureColors.profile:frame.settings.temperatureProfile; }
    private void updateSceneButton() {
        if(thermalHeader==null) return; TemperatureProfile active=actualTemperatureProfile(shown); boolean fixed=shown==null?settings.fixedTemperature:shown.settings.fixedTemperature;
        boolean adaptive=shown==null?settings.adaptiveRainbow:shown.settings.adaptiveRainbow;
        thermalHeader.setScene(inspectionScene.label,"当前场景："+inspectionScene.label+"，点按切换物体、自己或别人"); syncHeaderState();
    }
    private void syncHeaderState() {
        if(thermalHeader==null) return;
        String caption=shown==null?settings.tool==ThermalTool.FACE?"人脸方框 · 表面均温":"测点 / 表面估算":shown.settings.tool==ThermalTool.FACE?"人脸方框 · 表面均温":shown.settings.tool==ThermalTool.POINT?"测点 · 表面估算":shown.settings.tool==ThermalTool.SURROUND?"周边 4 点 · 均温估算":shown.settings.tool==ThermalTool.REGION?"区域 9 点 · 均温估算":shown.settings.tool==ThermalTool.EXTREMES?"中心估算 · 高低温追踪":"中心估算";
        String notice=shown==null?"等待设备":!shown.canShowMeasurements()?frameStatusLabel(shown):
                shown.measurements!=null && shown.measurements.face!=null?TemperatureReadout.faceNotice(shown):
                fusionSettings.mode!=FusionSettings.Mode.THERMAL && shownFusion!=null && !shownFusion.rgbUsed?"RGB 暂不可用":
                TemperatureReadout.primary(shown).startsWith(">")?"目标温度高于显示上限":TemperatureReadout.primary(shown).startsWith("<")?"目标温度低于显示下限":"";
        if(frozen!=null) { String time="定格 "+captureTime(frozen)+" · "; caption=time+caption; if(!notice.isEmpty()) notice=time+notice; }
        thermalHeader.setPrimary(temperature.getText().toString(),caption); thermalHeader.setNotice(notice);
    }
    private void selectTemperatureProfile(TemperatureProfile profile) {
        selectScene(profile==TemperatureProfile.OBJECT?InspectionScene.OBJECT:thermalFacing==ThermalFacing.SELFIE?InspectionScene.SELF:InspectionScene.OTHER);
    }
    private void selectScene(InspectionScene next) {
        if(next==null)throw new IllegalArgumentException("使用场景缺失");
        if(next==inspectionScene)return;
        boolean enabled=fusionSettings.mode!=FusionSettings.Mode.THERMAL;
        saveSettings(); // Persist the previous lens geometry and object compensation before the transition.
        if(alignmentDialog!=null)alignmentDialog.dismiss();
        if(enabled)stopRgb();
        inspectionScene=next;thermalFacing=next.facing;cameraLens=next.lens;
        frozen=null;frozenFusion=null;latestRgb=null;shownFusion=null;rgbAttempted=false;
        fusionSettings=readCameraGeometry(cameraLens,fusionSettings.mode,fusionSettings.mix).confirmed(false);
        settings=next.configure(settings,objectDistance).withRotation(PhoneOrientation.thermalRotation(mountingRotation,getWindowManager().getDefaultDisplay().getRotation(),thermalFacing));
        point=settings.point;lastDisplayRotation=-1;syncDisplayOrientation();
        measurementChanged(next.label+"已选择，重新检查表面读数");updateRgbControls();
        if(enabled)startRgb(true);
        log.add("使用场景="+next.name()+" 镜头朝向="+thermalFacing.name()+" RGB="+cameraLens.name()+" 补偿="+settings.distance+"m");
    }
    private String temperatureCaption(ThermalProcessor.Frame frame) {
        if(frame==null?settings.adaptiveRainbow:frame.settings.adaptiveRainbow) return frame!=null && frame.adaptiveColors!=null?frame.adaptiveColors.status.replace("热力彩虹 自动 · ",""):"自动增强温差";
        boolean fixed=frame==null?settings.fixedTemperature:frame.settings.fixedTemperature;
        return !fixed?"相对观察 · 无 ℃ 温标":frame!=null && frame.temperatureColors!=null && frame.temperatureColors.mapped?actualTemperatureProfile(frame).label+"估算温标 10–45℃ · 精度未核验":"灰度信号 · 温标不可用";
    }
    private String temperatureMeaning(ThermalProcessor.Frame frame) {
        if(frame==null?settings.adaptiveRainbow:frame.settings.adaptiveRainbow) return "颜色自动增强温差，不是固定摄氏刻度；数值为表面温度估算。"+(frame!=null && frame.adaptiveColors!=null?"\n有温标依据 "+frame.adaptiveColors.guidedPixels+"/10800 · 仅温差 "+frame.adaptiveColors.unknownPixels:"");
        boolean fixed=frame==null?settings.fixedTemperature:frame.settings.fixedTemperature;
        if(!fixed) return "相对信号配色 · 无 ℃ 温标";
        if(frame==null || frame.temperatureColors==null || !frame.temperatureColors.mapped) return "灰度信号 · 温标不可用";
        TemperatureColourMap.Result colors=frame.temperatureColors;
        return colors.profile.label+" · 估算温标 10–45℃ · 精度未核验\n<10℃统一深暗色，10～28℃连续冷色渐变；28℃绿，30℃黄，34℃暖色，40–45℃同红，>45℃紫，未知灰。"+(colors.profile==TemperatureProfile.HUMAN_SURFACE?"\n皮肤表面热区观察，38/39℃有配色细阶；不能据此判定正常体温或临床发热。":"")+"\n映射 "+colors.validPixels+"/10800 · 低于10℃ "+colors.lowPixels+" · 过热 "+colors.overPixels+" · 未知 "+colors.unknownPixels;
    }
    private String automationMessage(ThermalProcessor.Frame frame) {
        if(frame.reason!=null) return frame.reason;
        if(frame.automation!=null && frame.automation.message!=null) return frame.automation.message;
        return frame.reason==null?toolHint(frame.settings.tool):frame.reason;
    }
    private String toolHint(ThermalTool tool) {
        switch(tool) {
            case FACE:return "框内拖动移位 · 拖动四角缩放，统计框内有效像素均温";
            case POINT:return "默认中心，点热图可移动 · 单个位置的表面温度";
            case SURROUND:return "点热图移动锚点 · 上下左右 4 点平均，不含中心";
            case REGION:return "拖动框选 · 3×3 共 9 点平均，非全像素均值";
            case EXTREMES:return "自动标记全画面最高、最低信号点 · 主读数为中心";
            default:return "中心锚点 · 高低温位置持续追踪";
        }
    }
    private String reading(float value,String invalid) { return invalid==null && !Float.isNaN(value) && !Float.isInfinite(value)?String.format(Locale.CHINA,"%.1f ℃",value):"— ℃"; }
    private String frameStatusLabel(ThermalProcessor.Frame frame) { return frame!=null && frame.automation!=null?frame.automation.statusLabel:"观察温差"; }
    private String sampleReading(ThermalTools.Sample sample) { return TemperatureReadout.format(sample,true); }
    private void clearSecondary() { faceValue.setText(UiStrings.text(MainActivity.this,"拖动方框对准正脸")); centerValue.setText(UiStrings.text(MainActivity.this,"— ℃")); hotValue.setText(UiStrings.text(MainActivity.this,"— ℃")); coldValue.setText(UiStrings.text(MainActivity.this,"— ℃")); surroundValue.setText(UiStrings.text(MainActivity.this,"— ℃ · 0/4")); regionValue.setText(UiStrings.text(MainActivity.this,settings.tool==ThermalTool.REGION?"— ℃ · 0/9":"选择区域后采样")); spreadValue.setText(UiStrings.text(MainActivity.this,"— ℃")); }
    private void refreshWaiting(String message) {
        if(shown!=null || !message.equals(clearedMessage)) clearFrame(message);
    }
    private void clearFrame(String message) {
        clearedMessage=message;
        frozen=null; frozenFusion=null; shown=null; shownFusion=null; preview.setInteractionEnabled(true); preview.show(null); thermalSurface.showWaiting(message); preview.setTool(settings.tool);
        temperature.setText(UiStrings.text(MainActivity.this,"—")); temperature.setTextSize(20); reason.setText(UiStrings.text(MainActivity.this,message)); mode.setText(UiStrings.text(MainActivity.this,message)); quality.setText(UiStrings.text(MainActivity.this,"")); updateSummary(); updateSceneButton(); clearSecondary(); updateDetailReason(); updateCaptureControls();
        updateColorMeaning(); if(expanded!=null) renderExpanded(); if(fusionControls!=null) fusionControls.show(null,latestRgb,null,settings.rotation,PhoneOrientation.displayDegrees(getWindowManager().getDefaultDisplay().getRotation()));
    }
    private void toggleFreeze() {
        if(frozen!=null) { frozen=null; frozenFusion=null; shown=null; preview.setInteractionEnabled(true); if(session!=null && currentFrame(session.frame)) renderFrame(session.frame); else clearFrame("恢复实时热成像，等待新画面"); }
        else if(currentFrame(shown) && session!=null && session.isRunning()) { frozenFusion=shownFusion; frozen=shown; renderFrame(frozen); }
        updateCaptureControls();
    }
    private void updateCaptureControls() {
        if(freeze==null) return;
        freeze.setLabel("",frozen==null?CameraButton.Icon.FREEZE:CameraButton.Icon.LIVE); freeze.setSelected(frozen!=null); freeze.setContentDescription(UiStrings.text(MainActivity.this,frozen==null?"定格当前热成像":"恢复实时热成像")); freeze.setEnabled(shown!=null);
        photo.setEnabled(shown!=null && !photoBusy);
        if(expanded!=null) { expanded.setFrozen(frozen!=null); expanded.setCaptureEnabled(shown!=null,!photoBusy); }
    }
    private void selectPoint(int x,int y) {
        if(frozen!=null || settings.tool==ThermalTool.FACE) return; point=y*120+x;
        ThermalTool tool=settings.tool==ThermalTool.SURROUND?ThermalTool.SURROUND:ThermalTool.POINT;
        settings=settings.withTool(tool,point,settings.region,settings.generation+1); measurementChanged("选点已更新，重新检查稳定性");
    }
    private void selectRegion(int left,int top,int right,int bottom) {
        if(frozen!=null) return;
        MeasurementRegion region=new MeasurementRegion(left,top,right,bottom);
        if(settings.tool==ThermalTool.FACE) {
            if(region.equals(settings.faceRegion))return;
            settings=settings.withFaceRegion(region,settings.generation+1);point=settings.point;
            measurementChanged("人脸方框已更新，等待框内均温");
        } else {
            settings=settings.withTool(ThermalTool.REGION,region.centerPoint(),region,settings.generation+1);point=settings.point;
            measurementChanged("区域已更新，等待 9 点采样读数");
        }
    }
    private void selectTool(ThermalTool tool) {
        settings=settings.withTool(tool,point,settings.region,settings.generation+1); point=settings.point; if(tool==ThermalTool.FACE) { dismissPanel(); } measurementChanged(toolHint(tool));
    }
    private void measurementChanged(String message) { saveSettings(); earliestFrameAt=SystemClock.elapsedRealtime(); clearFrame(message); }
    private void saveSettings() {
        if(inspectionScene==InspectionScene.OBJECT)objectDistance=settings.distance;
        preferences.edit().putString("inspection-scene",inspectionScene.name()).putFloat("object-distance",objectDistance).putFloat("distance",settings.distance).putInt("rotation",mountingRotation).putString("thermal-facing",thermalFacing.name()).putInt("point",point).putString("tool",settings.tool.name())
                .putInt("face-left",settings.faceRegion.left).putInt("face-top",settings.faceRegion.top).putInt("face-right",settings.faceRegion.right).putInt("face-bottom",settings.faceRegion.bottom)
                .putInt("roi-left",settings.region.left).putInt("roi-top",settings.region.top).putInt("roi-right",settings.region.right).putInt("roi-bottom",settings.region.bottom)
                .putString("palette",settings.palette.name()).putBoolean("detail-contrast",settings.detail).putBoolean("stabilization",settings.stabilize).putString("auto-calibration-level",autoCalibrationLevel.name())
                .putBoolean("show-extremum-values",showExtremumValues).putBoolean("auto-direction",autoDirection).remove("algorithm-comparison")
                .putBoolean("observation-only",settings.observationOnly).putBoolean("distance-beyond-range",settings.distanceDeclaredBeyondRange)
                .putInt("brightness",settings.brightness).putInt("contrast",settings.contrast).putBoolean("fixed-temperature",settings.fixedTemperature).putBoolean("adaptive-rainbow",settings.adaptiveRainbow).putString("temperature-profile",settings.temperatureProfile.name()).apply();
        String cameraPrefix=cameraGeometryPrefix(cameraLens);
        preferences.edit().putString("camera-lens",cameraLens.name()).putString("fusion-mode",fusionSettings.mode.name()).putString("fusion-enabled-mode",lastRgbMode.name()).putInt("fusion-mix",fusionSettings.mix)
                .putFloat(cameraPrefix+"x",fusionSettings.offsetX).putFloat(cameraPrefix+"y",fusionSettings.offsetY).putFloat(cameraPrefix+"scale",fusionSettings.scale)
                .putInt(cameraPrefix+"turn",fusionSettings.extraRotation).putBoolean(cameraPrefix+"mirror",fusionSettings.mirror).apply();
        if(session!=null) { session.settings=settings; session.autoCalibrationLevel=autoCalibrationLevel; } updateSettingsLabel();
    }
    private void updateSettingsLabel() {
        if(settingsLabel==null) return;
        settingsLabel.setText(UiStrings.text(MainActivity.this,distanceLabel(settings)+" · "+(settings.adaptiveRainbow?"自动增强温差":settings.fixedTemperature?settings.temperatureProfile.label+"固定估算温标":settings.palette.label+"相对配色")+" · "+(autoDirection?"方向自动":"方向锁定"))); updateSceneButton();
        updateToolChoices();
        if(orientationLock!=null) orientationLock.setText(UiStrings.text(MainActivity.this,autoDirection?"自动跟随手机 · 点按锁定":"已锁定方向 · 点按恢复自动")); if(expanded!=null) expanded.setTool(settings.tool);
    }
    private String distanceLabel(ThermalProcessor.Settings value) { return String.format(Locale.CHINA,"补偿 %.1f m · 非实测距离",value.distance); }
    private void addDistanceCompensation(LinearLayout content) {
        Button advanced=button(advancedMeasurementExpanded?"收起高级测量设置":"高级测量设置"); addPanelButton(content,advanced);
        LinearLayout options=new LinearLayout(this); options.setOrientation(LinearLayout.VERTICAL); options.setVisibility(advancedMeasurementExpanded?View.VISIBLE:View.GONE); content.addView(options);
        add(options,text("距离补偿参数",14,UiTheme.TEXT),4,4);
        RadioGroup distances=new RadioGroup(this); distances.setOrientation(RadioGroup.VERTICAL);
        RadioButton near=new RadioButton(this),normal=new RadioButton(this); near.setId(View.generateViewId()); normal.setId(View.generateViewId()); near.setText(UiStrings.text(MainActivity.this,"0.5 m 补偿（人体默认）")); normal.setText(UiStrings.text(MainActivity.this,"1 m 补偿"));
        for(RadioButton choice:new RadioButton[]{near,normal}) { choice.setTextSize(14); choice.setTextColor(UiTheme.TEXT); distances.addView(choice,new RadioGroup.LayoutParams(-1,dp(48))); }
        distances.check(settings.distance==.5f?near.getId():normal.getId()); options.addView(distances);
        add(options,text("这是测温算法的补偿参数，并非自动测距结果。设备未提供实际距离；未核对距离的温度仅作估算。",12,UiTheme.MUTED),4,8);
        distances.setOnCheckedChangeListener((group,id)->{ fusionSettings=fusionSettings.confirmed(false); settings=settings.withDistance(id==near.getId()?.5f:1f,settings.generation+1); measurementChanged("距离补偿已更新，自动检查读数"); });
        advanced.setOnClickListener(v->{ advancedMeasurementExpanded=!advancedMeasurementExpanded; options.setVisibility(advancedMeasurementExpanded?View.VISIBLE:View.GONE); advanced.setText(UiStrings.text(MainActivity.this,advancedMeasurementExpanded?"收起高级测量设置":"高级测量设置")); });
    }
    private void openSettings() {
        LinearLayout content=panelContent();
        Button languageButton=button("语言 / Language · "+(language==AppLanguage.ENGLISH?"English":"中文")+"  ›");
        addPanelButton(content,languageButton); languageButton.setOnClickListener(v->openLanguage());
        Button automatic=button("自动校正 · "+autoCalibrationLevel.label+"  ›");
        automatic.setContentDescription(UiStrings.text(MainActivity.this,"自动校正，当前"+autoCalibrationLevel.label+"，打开档位选择")); addPanelButton(content,automatic); automatic.setOnClickListener(v->openAutoCalibration());
        section(content,"设备连接"); status.setTextSize(13); add(content,status,0,10);
        connect=button(""); addPanelButton(content,connect); connect.setOnClickListener(v->{ if(session!=null && session.isRunning()) { manualDisconnected=true; pendingDevice=null; requestedDevice=null; requestedToken=null; stopSession(false); setConnectionStatus("USB · 已手动断开"); } else requestConnect(true); updateConnectionControls(); });
        Button help=button("连接帮助  ›"); addPanelButton(content,help); help.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(UiStrings.text(MainActivity.this,"连接设备")).setMessage(UiStrings.text(MainActivity.this,"将热成像设备连接至手机 USB-C 接口，并允许应用访问设备。\n\n若没有弹出授权，请检查手机 OTG 设置，关闭其他占用设备的应用，然后重新插入。")).setPositiveButton(UiStrings.text(MainActivity.this,"知道了"),null).show());
        section(content,"维护与诊断"); fullCalibration=button("完整校正（约 3 秒）"); addPanelButton(content,fullCalibration); fullCalibration.setOnClickListener(v->calibrateFully());
        Button diagnostic=button("导出诊断"),logs=button("连接日志"); addPanelButton(content,diagnostic); addPanelButton(content,logs); diagnostic.setOnClickListener(v->export()); logs.setOnClickListener(v->showLogs());
        addDistanceCompensation(content);
        Button about=button("关于此 APP  ›"); addPanelButton(content,about); about.setOnClickListener(v->openAbout());
        updateConnectionControls(); showPanel(2,content);
    }
    private void openAbout() {
        String message="Mobile IR\n"+UiStrings.text(this,"版本 ")+BuildConfig.VERSION_NAME+" ("+BuildConfig.VERSION_CODE+")\n\n"
                +UiStrings.text(this,"GUIDE CB360 专用增强版社区客户端")+"\n\n"
                +UiStrings.text(this,"独立成像与测温核心 · MIT 开源")+"\n\n"
                +UiStrings.text(this,"当前版本更新")+"\n"
                +UiStrings.text(this,"中英文界面切换并保存选择；仅使用独立成像与测温核心。")+"\n\n"
                +UiStrings.text(this,"表面温度估算，精度尚未核验。人体表面模式不换算核心体温。")+"\n\nhttps://github.com/CroissanTTs/MobileIR";
        new AlertDialog.Builder(this).setTitle(UiStrings.text(this,"关于此 APP")).setMessage(message)
                .setPositiveButton(UiStrings.text(this,"打开 GitHub 仓库"),(dialog,which)->openRepository())
                .setNegativeButton(UiStrings.text(this,"关闭"),null).show();
    }
    private void openRepository() {
        try { startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/CroissanTTs/MobileIR"))); }
        catch(ActivityNotFoundException e) { Toast.makeText(this,UiStrings.text(this,"手机未提供可打开仓库的浏览器"),Toast.LENGTH_LONG).show(); }
    }
    private void openLanguage() {
        new AlertDialog.Builder(this).setTitle("语言 / Language")
                .setSingleChoiceItems(new String[]{"中文","English"},language==AppLanguage.ENGLISH?1:0,(dialog,which)->{
                    AppLanguage next=which==1?AppLanguage.ENGLISH:AppLanguage.CHINESE;
                    dialog.dismiss(); if(next==language || languageChanging) return;
                    saveSettings(); preferences.edit().putString(UiStrings.LANGUAGE_PREFERENCE,next.preferenceValue).apply();
                    languageChanging=true; handler.removeCallbacks(refresh); preview.removeCallbacks(refresh); dismissPanel();
                    // USB sessions use the process-wide serial queue. Await RGB device closure before
                    // creating a replacement Activity/controller, so both cameras have one owner.
                    stopRgb(); rgbCamera.stopAndThen(()->{ if(!isFinishing() && !isDestroyed()) recreate(); });
                }).setNegativeButton(UiStrings.text(this,"关闭"),null).show();
    }
    private void openAutoCalibration() {
        LinearLayout content=panelContent();
        for(AutoCalibrationLevel level:AutoCalibrationLevel.values()) {
            String hint=level==AutoCalibrationLevel.HIGH?"频繁切换场景，较早刷新参考":level==AutoCalibrationLevel.LOW?"持续观察稳定场景，减少短暂异常触发":"日常观察，平衡连续画面与校正";
            LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.VERTICAL); row.setPadding(dp(14),dp(14),dp(14),dp(14)); row.setMinimumHeight(dp(72));
            boolean selected=level==autoCalibrationLevel; row.setBackground(background(selected?UiTheme.SELECTED:UiTheme.CONTROL,12)); row.setFocusable(true);
            row.addView(text(level.label+(selected?"  ✓":""),16,selected?UiTheme.ACCENT:UiTheme.TEXT)); TextView help=text(hint,12,UiTheme.MUTED); help.setPadding(0,dp(6),0,0); row.addView(help);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.bottomMargin=dp(8); content.addView(row,p);
            row.setContentDescription(UiStrings.text(MainActivity.this,level.label+"，"+hint+(selected?"，已选":""))); row.setOnClickListener(v->{ autoCalibrationLevel=level; saveSettings(); openAutoCalibration(); });
        }
        add(content,text("档位改变自动触发频率。所有档位都保留必要校正；不会改变单次快门时长或提高测温精度。",12,UiTheme.MUTED),8,12);
        Button back=button("返回设备"); addPanelButton(content,back); back.setOnClickListener(v->openSettings()); showPanel(2,content); panelTitle.setText(UiStrings.text(MainActivity.this,"自动校正"));
    }
    private void configureScene() { imageTab=0; if(panelScroll!=null)panelScroll.scrollTo(0,0); configureAppearance(); }
    private void configureAppearance() {
        LinearLayout content=panelContent(); content.setPadding(0,dp(8),0,0);
        LinearLayout tabs=new LinearLayout(this);
        for(int i=0;i<2;i++) {
            final int choice=i; Button tab=button(i==0?"画面":"摄像头"); tab.setSelected(imageTab==i);
            tab.setTextColor(imageTab==i?UiTheme.ACCENT:UiTheme.MUTED); tab.setBackground(background(imageTab==i?UiTheme.SELECTED:Color.TRANSPARENT,12));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1); p.bottomMargin=dp(12); tabs.addView(tab,p);
            tab.setOnClickListener(v->{ imageTab=choice; if(panelScroll!=null)panelScroll.scrollTo(0,0); configureAppearance(); });
        }
        content.addView(tabs);
        content.addView(new SceneControls(this,inspectionScene,settings.distance,next->{ selectScene(next); configureAppearance(); }),new LinearLayout.LayoutParams(-1,-2));
        if(imageTab==1) {
            cameraControls=new CameraControls(this,new CameraControls.Listener() {
                @Override public void enabled(boolean value) { if(value!=(fusionSettings.mode!=FusionSettings.Mode.THERMAL)) toggleRgb(); }
                @Override public void mode(FusionSettings.Mode value) {
                    lastRgbMode=value;
                    if(fusionSettings.mode!=FusionSettings.Mode.THERMAL) fusionChanged(fusionSettings.withMode(value));
                    else { saveSettings(); updateRgbControls(); }
                }
                @Override public void mix(int value) {
                    if(fusionSettings.mix==value) return;
                    if(fusionSettings.mode!=FusionSettings.Mode.THERMAL) fusionChanged(fusionSettings.withMix(value));
                    else { fusionSettings=fusionSettings.withMix(value); saveSettings(); updateRgbControls(); }
                }
            },this::configureFusion,this::retryRgb,this::dismissPanel,true);
            content.addView(cameraControls,new LinearLayout.LayoutParams(-1,-2));
        } else {
            addSwitch(content,"细节增强","增强低温差轮廓",settings.detail,enabled->{ settings=settings.withAppearance(ThermalPalette.RAINBOW,enabled); displayChanged("画面细节已更新"); });
            addSwitch(content,"画面稳定","降低连续画面的细小闪动",settings.stabilize,enabled->{ settings=settings.withStabilization(enabled); displayChanged("画面稳定已更新"); });
            addSwitch(content,"高低温读数","在热图 H / L 标记旁显示温度",showExtremumValues,enabled->{
                showExtremumValues=enabled; preview.setExtremumValues(enabled);
                if(expanded!=null) expanded.setExtremumValues(enabled);
                saveSettings();
            });
            add(content,text(settings.temperatureProfile==TemperatureProfile.HUMAN_SURFACE?"人脸方框中，A 为框内所有大于 30℃、不超过 40℃ 的有效像素均温。拖动框内移位、拖动四角缩放；其他工具中为周边均温。":"A 为周边有效点均温；H / L 为当前范围的最高 / 最低。",12,UiTheme.MUTED),10,6);
            section(content,"画面方向"); orientationLock=button(autoDirection?"自动跟随手机 · 点按锁定":"已锁定方向 · 点按恢复自动");
            addPanelButton(content,orientationLock); orientationLock.setOnClickListener(v->toggleDirection());

        }
        showPanel(1,content); updateRgbControls();
    }
    private interface ToggleAction { void changed(boolean enabled); }
    private void addSwitch(LinearLayout content,String name,String hint,boolean checked,ToggleAction action) {
        LinearLayout row=new LinearLayout(this); row.setPadding(dp(12),dp(12),dp(8),dp(12)); row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL); labels.addView(text(name,15,UiTheme.TEXT));
        TextView help=text(hint,12,UiTheme.MUTED); help.setPadding(0,dp(5),0,0); labels.addView(help); row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        Switch toggle=new Switch(this); toggle.setContentDescription(UiStrings.text(MainActivity.this,name)); toggle.setChecked(checked); toggle.setMinimumHeight(dp(48)); toggle.setMinimumWidth(dp(48));
        row.addView(toggle,new LinearLayout.LayoutParams(dp(56),dp(48))); toggle.setOnCheckedChangeListener((v,value)->action.changed(value));
        content.addView(row,new LinearLayout.LayoutParams(-1,-2));
    }
    private String cameraGeometryPrefix(CameraLens lens) { return lens==CameraLens.FRONT?"front-fusion-natural-":"fusion-"; }
    private FusionSettings readCameraGeometry(CameraLens lens,FusionSettings.Mode mode,int mix) {
        String prefix=cameraGeometryPrefix(lens); int safeMix=Math.max(0,Math.min(100,mix));
        FusionSettings base=new FusionSettings().withFacing(thermalFacing).withMode(mode).withMix(safeMix);
        try { return base.withAlignment(preferences.getFloat(prefix+"x",0),preferences.getFloat(prefix+"y",0),preferences.getFloat(prefix+"scale",1),preferences.getInt(prefix+"turn",0),preferences.getBoolean(prefix+"mirror",false)); }
        catch(IllegalArgumentException e) { return base; }
    }
    private void configureCamera() { imageTab=1; configureAppearance(); }
    private void selectCameraLens(CameraLens next) {
        selectScene(next==CameraLens.FRONT?InspectionScene.SELF:inspectionScene==InspectionScene.OBJECT?InspectionScene.OBJECT:InspectionScene.OTHER);
    }
    private void displayChanged(String message) { saveSettings(); earliestFrameAt=SystemClock.elapsedRealtime(); clearFrame(message); }
    private void toggleRgb() {
        fusionChanged(fusionSettings.withMode(fusionSettings.mode==FusionSettings.Mode.THERMAL?lastRgbMode:FusionSettings.Mode.THERMAL));
    }
    private void updateRgbControls() {
        boolean enabled=fusionSettings.mode!=FusionSettings.Mode.THERMAL;
        if(paletteAction!=null) {
            paletteAction.setSelected(enabled);
            paletteAction.setContentDescription(UiStrings.text(MainActivity.this,"图像与摄像头设置，叠加已"+(enabled?"开":"关")));
        }
        if(cameraEntry!=null) { String label=UiStrings.text(this,"摄像头设置 · "+(enabled?"已开启":"已关闭")); if(!label.contentEquals(cameraEntry.getText())) cameraEntry.setText(UiStrings.text(MainActivity.this,label)); }
        if(expanded!=null) expanded.setCameraEnabled(enabled);
        if(cameraControls!=null) cameraControls.setState(enabled,cameraLens,enabled?fusionSettings.mode:lastRgbMode,fusionSettings.mix,cameraStatus,enabled && !cameraPermissionPending && cameraGranted(),enabled && !rgbStarted && !cameraPermissionPending);
    }
    private void configureFusion() {
        if(alignmentDialog!=null || fusionSettings.mode==FusionSettings.Mode.THERMAL || cameraPermissionPending || !cameraGranted()) return;
        dismissPanel(); FusionSettings initial=fusionSettings.confirmed(false);
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar); alignmentDialog=dialog;
        FusionControls controls=new FusionControls(this,initial,cameraStatus,this::fusionChanged,this::retryRgb,dialog::dismiss); fusionControls=controls; controls.setCameraLabel(cameraLens.label);
        dialog.setContentView(controls); dialog.setOnDismissListener(unused->{ if(alignmentDialog==dialog) { alignmentDialog=null; fusionControls=null; } });
        if(Build.VERSION.SDK_INT>=30) controls.setOnApplyWindowInsetsListener((v,insets)->{ android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets; });
        dialog.show(); dialog.getWindow().setLayout(-1,-1); controls.requestApplyInsets(); fusionChanged(initial);
    }
    private void fusionChanged(FusionSettings value) {
        fusionSettings=value; if(value.mode!=FusionSettings.Mode.THERMAL) lastRgbMode=value.mode; frozen=null; frozenFusion=null; saveSettings(); updateColorMeaning();
        if(value.mode==FusionSettings.Mode.THERMAL) { stopRgb(); updateCameraStatus("纯热像模式，手机摄像头未开启"); } else startRgb(true);
        if(shown!=null && currentFrame(shown)) renderFrame(shown); else clearFrame("等待设备热图"); updateRgbControls();
    }
    private boolean cameraGranted() { return checkPermission(android.Manifest.permission.CAMERA,android.os.Process.myPid(),android.os.Process.myUid())==PackageManager.PERMISSION_GRANTED; }
    private void updateCameraStatus(String message) { cameraStatus=message; if(fusionControls!=null) fusionControls.setCameraStatus(message); updateRgbControls(); }
    /** RGB can preview independently; only fusion and registration require a paired thermal frame. */
    private void refreshRgbPreview() {
        if(fusionControls==null) return;
        long now=SystemClock.elapsedRealtime();
        if(resumed && frozen==null && currentFrame(shown)) {
            // Recompose one coherent pair instead of handing a new RGB timestamp to an old fusion.
            if(latestRgb==null || now<latestRgb.time || now-latestRgb.time>FusionMath.MAX_RGB_AGE_MS || now-lastFusionDrawAt>=100) renderFrame(shown);
            return;
        }
        if(resumed && latestRgb!=null && now-lastRgbPreviewAt<100) return;
        lastRgbPreviewAt=now;
        fusionControls.show(null,resumed?latestRgb:null,null,settings.rotation,PhoneOrientation.displayDegrees(getWindowManager().getDefaultDisplay().getRotation()));
    }
    private void retryRgb() {
        if(fusionSettings.mode==FusionSettings.Mode.THERMAL) return;
        stopRgb(); rgbAttempted=false; startRgb(true); saveSettings();
    }
    private void startRgb(boolean explicit) {
        if(languageChanging || fusionSettings.mode==FusionSettings.Mode.THERMAL || !resumed || exporting || cameraPermissionPending) return;
        if(!cameraGranted()) {
            updateCameraStatus("相机未授权，当前显示纯热像");
            if(explicit && Build.VERSION.SDK_INT>=23) { updateCameraStatus("等待允许相机；热像继续工作"); cameraPermissionPending=true; requestPermissions(new String[]{android.Manifest.permission.CAMERA},CAMERA_PERMISSION_REQUEST); }
            return;
        }
        if(rgbStarted || (!explicit && rgbAttempted)) return;
        clearRegistrationConfirmation();
        rgbAttempted=true; rgbStarted=true; latestRgb=null; updateCameraStatus("正在启动"+cameraLens.label); rgbCamera.start(cameraLens);
    }
    private void clearRegistrationConfirmation() { fusionSettings=fusionSettings.confirmed(false); if(fusionControls!=null) fusionControls.setRegistrationConfirmed(false); }
    private void stopRgb() { if(rgbCamera!=null) rgbCamera.stop(); rgbStarted=false; latestRgb=null; refreshRgbPreview(); }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        if(Build.VERSION.SDK_INT>=23) super.onRequestPermissionsResult(request,permissions,results);
        if(request!=CAMERA_PERMISSION_REQUEST) return;
        cameraPermissionPending=false;
        if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) startRgb(false);
        else { fusionChanged(fusionSettings.withMode(FusionSettings.Mode.THERMAL)); updateCameraStatus("相机权限未授予；可在摄像头面板重新开启，或在系统设置允许相机"); Toast.makeText(this,UiStrings.text(MainActivity.this,cameraStatus),Toast.LENGTH_LONG).show(); }
        updateRgbControls();
        if(frozen==null && currentFrame(shown)) renderFrame(shown);
    }
    private void calibrate() { if(session!=null && session.isRunning()) { session.calibrate(); earliestFrameAt=SystemClock.elapsedRealtime(); clearFrame("正在检查快速校正，必要时执行完整校正"); } }
    private void calibrateFully() { if(session!=null && session.isRunning()) { session.calibrateFully(); earliestFrameAt=SystemClock.elapsedRealtime(); clearFrame("完整校正中（约3秒），请保持画面"); } }
    private void showLogs() { ScrollView scroll=new ScrollView(this); TextView value=text("",11,0xffa3b5c4); value.setText(log.text()); value.setPadding(dp(16),dp(10),dp(16),dp(10)); value.setTextIsSelectable(true); scroll.addView(value); new AlertDialog.Builder(this).setTitle(UiStrings.text(MainActivity.this,"连接日志")).setView(scroll).setPositiveButton(UiStrings.text(MainActivity.this,"关闭"),null).show(); }
    private void rotateView() { fusionSettings=fusionSettings.confirmed(false); mountingRotation=(mountingRotation+90)%360; syncDisplayOrientation(); saveSettings(); }
    private void selectThermalFacing(ThermalFacing facing) {
        selectScene(facing==ThermalFacing.SELFIE?InspectionScene.SELF:inspectionScene.profile==TemperatureProfile.HUMAN_SURFACE?InspectionScene.OTHER:InspectionScene.OBJECT);
    }
    private void toggleDirection() { syncDisplayOrientation(); autoDirection=!autoDirection; setRequestedOrientation(autoDirection?ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR:ActivityInfo.SCREEN_ORIENTATION_LOCKED); saveSettings(); log.add(autoDirection?"手机方向恢复自动":"手机方向已锁定"); }
    private void syncDisplayOrientation() {
        if(preview==null) return; int displayRotation=getWindowManager().getDefaultDisplay().getRotation(); int effective=PhoneOrientation.thermalRotation(mountingRotation,displayRotation,thermalFacing);
        if(lastDisplayRotation==displayRotation && settings.rotation==effective) return;
        lastDisplayRotation=displayRotation; settings=settings.withRotation(effective); if(session!=null) session.settings=settings;
        if(frozen!=null) clearFrame("方向已更新，恢复实时热成像"); preview.setThermalRotation(effective); thermalSurface.setRotation(effective);
        updateBodyLayout();
        if(shown!=null) renderFrame(shown); updateSettingsLabel(); if(expanded!=null) { expanded.resize(); renderExpanded(); }
        log.add("手机方向="+PhoneOrientation.displayDegrees(displayRotation)+"° 安装校正="+mountingRotation+"° 镜头朝向="+thermalFacing.name()+" 热图="+effective+"°");
    }
    private void openExpanded() {
        if(expanded!=null) return;
        expanded=new ExpandedPreview(this,this::selectPoint,this::selectRegion,this::openMeasurementDetails,this::configureAppearance,this::openSettings,this::configureScene,this::calibrate,this::toggleFreeze,this::savePhoto,this::openMeasurements);
        expanded.setOnDismissListener(unused->expanded=null); expanded.setCameraEnabled(fusionSettings.mode!=FusionSettings.Mode.THERMAL); expanded.open(); renderExpanded();
    }
    private void renderExpanded() {
        expanded.setExtremumValues(showExtremumValues); expanded.setTool(settings.tool);
        ThermalTools.Summary values=shown==null?null:shown.measurements; boolean numeric=shown!=null && shown.canShowMeasurements();
        expanded.setPalette(shown==null?settings.palette:shown.settings.palette); expanded.setTemperatureScale(shown==null?settings.fixedTemperature:shown.settings.fixedTemperature); expanded.setScene(actualTemperatureProfile(shown),shown==null?settings.fixedTemperature:shown.settings.fixedTemperature); expanded.setInspectionScene(inspectionScene); expanded.setAdaptiveScale(shown==null?settings.adaptiveRainbow:shown.settings.adaptiveRainbow,shown==null?null:shown.adaptiveColors); expanded.setReadings(values!=null?TemperatureReadout.summaryAverage(values,numeric):"—",values!=null?TemperatureReadout.format(values.hot,numeric):"—",values!=null?TemperatureReadout.format(values.cold,numeric):"—"); expanded.setFrozen(frozen!=null); expanded.setCaptureEnabled(shown!=null,!photoBusy); expanded.setCalibrationEnabled(session!=null && session.isRunning());
        expanded.render(shown,temperature.getText().toString(),mode.getText().toString(),settings.rotation,shownFusion);
    }
    private boolean supported(UsbDevice device) { return device!=null && device.getVendorId()==UsbSession.VID && device.getProductId()==UsbSession.PID; }
    private boolean attached(UsbDevice device) { for(UsbDevice present:manager.getDeviceList().values()) if(supported(present) && present.getDeviceId()==device.getDeviceId()) return true; return false; }
    private void requestConnect(boolean explicit) {
        if(languageChanging || exporting) return;
        if(explicit) { manualDisconnected=false; deniedDeviceId=-1; autoAttemptedDeviceId=-1; }
        if(requestedDevice!=null) return;
        UsbDevice chosen=enumerate(explicit); if(chosen==null) { setConnectionStatus("将热成像设备连接至手机 USB-C 接口，并允许应用访问设备"); return; }
        connectDevice(chosen,explicit);
    }
    private void connectDevice(UsbDevice chosen,boolean explicit) {
        if(languageChanging || exporting || liveDevice(chosen)==null) return;
        if(explicit) { manualDisconnected=false; deniedDeviceId=-1; autoAttemptedDeviceId=-1; }
        if(requestedDevice!=null) return;
        if(session!=null && session.isRunning()) return;
        if(!explicit && (manualDisconnected || deniedDeviceId==chosen.getDeviceId() || autoAttemptedDeviceId==chosen.getDeviceId())) return;
        autoAttemptedDeviceId=chosen.getDeviceId();
        if(manager.hasPermission(chosen)) { pendingDevice=chosen; startPending(); }
        else {
            requestedDevice=chosen; requestedToken=UUID.randomUUID().toString(); setConnectionStatus("USB · 等待授权"); updateConnectionControls();
            int flags=PendingIntent.FLAG_CANCEL_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
            Intent callback=new Intent(PERMISSION).setPackage(getPackageName()).putExtra("usb-request-token",requestedToken);
            PendingIntent permission=PendingIntent.getBroadcast(this,++permissionSerial,callback,flags); manager.requestPermission(chosen,permission);
        }
    }
    private UsbDevice enumerate(boolean verbose) {
        UsbDevice chosen=null; if(verbose) log.add("枚举 USB 设备 "+manager.getDeviceList().size()+" 个");
        for(UsbDevice device:manager.getDeviceList().values()) {
            if(verbose) { log.add(String.format(Locale.ROOT,"USB %04X:%04X interfaces=%d",device.getVendorId(),device.getProductId(),device.getInterfaceCount()));
                for(int i=0;i<device.getInterfaceCount();i++) { UsbInterface face=device.getInterface(i); log.add("  interface="+face.getId()+" alt="+face.getAlternateSetting()+" endpoints="+face.getEndpointCount()); for(int j=0;j<face.getEndpointCount();j++) { UsbEndpoint ep=face.getEndpoint(j); log.add("    address="+ep.getAddress()+" type="+ep.getType()+" packet="+ep.getMaxPacketSize()); } }
            }
            if(supported(device)) chosen=device;
        }
        return chosen;
    }
    private void startPending() {
        if(languageChanging || pendingDevice==null || session!=null || !resumed || manualDisconnected || exporting) return;
        UsbDevice device=pendingDevice; pendingDevice=null; if(!attached(device) || !manager.hasPermission(device)) return;
        clearRegistrationConfirmation();
        session=new UsbSession(manager,device,log); session.settings=settings; session.autoCalibrationLevel=autoCalibrationLevel; earliestFrameAt=SystemClock.elapsedRealtime(); clearFrame("正在连接热成像设备");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); UsbCaptureQueue.execute(session); updateConnectionControls();
    }
    private void stopSession(boolean resumeLater) {
        
        if(session!=null) { if(resumeLater && session.isRunning() && !manualDisconnected && attached(session.device)) pendingDevice=session.device; session.stop(); }
        clearFrame("已停止采集"); updateConnectionControls();
    }
    private void updateConnectionControls() {
        if(connect!=null) { connect.setText(UiStrings.text(MainActivity.this,session!=null && session.isRunning()?"断开连接":"连接设备")); connect.setEnabled(requestedDevice==null && (session==null || session.isRunning() || session.finished)); }
        if(calibrate!=null) calibrate.setEnabled(session!=null && session.isRunning()); if(expanded!=null) expanded.setCalibrationEnabled(session!=null && session.isRunning());
        if(fullCalibration!=null) fullCalibration.setEnabled(session!=null && session.isRunning());
        if(shown==null) { String connection=connectionMessage; if(connection.contains("未授权") || connection.contains("等待授权") || connection.contains("手动断开") || connection.contains("设备已拔出") || connection.contains("请插入")) { mode.setText(UiStrings.text(MainActivity.this,connection)); reason.setText(UiStrings.text(MainActivity.this,connection)); if(expanded!=null) renderExpanded(); } }
        syncHeaderState(); updateDetailReason();
    }
    private void setConnectionStatus(String message) { connectionMessage=message; status.setText(UiStrings.text(this,message)); }
    private String qualityMessage(MeasurementQuality.Snapshot s) {
        if(s==null) return "自动检查：等待有效数据";
        switch(s.state) {
            case STABLE:return String.format(Locale.CHINA,"读数稳定 · 近3秒波动 %.2f ℃ · 趋势 %+.3f ℃/秒 · %d 样本",s.range,s.slopeCPerSecond,s.samples);
            case UNSTABLE:return String.format(Locale.CHINA,"读数仍变化 · 波动 %.2f ℃ · 趋势 %+.3f ℃/秒 · 保持目标与距离",s.range,s.slopeCPerSecond);
            case INVALID:return "自动检查：当前主读数无效";
            default:return String.format(Locale.CHINA,"稳定性检查 %.1f/3 秒 · %d 样本",Math.min(3,s.continuousMs/1000f),s.samples);
        }
    }
    private String captureTime(ThermalProcessor.Frame frame) { return new SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date(frame.capturedAtWallMs>0?frame.capturedAtWallMs:System.currentTimeMillis())); }
    private void savePhoto() {
        if(photoBusy) return; ThermalProcessor.Frame frame=shown;
        if(frame==null || (frozen==null && !currentFrame(frame))) { Toast.makeText(this,UiStrings.text(MainActivity.this,"等待新热成像后再拍照"),Toast.LENGTH_SHORT).show(); return; }
        Bitmap image=expanded==null?thermalSurface.snapshotBitmap():expanded.snapshotBitmap(); if(image==null) { Toast.makeText(this,UiStrings.text(MainActivity.this,"请先完成热图选点或区域选择"),Toast.LENGTH_SHORT).show(); return; }
        Bitmap snapshot=compositeSnapshot(image,frame); image.recycle(); photoBusy=true; updateCaptureControls();
        if(Build.VERSION.SDK_INT>=29) SnapshotExporter.save(this,snapshot,message->{ photoBusy=false; updateCaptureControls(); Toast.makeText(this,UiStrings.text(MainActivity.this,message),Toast.LENGTH_LONG).show(); });
        else {
            pendingPhoto=snapshot;
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/png").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"CB360-"+new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+".png");
            try { startActivityForResult(intent,11); } catch(ActivityNotFoundException e) { pendingPhoto.recycle(); pendingPhoto=null; photoBusy=false; updateCaptureControls(); Toast.makeText(this,UiStrings.text(MainActivity.this,"手机未提供文件保存界面"),Toast.LENGTH_LONG).show(); }
        }
    }
    private Bitmap compositeSnapshot(Bitmap image,ThermalProcessor.Frame frame) {
        int width=Math.max(720,Math.min(1600,image.getWidth())),imageHeight=Math.round(image.getHeight()*width/(float)image.getWidth());
        float unit=width/720f; int header=Math.round(84*unit),contentWidth=width-Math.round(48*unit);
        boolean available=frame.canShowMeasurements(); ThermalTools.Summary samples=frame.measurements;
        java.util.List<android.text.StaticLayout> captions=new java.util.ArrayList<>();
        captions.add(snapshotCaption(TemperatureReadout.photoPrimary(frame),27*unit,UiTheme.TEXT,contentWidth));
        if(samples!=null) {
            captions.add(snapshotCaption("A "+TemperatureReadout.summaryAverage(samples,available)+"    H "+TemperatureReadout.format(samples.hot,available)+"    L "+TemperatureReadout.format(samples.cold,available),19*unit,UiTheme.TEXT,contentWidth));
            captions.add(snapshotCaption(samples.face!=null && !samples.face.ready()?samples.face.reason:samples.face!=null?
                    samples.face.countLabel()+" · H/L 范围：所选方框":"A 有效 "+samples.surroundValid+"/4 点"+
                    (frame.settings.tool==ThermalTool.REGION?" · 区域有效 "+samples.regionValid+"/9 点 · H/L 范围：选区":" · H/L 范围：全画面"),15*unit,UiTheme.MUTED,contentWidth));
        }
        captions.add(snapshotCaption(inspectionScene.label+" · 表面估算 · 显示边界 28～40℃ · 精度未核验",15*unit,UiTheme.MUTED,contentWidth));
        captions.add(snapshotCaption("颜色表示相对温差 · "+distanceLabel(frame.settings),15*unit,UiTheme.MUTED,contentWidth));
        FusionImage fusion=shownFusion;
        captions.add(snapshotCaption(fusion!=null && fusion.rgbUsed?"RGB 仅辅助轮廓 · 手动对齐参数 · 改变距离需重新调整":"温度仅来自热成像设备",15*unit,UiTheme.MUTED,contentWidth));
        float captionHeight=32*unit; for(android.text.StaticLayout caption:captions) captionHeight+=caption.getHeight()+12*unit;
        int footer=Math.max(Math.round(242*unit),(int)Math.ceil(captionHeight));
        Bitmap result=Bitmap.createBitmap(width,header+imageHeight+footer,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(result); canvas.drawColor(UiTheme.BACKGROUND); Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(UiTheme.TEXT); paint.setTextSize(26*unit); canvas.drawText("Mobile IR",24*unit,34*unit,paint);
        paint.setTextSize(16*unit); paint.setColor(UiTheme.MUTED);
        String time=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.CHINA).format(new Date(frame.capturedAtWallMs>0?frame.capturedAtWallMs:System.currentTimeMillis()));
        canvas.drawText(UiStrings.text(this,time+(frozen!=null?" · 定格":"")),24*unit,64*unit,paint);
        canvas.drawBitmap(image,null,new Rect(0,header,width,header+imageHeight),paint);
        float y=header+imageHeight+16*unit;
        for(android.text.StaticLayout caption:captions) {
            canvas.save(); canvas.translate(24*unit,y); caption.draw(canvas); canvas.restore();
            y+=caption.getHeight()+12*unit;
        }
        return result;
    }
    private android.text.StaticLayout snapshotCaption(String source,float size,int color,int width) {
        android.text.TextPaint paint=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); paint.setTextSize(size); paint.setColor(color);
        String text=UiStrings.text(this,source);
        if(Build.VERSION.SDK_INT>=23) return android.text.StaticLayout.Builder.obtain(text,0,text.length(),paint,width).setIncludePad(false).setLineSpacing(0,1.15f).build();
        return new android.text.StaticLayout(text,paint,width,android.text.Layout.Alignment.ALIGN_NORMAL,1.15f,0,false);
    }
    private void export() {
        if(exporting) return; exporting=true;
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"cb360-diagnostic-"+System.currentTimeMillis()+".zip");
        try { startActivityForResult(intent,10); } catch(ActivityNotFoundException e) { exporting=false; Toast.makeText(this,UiStrings.text(MainActivity.this,"手机未提供文件保存界面"),Toast.LENGTH_LONG).show(); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==11) {
            Bitmap snapshot=pendingPhoto; pendingPhoto=null;
            if(snapshot==null) { photoBusy=false; updateCaptureControls(); return; }
            if(result!=RESULT_OK || data==null || data.getData()==null) { snapshot.recycle(); photoBusy=false; updateCaptureControls(); return; }
            android.net.Uri uri=data.getData(); new Thread(()->{
                String message; try(OutputStream output=getContentResolver().openOutputStream(uri)) { if(output==null || !snapshot.compress(Bitmap.CompressFormat.PNG,100,output)) throw new java.io.IOException("图片无法保存"); message="热成像照片已保存"; }
                catch(Exception e) { message="保存失败："+e.getMessage(); } finally { snapshot.recycle(); }
                String resultMessage=message; handler.post(()->{ photoBusy=false; updateCaptureControls(); Toast.makeText(this,UiStrings.text(MainActivity.this,resultMessage),Toast.LENGTH_LONG).show(); });
            },"cb360-photo").start();
        } else if(request==10) {
            if(result!=RESULT_OK || data==null || data.getData()==null) { exporting=false; startRgb(false); return; }
            android.net.Uri uri=data.getData(); new Thread(()->{
                String message; try(OutputStream output=getContentResolver().openOutputStream(uri)) { if(output==null) throw new java.io.IOException("保存位置无法打开"); log.export(output); message="诊断已保存"; }
                catch(Exception e) { message="导出失败："+e.getMessage(); }
                String resultMessage=message; handler.post(()->{ exporting=false; startRgb(false); Toast.makeText(this,UiStrings.text(MainActivity.this,resultMessage),Toast.LENGTH_LONG).show(); });
            },"cb360-export").start();
        }
    }
    @Override public void onConfigurationChanged(Configuration configuration) { super.onConfigurationChanged(configuration); updateBodyLayout(); syncDisplayOrientation(); root.requestApplyInsets(); if(expanded!=null) { expanded.resize(); renderExpanded(); } if(fusionControls!=null) { fusionControls.resize(); fusionControls.requestApplyInsets(); } }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("manual-disconnected",manualDisconnected); state.putInt("denied-device-id",deniedDeviceId);
        state.putParcelable("requested-device",requestedDevice); state.putString("requested-token",requestedToken); state.putInt("permission-serial",permissionSerial);
        state.putParcelable("pending-device",pendingDevice!=null?pendingDevice:session!=null && session.isRunning() && !manualDisconnected?session.device:null);
        state.putParcelable("queued-usb-launch",queuedUsbLaunch); super.onSaveInstanceState(state);
    }
    @Override protected void onResume() { super.onResume(); resumed=true; if(languageChanging) return; rgbAttempted=false; syncDisplayOrientation(); consumeUsbLaunch(); startPending(); requestConnect(false); startRgb(false); handler.removeCallbacks(refresh); preview.removeCallbacks(refresh); handler.post(refresh); }
    @Override protected void onPause() { resumed=false; handler.removeCallbacks(refresh); preview.removeCallbacks(refresh); stopRgb(); fusionSettings=fusionSettings.confirmed(false); if(fusionControls!=null) fusionControls.setRegistrationConfirmed(false); stopSession(true); super.onPause(); }
    @Override protected void onDestroy() { stopRgb(); if(session!=null) session.stop(); dismissPanel();  if(alignmentDialog!=null) alignmentDialog.dismiss(); if(expanded!=null) expanded.dismiss(); unregisterReceiver(permissionReceiver); unregisterReceiver(usbReceiver); if(pendingPhoto!=null) { pendingPhoto.recycle(); pendingPhoto=null; } super.onDestroy(); }
    private TextView text(String value,int size,int color) { TextView view=new TextView(this); view.setText(UiStrings.text(MainActivity.this,value)); view.setTextSize(size); view.setTextColor(color); return view; }
    private Button button(String value) { Button button=new Button(this); button.setText(UiStrings.text(MainActivity.this,value)); button.setTextSize(15); button.setAllCaps(false); button.setMinHeight(dp(48)); button.setMinimumHeight(dp(48)); button.setMinimumWidth(dp(48)); button.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{UiTheme.TEXT,0xff6f8596})); button.setBackground(background(UiTheme.CONTROL,12)); button.setPadding(dp(10),0,dp(10),0); return button; }
    private GradientDrawable background(int color,int radius) { GradientDrawable shape=new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(radius)); return shape; }
    private void add(LinearLayout parent,View view,int top,int bottom) { LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2); params.topMargin=dp(top); params.bottomMargin=dp(bottom); parent.addView(view,params); }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
