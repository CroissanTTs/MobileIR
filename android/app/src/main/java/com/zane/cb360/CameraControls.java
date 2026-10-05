package com.zane.cb360;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Main-thread camera options. State rendering never starts a camera or changes registration. */
final class CameraControls extends LinearLayout {
    interface Listener {
        void enabled(boolean enabled);
        void mode(FusionSettings.Mode mode);
        void mix(int mix);
    }

    private final Listener listener;
    private final Switch cameraSwitch;
    private final Button blend,edges,alignButton,retryButton;
    private final TextView lensLabel;
    private final TextView strength,statusText,frontHint;
    private final SeekBar mixSlider;
    private final LinearLayout footer;
    private CameraLens selectedLens=CameraLens.BACK;
    private FusionSettings.Mode selectedEffect=FusionSettings.Mode.BLEND;
    private boolean updating;

    CameraControls(Context context,Listener listener,Runnable align,Runnable retry,Runnable close) {
        this(context,listener,align,retry,close,false);
    }
    CameraControls(Context context,Listener listener,Runnable align,Runnable retry,Runnable close,boolean embedded) {
        super(context);
        this.listener=listener;
        setOrientation(VERTICAL); setBackgroundColor(UiTheme.PANEL);

        LinearLayout header=new LinearLayout(context); header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8),0,dp(8),0); header.setBackgroundColor(UiTheme.SURFACE);
        TextView title=text("打开摄像头",15,UiTheme.TEXT); title.setTypeface(Typeface.DEFAULT,Typeface.BOLD); title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title,new LayoutParams(0,dp(56),1));

        cameraSwitch=new Switch(context); cameraSwitch.setText(UiStrings.text(getContext(),"")); cameraSwitch.setTextSize(14);
        cameraSwitch.setTextColor(UiTheme.TEXT); cameraSwitch.setContentDescription(UiStrings.text(getContext(),"手机摄像头开关"));
        cameraSwitch.setPadding(dp(4),0,dp(4),0); cameraSwitch.setMinimumWidth(dp(48)); cameraSwitch.setMinimumHeight(dp(48));
        if(cameraSwitch.getThumbDrawable()!=null) cameraSwitch.getThumbDrawable().mutate().setTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{UiTheme.ACCENT,UiTheme.MUTED}));
        if(cameraSwitch.getTrackDrawable()!=null) cameraSwitch.getTrackDrawable().mutate().setTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{UiTheme.SELECTED,UiTheme.STROKE}));
        cameraSwitch.setOnCheckedChangeListener((view,checked)->{ if(!updating) listener.enabled(checked); });
        header.addView(cameraSwitch,new LayoutParams(dp(64),dp(48)));
        CameraButton closeButton=new CameraButton(context,CameraButton.Icon.CLOSE,"","关闭设置面板，保持相机状态");
        closeButton.setOnClickListener(v->close.run()); if(!embedded) header.addView(closeButton,new LayoutParams(dp(48),dp(48)));
        addView(header,new LayoutParams(-1,dp(56)));

        ScrollView scroll=new ScrollView(context); scroll.setFillViewport(false); scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(context); body.setOrientation(VERTICAL); body.setPadding(dp(8),dp(4),dp(8),dp(12));
        if(embedded) addView(body,new LayoutParams(-1,-2)); else { scroll.addView(body,new ScrollView.LayoutParams(-1,-2)); addView(scroll,new LayoutParams(-1,0,1)); }

        lensLabel=text("后置摄像头 · 随场景切换",14,UiTheme.TEXT);lensLabel.setGravity(Gravity.CENTER_VERTICAL);
        lensLabel.setPadding(dp(8),0,dp(8),0);body.addView(lensLabel,new LayoutParams(-1,dp(48)));

        blend=button("透明叠加"); edges=button("轮廓描边");
        blend.setOnClickListener(v->{ if(!updating && selectedEffect!=FusionSettings.Mode.BLEND) listener.mode(FusionSettings.Mode.BLEND); });
        edges.setOnClickListener(v->{ if(!updating && selectedEffect!=FusionSettings.Mode.EDGES) listener.mode(FusionSettings.Mode.EDGES); });
        LayoutParams effects=new LayoutParams(-1,dp(48)); effects.topMargin=dp(12);
        body.addView(segment(blend,edges),effects);

        strength=text("",14,UiTheme.TEXT); LayoutParams strengthParams=new LayoutParams(-1,-2); strengthParams.topMargin=dp(16);
        body.addView(strength,strengthParams);
        mixSlider=new SeekBar(context); mixSlider.setMax(100);
        mixSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar view,int progress,boolean user) {
                updateStrength(progress);
                if(user && !updating) listener.mix(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar view) {}
            @Override public void onStopTrackingTouch(SeekBar view) {}
        });
        body.addView(mixSlider,new LayoutParams(-1,dp(48)));

        statusText=text("",13,UiTheme.MUTED); statusText.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LayoutParams statusParams=new LayoutParams(-1,-2); statusParams.topMargin=dp(8); body.addView(statusText,statusParams);
        frontHint=text("前摄默认自然方向，不作自拍镜像；CB360 也需朝自己，再做双镜头对齐",13,UiTheme.MUTED);
        LayoutParams hintParams=new LayoutParams(-1,-2); hintParams.topMargin=dp(12); body.addView(frontHint,hintParams);
        retryButton=button("重试相机"); retryButton.setContentDescription(UiStrings.text(getContext(),"重试当前选中的手机摄像头"));
        retryButton.setOnClickListener(v->retry.run()); LayoutParams retryParams=new LayoutParams(-1,dp(48)); retryParams.topMargin=dp(12);
        body.addView(retryButton,retryParams);

        footer=new LinearLayout(context); footer.setPadding(dp(8),dp(8),dp(8),dp(8)); footer.setBackgroundColor(UiTheme.SURFACE);
        alignButton=button("双镜头对齐  ›"); alignButton.setContentDescription(UiStrings.text(getContext(),"打开双镜头对齐，调整位置与缩放"));
        alignButton.setOnClickListener(v->align.run()); footer.addView(alignButton,new LayoutParams(-1,dp(48)));
        addView(footer,new LayoutParams(-1,-2));
        setState(false,CameraLens.BACK,FusionSettings.Mode.BLEND,55,"手机摄像头未开启",false,false);
    }

    /** The image sheet pins this action while the less frequent camera options scroll. */
    View takeAlignmentFooter() {
        if(footer.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup)footer.getParent()).removeView(footer);
        return footer;
    }
    void scrollAlignmentFooter() {
        if(footer.getParent()==this)return;
        addView(takeAlignmentFooter(),new LayoutParams(-1,-2));
    }

    /** Render requested configuration and actual status on the main thread without invoking Listener. */
    void setState(boolean enabled,CameraLens lens,FusionSettings.Mode effect,int mix,String status,boolean canAlign,boolean canRetry) {
        boolean wasUpdating=updating; updating=true;
        try {
            selectedLens=lens==null?CameraLens.BACK:lens;
            selectedEffect=effect==FusionSettings.Mode.EDGES?FusionSettings.Mode.EDGES:FusionSettings.Mode.BLEND;
            cameraSwitch.setChecked(enabled);
            lensLabel.setText(UiStrings.text(getContext(),selectedLens.label+" · 随场景切换"));
            select(blend,selectedEffect==FusionSettings.Mode.BLEND); select(edges,selectedEffect==FusionSettings.Mode.EDGES);
            blend.setContentDescription(UiStrings.text(getContext(),"RGB 透明叠加"+(blend.isSelected()?"，已选":"")));
            edges.setContentDescription(UiStrings.text(getContext(),"RGB 轮廓描边"+(edges.isSelected()?"，已选":"")));
            int amount=Math.max(0,Math.min(100,mix)); mixSlider.setProgress(amount); updateStrength(amount);
            statusText.setText(UiStrings.text(getContext(),status==null?"":status));
            frontHint.setVisibility(selectedLens==CameraLens.FRONT?VISIBLE:GONE);
            retryButton.setVisibility(canRetry?VISIBLE:GONE);
            alignButton.setEnabled(enabled && canAlign);
        } finally { updating=wasUpdating; }
    }

    private void updateStrength(int amount) {
        String label=selectedEffect==FusionSettings.Mode.EDGES?"轮廓强度":"叠加强度";
        strength.setText(UiStrings.text(getContext(),label+" "+amount+"%")); mixSlider.setContentDescription(UiStrings.text(getContext(),"RGB "+label+"，"+amount+"%"));
    }
    private LinearLayout segment(Button first,Button second) {
        LinearLayout row=new LinearLayout(getContext()); row.setGravity(Gravity.CENTER_VERTICAL);
        LayoutParams left=new LayoutParams(0,dp(48),1); left.rightMargin=dp(4);
        LayoutParams right=new LayoutParams(0,dp(48),1); right.leftMargin=dp(4);
        row.addView(first,left); row.addView(second,right); return row;
    }
    private void select(Button button,boolean selected) {
        if(button.isSelected()==selected) return;
        button.setSelected(selected); button.setBackground(plate(selected?UiTheme.SELECTED:UiTheme.CONTROL,selected?UiTheme.ACCENT:UiTheme.STROKE));
    }
    private Button button(String label) {
        Button button=new Button(getContext()); button.setText(UiStrings.text(getContext(),label)); button.setTextSize(14); button.setAllCaps(false);
        button.setMinHeight(dp(48)); button.setMinimumHeight(dp(48)); button.setMinWidth(dp(48)); button.setMinimumWidth(dp(48));
        button.setPadding(dp(8),0,dp(8),0);
        button.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{UiTheme.TEXT,UiTheme.MUTED}));
        button.setBackground(plate(UiTheme.CONTROL,UiTheme.STROKE)); return button;
    }
    private RippleDrawable plate(int fill,int stroke) {
        GradientDrawable background=new GradientDrawable(); background.setColor(fill); background.setCornerRadius(dp(8)); background.setStroke(dp(1),stroke);
        return new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),background,null);
    }
    private TextView text(String value,int size,int color) {
        TextView text=new TextView(getContext()); text.setText(UiStrings.text(getContext(),value)); text.setTextSize(size); text.setTextColor(color); text.setIncludeFontPadding(false); return text;
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
