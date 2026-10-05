package com.zane.cb360;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.content.res.Configuration;
import android.os.Build;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Full preview shares the main header, frame guards and three workspace actions. */
public final class ExpandedPreview extends Dialog {
    private final Activity activity;
    private final ThermalView image;
    private final ThermalSurface thermalSurface;
    private final ThermalHeader header;
    private final LinearLayout root,workspace,actions;
    private final ThermalViewport camera;
    private final FrameLayout actionHost;
    private final ScrollView actionScroll,headerHost;
    private final CameraButton freeze,photo,appearanceButton,calibration;
    private int rotation=-1;
    private boolean layoutReady,railLayout,landscapeLayout,frozen;
    private int layoutDisplay=-1,layoutWidth=-1;
    private int safeLeft,safeTop,safeRight,safeBottom;
    private TemperatureProfile profile=TemperatureProfile.OBJECT;
    private InspectionScene inspectionScene=InspectionScene.OBJECT;
    private boolean fixedTemperature=true;
    private boolean adaptiveRainbow;

    public ExpandedPreview(Activity activity,ThermalView.PointListener pointListener,ThermalView.RegionListener regionListener,
                           Runnable measure,Runnable appearance,Runnable settings,Runnable switchScene,Runnable calibrate,Runnable toggleFreeze,Runnable savePhoto,Runnable measureTools) {
        super(activity,android.R.style.Theme_Material_NoActionBar); this.activity=activity;
        root=new LinearLayout(activity); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(8),dp(4),dp(8),dp(4)); root.setBackgroundColor(UiTheme.BACKGROUND);
        header=new ThermalHeader(activity,measure,switchScene,settings); header.setCloseAction(this::dismiss);
        headerHost=new ScrollView(activity); headerHost.setVerticalScrollBarEnabled(false); headerHost.addView(header,new FrameLayout.LayoutParams(-1,-2)); root.addView(headerHost,new LinearLayout.LayoutParams(-1,-2));
        workspace=new LinearLayout(activity); root.addView(workspace,new LinearLayout.LayoutParams(-1,0,1));
        camera=new ThermalViewport(activity); workspace.addView(camera,new LinearLayout.LayoutParams(-1,0,1));
        image=new ThermalView(activity); image.listener=pointListener; image.regionListener=regionListener; thermalSurface=new ThermalSurface(activity,image);
        camera.addView(thermalSurface,new FrameLayout.LayoutParams(-1,-1));
        actions=new LinearLayout(activity); actions.setGravity(Gravity.CENTER);
        CameraButton tools=new CameraButton(activity,CameraButton.Icon.POINT,"","测量工具与详情");
        appearanceButton=new CameraButton(activity,CameraButton.Icon.PALETTE,"","图像与摄像头设置，叠加已关");
        photo=new CameraButton(activity,CameraButton.Icon.PHOTO,"","拍照保存当前热成像"); freeze=new CameraButton(activity,CameraButton.Icon.FREEZE,"","定格当前热成像");
        photo.setFloating(true); freeze.setPrimaryAction(true);
        FrameLayout.LayoutParams photoParams=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.LEFT|Gravity.BOTTOM);
        photoParams.leftMargin=dp(8); photoParams.bottomMargin=dp(8); camera.addView(photo,photoParams);
        calibration=new CameraButton(activity,CameraButton.Icon.NUC,"","检查快速校正，必要时执行完整校正"); calibration.setFloating(true);
        FrameLayout.LayoutParams calibrationParams=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.RIGHT|Gravity.BOTTOM);
        calibrationParams.rightMargin=dp(8); calibrationParams.bottomMargin=dp(8); camera.addView(calibration,calibrationParams);
        camera.setFloatingActions(image,photo,calibration);
        actions.addView(tools); actions.addView(freeze); actions.addView(appearanceButton);
        tools.setOnClickListener(v->measureTools.run()); appearanceButton.setOnClickListener(v->appearance.run()); photo.setOnClickListener(v->savePhoto.run());
        freeze.setOnClickListener(v->toggleFreeze.run()); calibration.setOnClickListener(v->calibrate.run());
        actionHost=new FrameLayout(activity); actionScroll=new ScrollView(activity); actionScroll.setVerticalScrollBarEnabled(false);
        actionScroll.addView(actions,new FrameLayout.LayoutParams(-1,-2)); actionHost.addView(actionScroll,new FrameLayout.LayoutParams(-1,-1)); workspace.addView(actionHost);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{ if(r-l!=or-ol) updateLayout(); updateLandscapeRails(); });
        setScene(profile,true); setContentView(root); updateLayout();
        if(Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            safeLeft=bars.left; safeTop=bars.top; safeRight=bars.right; safeBottom=bars.bottom;
            updateRootPadding(); updateLandscapeRails(); return insets;
        }); else getWindow().getDecorView().setSystemUiVisibility(0);
    }
    public void open() { show(); resize(); }
    public void setPalette(ThermalPalette value) {}
    public void setTemperatureScale(boolean fixed) { fixedTemperature=fixed; }
    public void setAdaptiveScale(boolean enabled,AdaptiveRainbow.Result colors) { adaptiveRainbow=enabled; }
    public void setScene(TemperatureProfile value,boolean fixed) {
        profile=value; fixedTemperature=fixed;
        header.setScene(inspectionScene.label,"当前场景："+inspectionScene.label+"，打开图像设置");
    }
    public void setInspectionScene(InspectionScene value) {
        if(value==null)throw new IllegalArgumentException("使用场景缺失");inspectionScene=value;setScene(value.profile,fixedTemperature);
    }
    public void setReadings(String surround,String high,String low) { header.setReadings(surround,high,low); }
    /** Compatibility for callers still using the previous combined summary. */
    public void setSecondary(String value) {
        if(value==null) { setReadings("— ℃","— ℃","— ℃"); return; }
        int high=value.indexOf("　高 "),low=value.indexOf("　低 ");
        if(high>=0 && low>high) setReadings(value.substring(0,high).replace("周边均温 ","").replace("　","").trim(),value.substring(high+3,low).trim(),value.substring(low+3).trim());
        else setReadings(value,"— ℃","— ℃");
    }
    public void setPanelOpen(boolean open) { header.setCompact(open); }
    public void setTool(ThermalTool value) { header.setAverageLabel(value==ThermalTool.FACE?"人脸方框有效像素均温":"周边有效点均温"); image.setTool(value); }
    public void setExtremumValues(boolean value) { image.setExtremumValues(value); }
    /** Reflects the overlay switch in the combined image and camera entry. */
    public void setCameraEnabled(boolean enabled) {
        appearanceButton.setSelected(enabled);
        appearanceButton.setContentDescription(UiStrings.text(getContext(),enabled?"图像与摄像头设置，叠加已开":"图像与摄像头设置，叠加已关"));
    }
    public void setRgbEnabled(boolean enabled) { setCameraEnabled(enabled); }
    public void setFrozen(boolean frozen) {
        this.frozen=frozen;
        freeze.setLabel("",frozen?CameraButton.Icon.LIVE:CameraButton.Icon.FREEZE); freeze.setSelected(frozen);
        freeze.setContentDescription(UiStrings.text(getContext(),frozen?"恢复实时热成像":"定格当前热成像")); image.setInteractionEnabled(!frozen);
    }
    public void setCaptureEnabled(boolean hasFrame,boolean notBusy) { freeze.setEnabled(hasFrame); photo.setEnabled(hasFrame && notBusy); }
    public void setCalibrationEnabled(boolean enabled) { calibration.setEnabled(enabled); }
    public void resize() { getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT); updateLayout(); root.requestApplyInsets(); }
    private void updateLayout() {
        boolean landscape=activity.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        int width=root.getWidth()>0?root.getWidth():activity.getResources().getDisplayMetrics().widthPixels;
        int display=activity.getWindowManager().getDefaultDisplay().getRotation();
        boolean rail=landscape || width<dp(256);
        if(layoutReady && railLayout==rail && landscapeLayout==landscape && layoutDisplay==display && layoutWidth==width) return;
        layoutReady=true; railLayout=rail; landscapeLayout=landscape; layoutDisplay=display; layoutWidth=width;
        updateRootPadding();
        header.setSideRail(landscape); headerHost.setFillViewport(landscape);
        root.setOrientation(landscape?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        headerHost.setLayoutParams(landscape?new LinearLayout.LayoutParams(dp(112),-1):new LinearLayout.LayoutParams(-1,-2));
        workspace.setLayoutParams(landscape?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        root.bringChildToFront(landscape && display==Surface.ROTATION_270?headerHost:workspace);
        workspace.bringChildToFront(landscape && display==Surface.ROTATION_270?camera:actionHost);
        workspace.setOrientation(rail?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        camera.setLayoutParams(rail?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        actionHost.setLayoutParams(rail?new LinearLayout.LayoutParams(dp(landscape?56:64),-1):new LinearLayout.LayoutParams(-1,dp(72)));
        actions.setOrientation(rail?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL); actionScroll.setFillViewport(true);
        for(int i=0;i<actions.getChildCount();i++) {
            View action=actions.getChildAt(i);
            action.setLayoutParams(rail?new LinearLayout.LayoutParams(-1,dp(landscape?56:64)):new LinearLayout.LayoutParams(0,dp(72),1));
        }
        image.setCompact(rail);
        updateLandscapeRails();
    }
    private void updateRootPadding() {
        boolean landscape=activity.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        int horizontal=landscape?0:dp(8),vertical=landscape?0:dp(4);
        root.setPadding(horizontal+safeLeft,vertical+safeTop,horizontal+safeRight,vertical+safeBottom);
    }
    private void updateLandscapeRails() {
        if(activity.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_LANDSCAPE) return;
        int width=root.getWidth()-root.getPaddingLeft()-root.getPaddingRight(),height=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        if(width<=0 || height<=0) return;
        int readingWidth=Math.max(dp(88),Math.min(dp(112),width-image.widthToFillHeight(height)-dp(56)));
        ViewGroup.LayoutParams params=headerHost.getLayoutParams();
        if(params.width!=readingWidth) { params.width=readingWidth; headerHost.setLayoutParams(params); }
    }
    public void render(ThermalProcessor.Frame frame,String temperature,String status,int degrees) { render(frame,temperature,status,degrees,null); }
    public void render(ThermalProcessor.Frame frame,String temperature,String status,int degrees,FusionImage fusion) {
        if(frame!=null) { setScene(frame.settings.temperatureProfile,false); header.setAverageLabel(frame.settings.tool==ThermalTool.FACE?"人脸方框有效像素均温":"周边有效点均温"); }
        if(rotation!=degrees) { rotation=degrees; image.setThermalRotation(degrees); thermalSurface.setRotation(degrees); }
        image.show(frame,fusion);
        if(frame==null) thermalSurface.showWaiting(status); else thermalSurface.show(frame,frozen);
        boolean available=frame!=null && frame.canShowMeasurements();
        header.setPrimary(TemperatureReadout.primary(frame),frame==null?"测点 / 表面估算":(frozen?"已定格 · ":"")+(frame.settings.tool==ThermalTool.FACE?"人脸方框 · 表面均温":frame.settings.tool==ThermalTool.SURROUND?"周边有效点均温":frame.settings.tool==ThermalTool.REGION?"区域有效点均温":"测点 / 表面估算"));
        if(!available) setReadings("—","—","—");
        header.setNotice(frame==null?"等待设备":!available?frame.automation==null?"温度不可用":frame.automation.statusLabel:
                frame.measurements!=null && frame.measurements.face!=null?TemperatureReadout.faceNotice(frame):
                fusion!=null && fusion.mode!=FusionSettings.Mode.THERMAL && !fusion.rgbUsed?"RGB 暂不可用":
                TemperatureReadout.primary(frame).startsWith(">")?"目标温度高于显示上限":TemperatureReadout.primary(frame).startsWith("<")?"目标温度低于显示下限":"");
    }
    public Bitmap snapshotBitmap() { return thermalSurface.snapshotBitmap(); }
    private int dp(int value) { return Math.round(value*activity.getResources().getDisplayMetrics().density); }
}
