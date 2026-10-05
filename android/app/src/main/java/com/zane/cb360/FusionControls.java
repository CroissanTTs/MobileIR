package com.zane.cb360;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Full-screen live registration workspace. Temperature/ROI touches stay in the normal preview. */
final class FusionControls extends LinearLayout {
    interface Listener { void changed(FusionSettings value); }
    private enum Source { THERMAL,RGB,OVERLAY }
    private FusionSettings value;
    private final Listener listener;
    private final LinearLayout body,controls,adjustment,zoom;
    private final ControlViewport controlViewport;
    private final AlignmentImage image;
    private final TextView cameraState,hint,scaleLabel,title;
    private final Button coincide,retryCamera,smaller,larger;
    private final SeekBar scale;
    private final SourceTile[] sources=new SourceTile[3];
    private final AlignmentJoystick joystick;
    private long pairedThermalAt=-1,pairedRgbAt=-1;
    private Bitmap thermalBitmap,rgbBitmap,overlayBitmap;
    private FusionMath.Rgb rgb;
    private int thermalRotation=90,displayDegrees,layoutOrientation=-1;
    private Source source=Source.OVERLAY;
    private boolean paired,rgbAvailable,thermalPicked,rgbPicked;
    private double thermalU=.5,thermalV=.5,rgbU=.5,rgbV=.5;
    FusionControls(Context context,FusionSettings initial,String cameraStatus,Listener listener,Runnable retry,Runnable close) {
        super(context); value=initial.confirmed(false); this.listener=listener;
        setOrientation(VERTICAL); setBackgroundColor(UiTheme.BACKGROUND);
        LinearLayout heading=new LinearLayout(context); heading.setGravity(Gravity.CENTER_VERTICAL); heading.setPadding(dp(8),dp(4),dp(8),dp(4));
        Button back=button("返回"); back.setContentDescription(UiStrings.text(getContext(),"返回热成像，保留当前镜头对齐参数"));
        back.setOnClickListener(v->{ stopInteraction(); close.run(); }); heading.addView(back,new LayoutParams(dp(56),dp(48)));
        LinearLayout headingText=new LinearLayout(context); headingText.setOrientation(VERTICAL); headingText.setPadding(dp(8),0,dp(6),0);
        title=text("双镜头对齐",16,UiTheme.TEXT); headingText.addView(title,new LayoutParams(-1,-2));
        cameraState=text(cameraStatus,12,UiTheme.MUTED); cameraState.setMaxLines(2); cameraState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        headingText.addView(cameraState,new LayoutParams(-1,-2)); heading.addView(headingText,new LayoutParams(0,-2,1));
        Button more=button("高级对齐"); heading.addView(more,new LayoutParams(dp(80),dp(48))); more.setOnClickListener(v->advancedAlignment());
        addView(heading,new LayoutParams(-1,-2));

        body=new LinearLayout(context); body.setOrientation(VERTICAL); addView(body,new LayoutParams(-1,0,1));
        FrameLayout preview=new FrameLayout(context); body.addView(preview,new LayoutParams(-1,0,1));
        image=new AlignmentImage(context); preview.addView(image,new FrameLayout.LayoutParams(-1,-1));
        HorizontalScrollView sourceScroll=new HorizontalScrollView(context); sourceScroll.setFillViewport(true); sourceScroll.setHorizontalScrollBarEnabled(false);
        sourceScroll.setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),UiTheme.background(context,UiTheme.SURFACE,10),null));
        LinearLayout sourceRow=new LinearLayout(context);
        String[] names={"热像 · T1","RGB · R1","叠加"};
        for(Source type:Source.values()) {
            SourceTile tile=new SourceTile(context,type,names[type.ordinal()]); sources[type.ordinal()]=tile;
            sourceRow.addView(tile,new LayoutParams(dp(64),dp(48),1));
            tile.setOnClickListener(v->{ stopInteraction(); source=type; updateHint(); invalidateImages(); });
        }
        sourceScroll.addView(sourceRow,new FrameLayout.LayoutParams(-1,-2));
        FrameLayout.LayoutParams sourceParams=new FrameLayout.LayoutParams(-1,dp(48),Gravity.TOP);
        sourceParams.setMargins(dp(8),dp(8),dp(8),0); preview.addView(sourceScroll,sourceParams);

        adjustment=new LinearLayout(context); adjustment.setGravity(Gravity.CENTER); adjustment.setPadding(dp(12),dp(8),dp(12),dp(8));
        adjustment.setBackgroundColor(UiTheme.SURFACE);
        controlViewport=new ControlViewport(context); controlViewport.setVerticalScrollBarEnabled(false);
        controlViewport.addView(adjustment,new FrameLayout.LayoutParams(-1,-2)); body.addView(controlViewport,new LayoutParams(-1,-2));
        controls=new LinearLayout(context); controls.setOrientation(VERTICAL); controls.setGravity(Gravity.CENTER_VERTICAL);
        hint=text("轻推细调 · 推远快移 · 松手停止",12,UiTheme.MUTED); hint.setMaxLines(3); controls.addView(hint,new LayoutParams(-1,-2));
        LinearLayout helperButtons=new LinearLayout(context);
        retryCamera=button("重试相机"); retryCamera.setContentDescription(UiStrings.text(getContext(),"重新启动所选手机摄像头"));
        retryCamera.setOnClickListener(v->{ stopInteraction(); retry.run(); });
        coincide=button("同点重合"); coincide.setContentDescription(UiStrings.text(getContext(),"将选中的热像T1与RGB的R1重合，立即保留参数"));
        helperButtons.addView(retryCamera,new LayoutParams(0,dp(48),1)); helperButtons.addView(coincide,new LayoutParams(0,dp(48),1));
        LayoutParams helperParams=new LayoutParams(-1,-2); helperParams.topMargin=dp(4); controls.addView(helperButtons,helperParams);

        joystick=new AlignmentJoystick(context,new AlignmentJoystick.Listener() {
            @Override public void started() { image.cancelDrag(); source=Source.OVERLAY; updateHint(); invalidateImages(); }
            @Override public boolean move(double dx,double dy) {
                if(!freshPair()) { paired=false; updateControls(); updateHint(); return false; }
                if(dx!=0 || dy!=0) {
                    DisplayOrientation orientation=new DisplayOrientation(thermalRotation);
                    double[] delta=FusionAlignmentMath.screenDelta(dx,dy,orientation.width(),orientation.height(),FusionMath.naturalDisplayTurn(displayDegrees,value.facing));
                    FusionControls.this.move(value.offsetX+delta[0],value.offsetY+delta[1]);
                }
                return true;
            }
        });
        zoom=new LinearLayout(context); zoom.setOrientation(VERTICAL); zoom.setGravity(Gravity.CENTER_VERTICAL);
        scaleLabel=text("",14,UiTheme.TEXT); zoom.addView(scaleLabel,new LayoutParams(-1,-2));
        LinearLayout zoomRow=new LinearLayout(context); zoomRow.setGravity(Gravity.CENTER_VERTICAL);
        smaller=button("−"); larger=button("＋"); smaller.setContentDescription(UiStrings.text(getContext(),"RGB缩小0.01倍")); larger.setContentDescription(UiStrings.text(getContext(),"RGB放大0.01倍"));
        zoomRow.addView(smaller,new LayoutParams(dp(48),dp(48)));
        scale=new SeekBar(context); scale.setProgressTintList(ColorStateList.valueOf(UiTheme.ACCENT)); scale.setThumbTintList(ColorStateList.valueOf(UiTheme.ACCENT));
        scale.setMax(350); scale.setProgress(Math.round((value.scale-.5f)*100)); scale.setContentDescription(UiStrings.text(getContext(),"RGB缩放，实时更新"));
        zoomRow.addView(scale,new LayoutParams(0,dp(48),1)); zoomRow.addView(larger,new LayoutParams(dp(48),dp(48))); zoom.addView(zoomRow,new LayoutParams(-1,dp(48)));
        TextView retention=text("调整即时保留 · 返回继续观察",12,UiTheme.MUTED); retention.setGravity(Gravity.CENTER); zoom.addView(retention,new LayoutParams(-1,-2));
        scale.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar v,int p,boolean user) {
                if(!user) return;
                if(freshPair()) align(value.offsetX,value.offsetY,.5f+p/100f,value.extraRotation,value.mirror);
                else { updateControls(); updateHint(); }
            }
            @Override public void onStartTrackingTouch(SeekBar v) { stopInteraction(); source=Source.OVERLAY; updateHint(); invalidateImages(); }
            @Override public void onStopTrackingTouch(SeekBar v) {}
        });
        smaller.setOnClickListener(v->{ stopInteraction(); if(freshPair()) setScale(Math.max(.5f,value.scale-.01f)); });
        larger.setOnClickListener(v->{ stopInteraction(); if(freshPair()) setScale(Math.min(4,value.scale+.01f)); });
        coincide.setOnClickListener(v->{
            stopInteraction(); if(!freshPair() || !thermalPicked || !rgbPicked) return;
            double[] point=rgbDisplay(); double[] shift=FusionAlignmentMath.screenDelta(thermalU-point[0],thermalV-point[1],1,1,FusionMath.naturalDisplayTurn(displayDegrees,value.facing));
            move(value.offsetX+shift[0],value.offsetY+shift[1]); source=Source.OVERLAY; updateHint(); invalidateImages();
        });
        adjustment.addView(controls); adjustment.addView(joystick); adjustment.addView(zoom);
        updateControls(); resize(); invalidateImages();
    }
    private void stopInteraction() { if(joystick!=null) joystick.cancelMotion(); if(image!=null) image.cancelDrag(); }
    void resize() {
        stopInteraction();
        boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
        layoutOrientation=getResources().getConfiguration().orientation;
        adjustment.setOrientation(landscape?HORIZONTAL:VERTICAL);
        controls.setGravity(landscape?Gravity.CENTER_VERTICAL:Gravity.CENTER);
        hint.setGravity(landscape?Gravity.START:Gravity.CENTER);
        LayoutParams left=landscape?new LayoutParams(0,-2,1):new LayoutParams(-1,-2); left.setMargins(0,0,landscape?dp(12):0,landscape?0:dp(6)); controls.setLayoutParams(left);
        joystick.setLayoutParams(new LayoutParams(dp(128),dp(128)));
        LayoutParams right=landscape?new LayoutParams(0,-2,1):new LayoutParams(-1,-2); right.setMargins(landscape?dp(12):0,landscape?0:dp(6),0,0); zoom.setLayoutParams(right);
        scaleLabel.setGravity(landscape?Gravity.START:Gravity.CENTER);
        controlViewport.requestLayout();
    }
    void show(ThermalProcessor.Frame frame,FusionMath.Rgb nextRgb,FusionImage fusion,int rotation,int display) {
        if(displayDegrees!=display || thermalRotation!=rotation) { joystick.cancelMotion(); image.cancelDrag(); thermalPicked=rgbPicked=false; thermalU=thermalV=rgbU=rgbV=.5; }
        boolean wasPaired=paired;
        thermalRotation=rotation; displayDegrees=display;
        long now=SystemClock.elapsedRealtime();
        RgbPreview.Result preview=RgbPreview.render(nextRgb,rotation,display,value,now);
        rgbAvailable=preview!=null; rgb=rgbAvailable?nextRgb:null;
        if(rgbAvailable) rgbBitmap=bitmap(rgbBitmap,preview.width,preview.height,preview.pixels);
        else { recycle(rgbBitmap); rgbBitmap=null; }
        paired=frame!=null && rgbAvailable && fusion!=null && fusion.rgbUsed && fusion.rotation==rotation
                && frame.settings.rotation==rotation && sameGeometry(fusion.settings,value)
                && fusion.thermalTime==frame.time && fusion.rgbTime==nextRgb.time
                && now>=frame.time && now-frame.time<=1500 && Math.abs(frame.time-nextRgb.time)<=FusionMath.MAX_PAIR_DIFFERENCE_MS;
        pairedThermalAt=paired?frame.time:-1; pairedRgbAt=paired?nextRgb.time:-1;
        if(frame==null) {
            recycle(thermalBitmap); recycle(overlayBitmap); thermalBitmap=overlayBitmap=null;
            thermalPicked=rgbPicked=false; thermalU=thermalV=rgbU=rgbV=.5;
        } else {
            DisplayOrientation o=new DisplayOrientation(rotation); thermalBitmap=bitmap(thermalBitmap,o.width(),o.height(),o.rotatePixels(frame.pixels));
            overlayBitmap=paired?bitmap(overlayBitmap,fusion.width,fusion.height,fusion.pixels):bitmap(overlayBitmap,o.width(),o.height(),o.rotatePixels(frame.pixels));
        }
        if(!paired) { stopInteraction(); value=value.confirmed(false); if(wasPaired) thermalPicked=rgbPicked=false; }
        updateControls(); updateHint(); invalidateImages();
    }
    /** Select the standalone camera source; no pairing or registration is implied. */
    public void showRgbPreview() { stopInteraction(); source=Source.RGB; updateHint(); invalidateImages(); }
    void setCameraStatus(String status) { cameraState.setText(UiStrings.text(getContext(),status)); }
    void setRegistrationConfirmed(boolean aligned) { value=value.confirmed(aligned && freshPair()); updateControls(); }
    private void setScale(float zoom) { scale.setProgress(Math.round((zoom-.5f)*100)); align(value.offsetX,value.offsetY,zoom,value.extraRotation,value.mirror); }
    private boolean freshPair() {
        long now=SystemClock.elapsedRealtime();
        return paired && now>=pairedThermalAt && now-pairedThermalAt<=1500 && now>=pairedRgbAt && now-pairedRgbAt<=FusionMath.MAX_RGB_AGE_MS && Math.abs(pairedThermalAt-pairedRgbAt)<=FusionMath.MAX_PAIR_DIFFERENCE_MS;
    }
    private void move(double x,double y) { if(!freshPair()) return; float[] offset=FusionAlignmentMath.clampOffsets(x,y); if(offset[0]==value.offsetX && offset[1]==value.offsetY) return; align(offset[0],offset[1],value.scale,value.extraRotation,value.mirror); }
    private void align(float x,float y,float zoom,int turn,boolean mirror) { apply(value.withAlignment(x,y,zoom,turn,mirror)); }
    private void apply(FusionSettings next) { value=next.confirmed(false); updateControls(); listener.changed(value); invalidateImages(); }
    private void updateControls() {
        boolean ready=freshPair();
        scaleLabel.setText(UiStrings.text(getContext(),String.format(Locale.CHINA,"缩放可见光 %.2f×",value.scale)));
        scale.setProgress(Math.round((value.scale-.5f)*100)); scale.setEnabled(ready);
        joystick.setEnabled(ready); smaller.setEnabled(ready); larger.setEnabled(ready);
        coincide.setEnabled(ready && thermalPicked && rgbPicked);
        coincide.setVisibility(thermalPicked && rgbPicked?VISIBLE:GONE);
        retryCamera.setVisibility(rgbAvailable?GONE:VISIBLE);
    }
    private void updateHint() {
        hint.setText(UiStrings.text(getContext(),!freshPair()?rgbAvailable?thermalBitmap==null?"可见光已就绪；等待热像配对":"两帧未及时配对，暂不能移动":
                "等待可见光，可重试相机；热像继续工作":source==Source.THERMAL?"手机与目标静止，点选青色T1":
                source==Source.RGB?"保持静止，点选对应的橙色R1":thermalPicked && rgbPicked?"同点重合后，核对整个轮廓":
                "轻推细调 · 推远快移 · 松手停止"));
    }
    private static boolean sameGeometry(FusionSettings a,FusionSettings b) {
        return a!=null && a.mode==b.mode && a.mix==b.mix && a.offsetX==b.offsetX && a.offsetY==b.offsetY
                && a.scale==b.scale && a.extraRotation==b.extraRotation && a.mirror==b.mirror;
    }
    private double[] rgbDisplay() { return rgb==null?new double[]{.5,.5}:FusionMath.rgbToDisplay(rgbU,rgbV,thermalRotation,displayDegrees,rgb,value); }
    void setCameraLabel(String label) { title.setText(UiStrings.text(getContext(),"对齐"+label.replace("摄像头","镜头"))); }
    private void advancedAlignment() {
        stopInteraction();
        String[] choices={"RGB 相对转 90°","水平翻转 RGB","重置此镜头对齐"};
        new android.app.AlertDialog.Builder(getContext()).setTitle(UiStrings.text(getContext(),"高级对齐")).setItems(UiStrings.texts(getContext(),choices),(dialog,index)->{
            if(index==0) align(value.offsetX,value.offsetY,value.scale,(value.extraRotation+90)%360,value.mirror);
            else if(index==1) align(value.offsetX,value.offsetY,value.scale,value.extraRotation,!value.mirror);
            else { thermalPicked=rgbPicked=false; thermalU=thermalV=rgbU=rgbV=.5; scale.setProgress(50); align(0,0,1,0,false); updateHint(); }
        }).setNegativeButton(UiStrings.text(getContext(),"关闭"),null).show();
    }

    private Bitmap bitmap(Bitmap current,int width,int height,int[] pixels) {
        if(current==null || current.getWidth()!=width || current.getHeight()!=height) { recycle(current); current=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888); }
        current.setPixels(pixels,0,width,0,0,width,height); return current;
    }
    private void releaseImages() { recycle(thermalBitmap); recycle(rgbBitmap); recycle(overlayBitmap); thermalBitmap=rgbBitmap=overlayBitmap=null; }
    private static void recycle(Bitmap bitmap) { if(bitmap!=null) bitmap.recycle(); }
    private void invalidateImages() { image.invalidate(); for(SourceTile tile:sources) tile.updateSelected(); }
    private Bitmap sourceBitmap(Source type) { return type==Source.THERMAL?thermalBitmap:type==Source.RGB?rgbBitmap:overlayBitmap; }
    private RectF fit(float width,float height) { DisplayOrientation o=new DisplayOrientation(thermalRotation); float factor=Math.min(width/o.width(),height/o.height()); float w=factor*o.width(),h=factor*o.height(); return new RectF((width-w)/2,(height-h)/2,(width+w)/2,(height+h)/2); }
    private void marker(Canvas canvas,Paint paint,RectF area,double u,double v,int color,String label) {
        if(u<0 || u>1 || v<0 || v>1) return;
        float x=area.left+(float)u*area.width(),y=area.top+(float)v*area.height(),r=dp(9); boolean thermal=color==0xff58ddd0;
        for(int i=0;i<2;i++) { paint.setColor(i==0?Color.BLACK:color); paint.setStrokeWidth(dp(i==0?4:2)); if(thermal) { canvas.drawLine(x-r,y,x+r,y,paint); canvas.drawLine(x,y-r,x,y+r,paint); } else { paint.setStyle(Paint.Style.STROKE); canvas.drawCircle(x,y,r+dp(3),paint); paint.setStyle(Paint.Style.FILL); } }
        paint.setTextSize(dp(12)); paint.setTextAlign(Paint.Align.LEFT); paint.setShadowLayer(dp(2),0,0,Color.BLACK); canvas.drawText(UiStrings.text(getContext(),label),Math.min(area.right-dp(52),Math.max(area.left,x+dp(15))),thermal?Math.max(area.top+dp(15),y-dp(13)):Math.min(area.bottom-dp(4),y+dp(25)),paint); paint.clearShadowLayer();
    }
    /** Leave space for the preview; a short window can scroll all adjustment controls. */
    private final class ControlViewport extends ScrollView {
        ControlViewport(Context context) { super(context); }
        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            if(MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED) { super.onMeasure(widthSpec,heightSpec); return; }
            boolean landscape=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE;
            int available=MeasureSpec.getSize(heightSpec);
            int limit=Math.min(dp(landscape?168:320),Math.max(1,Math.round(available*.55f)));
            super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
        }
    }
    private final class AlignmentImage extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF area=new RectF();
        private float downX,downY; private float startX,startY; private boolean touching,moved;
        AlignmentImage(Context context) { super(context); setContentDescription(UiStrings.text(getContext(),"对齐预览。切到热像或RGB后点选同一物体特征；拖动调整RGB位置")); }
        void cancelDrag() { touching=false; }
        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(UiTheme.BACKGROUND); area.set(fit(getWidth(),getHeight())); Bitmap picture=sourceBitmap(source); paint.setFilterBitmap(true);
            if(picture!=null) canvas.drawBitmap(picture,null,area,paint);
            else { paint.setTextSize(dp(15)); paint.setColor(0xffbdd0df); paint.setTextAlign(Paint.Align.CENTER); canvas.drawText(UiStrings.text(getContext(),source==Source.RGB?"等待手机摄像头":"等待 CB360 热像"),getWidth()/2f,getHeight()/2f,paint); }
            if(thermalBitmap!=null && source!=Source.RGB) marker(canvas,paint,area,thermalU,thermalV,0xff58ddd0,thermalPicked?"T1 热像":"热像参考");
            if(paired && source!=Source.THERMAL) { double[] p=rgbDisplay(); marker(canvas,paint,area,p[0],p[1],0xffffae61,rgbPicked?"R1 RGB":"RGB参考"); }
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            int action=event.getActionMasked(); if(thermalBitmap==null || area.width()<=0 || area.height()<=0) return false;
            if(action==MotionEvent.ACTION_DOWN) { joystick.cancelMotion(); if(!area.contains(event.getX(),event.getY()) || (source!=Source.THERMAL && !freshPair())) return false; touching=true; moved=false; downX=event.getX(); downY=event.getY(); startX=value.offsetX; startY=value.offsetY; return true; }
            if(!touching) return false;
            if(action==MotionEvent.ACTION_POINTER_DOWN || action==MotionEvent.ACTION_POINTER_UP || (source!=Source.THERMAL && !freshPair())) { cancelDrag(); return true; }
            if(action==MotionEvent.ACTION_MOVE) {
                if(Math.hypot(event.getX()-downX,event.getY()-downY)>ViewConfiguration.get(getContext()).getScaledTouchSlop()) moved=true;
                if(moved && freshPair() && source!=Source.THERMAL) { double[] delta=FusionAlignmentMath.screenDelta(event.getX()-downX,event.getY()-downY,area.width(),area.height(),FusionMath.naturalDisplayTurn(displayDegrees,value.facing)); move(startX+delta[0],startY+delta[1]); }
                return true;
            }
            if(action==MotionEvent.ACTION_UP) {
                touching=false;
                if(!moved && area.contains(event.getX(),event.getY())) {
                    double u=(event.getX()-area.left)/area.width(),v=(event.getY()-area.top)/area.height();
                    if(source==Source.THERMAL) { thermalU=u; thermalV=v; thermalPicked=true; }
                    else if(source==Source.RGB && freshPair()) { double[] raw=FusionMath.displayToRgb(u,v,thermalRotation,displayDegrees,rgb,value); if(raw[0]>=0 && raw[0]<=1 && raw[1]>=0 && raw[1]<=1) { rgbU=raw[0]; rgbV=raw[1]; rgbPicked=true; } }
                    updateControls(); updateHint(); invalidateImages();
                }
                performClick(); return true;
            }
            if(action==MotionEvent.ACTION_CANCEL) { cancelDrag(); return true; } return true;
        }
        @Override public boolean performClick() { super.performClick(); return true; }
    }
    private final class SourceTile extends Button {
        private final Source type;
        SourceTile(Context context,Source type,String label) {
            super(context); this.type=type; setText(UiStrings.text(getContext(),label)); setAllCaps(false); setSingleLine(true); setTextSize(13);
            setMinimumWidth(dp(48)); setMinWidth(dp(48)); setMinimumHeight(dp(48)); setMinHeight(dp(48)); setPadding(dp(4),0,dp(4),0);
            setContentDescription(UiStrings.text(getContext(),type==Source.THERMAL?"查看热像并选T1参考点":type==Source.RGB?"查看实际可见光并选R1参考点":"查看叠加并拖动可见光"));
            setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),UiTheme.background(context,UiTheme.SURFACE,8),null));
        }
        void updateSelected() {
            boolean selected=source==type;
            if(isSelected()!=selected) {
                setSelected(selected); setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),UiTheme.background(getContext(),selected?UiTheme.SELECTED:UiTheme.SURFACE,8),null));
            }
            setTextColor(type==Source.THERMAL?UiTheme.ACCENT:type==Source.RGB?0xffffae61:UiTheme.TEXT);
        }
    }
    private TextView text(String value,int size,int color) { TextView text=new TextView(getContext()); text.setText(UiStrings.text(getContext(),value)); text.setTextSize(size); text.setTextColor(color); return text; }
    private Button button(String text) { Button button=new Button(getContext()); button.setText(UiStrings.text(getContext(),text)); button.setAllCaps(false); button.setTextSize(13); button.setMinHeight(dp(48)); button.setMinimumWidth(dp(48)); button.setPadding(dp(3),0,dp(3),0); button.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{UiTheme.TEXT,UiTheme.MUTED})); button.setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),UiTheme.background(getContext(),UiTheme.CONTROL,8),null)); return button; }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    @Override public void onWindowFocusChanged(boolean focused) { if(!focused) stopInteraction(); super.onWindowFocusChanged(focused); }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { stopInteraction(); super.onSizeChanged(w,h,oldW,oldH); }
    @Override protected void onDetachedFromWindow() { stopInteraction(); releaseImages(); rgb=null; paired=rgbAvailable=false; pairedThermalAt=pairedRgbAt=-1; super.onDetachedFromWindow(); }
}
