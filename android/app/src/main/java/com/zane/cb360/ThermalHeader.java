package com.zane.cb360;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared readout hierarchy for portrait and the handset's physical end rail. */
public final class ThermalHeader extends LinearLayout {
    private final LinearLayout top,body,primary,auxiliary,readings;
    private final FitText value;
    private final StableCaption caption;
    private final TextView scene;
    private final CameraButton headerAction;
    private final FitText[] numbers=new FitText[3];
    private final String[] names={"周边有效点均温","最高","最低"},keys={"A","H","L"};
    private String primaryCaption="",noticeText="";
    private boolean side,compact;

    public ThermalHeader(Context context,Runnable details,Runnable sceneAction,Runnable settingsAction) {
        super(context); setOrientation(VERTICAL); setPadding(dp(16),0,dp(12),dp(4));
        setBackgroundColor(UiTheme.BACKGROUND);
        top=new LinearLayout(context); top.setGravity(Gravity.CENTER_VERTICAL);
        scene=text(context,12,UiTheme.MUTED); scene.setGravity(Gravity.CENTER_VERTICAL); scene.setText(UiStrings.text(getContext(),"物体巡查 ⌄"));
        scene.setMaxLines(2); scene.setFocusable(true); scene.setOnClickListener(v->sceneAction.run());
        top.addView(scene,new LayoutParams(0,dp(48),1));
        headerAction=new CameraButton(context,CameraButton.Icon.SETTINGS,"","设备与连接设置");
        headerAction.setOnClickListener(v->settingsAction.run()); top.addView(headerAction,new LayoutParams(dp(48),dp(48)));
        addView(top,new LayoutParams(-1,-2));
        primary=new LinearLayout(context); primary.setOrientation(VERTICAL); primary.setFocusable(true);
        primary.setOnClickListener(v->details.run()); primary.setPadding(0,dp(2),0,0);
        value=new FitText(context,56); value.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        value.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); primary.addView(value,new LayoutParams(-1,-2));
        caption=new StableCaption(context);
        caption.setPadding(0,dp(3),0,dp(2));
        body=new LinearLayout(context); body.setGravity(Gravity.CENTER_VERTICAL);
        auxiliary=new LinearLayout(context); auxiliary.setOrientation(VERTICAL);
        body.addView(primary); body.addView(auxiliary); addView(body,new LayoutParams(-1,-2));
        readings=new LinearLayout(context); readings.setOrientation(VERTICAL); readings.setGravity(Gravity.CENTER_VERTICAL);
        readings.setFocusable(true); readings.setOnClickListener(v->details.run());
        for(int i=0;i<3;i++) {
            numbers[i]=new FitText(context,15); numbers[i].setTextColor(UiTheme.TEXT); numbers[i].setPadding(0,dp(6),dp(10),dp(6));
            numbers[i].setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); readings.addView(numbers[i],new LayoutParams(0,-2,1));
        }
        auxiliary.addView(readings,new LayoutParams(-1,-2)); auxiliary.addView(caption,new LayoutParams(-1,-2));
        layoutReadout();
        setPrimary("—","测点 / 表面估算"); setReadings("—","—","—");
    }
    public void setLandscape(boolean landscape) { setSideRail(landscape); }
    public void setSideRail(boolean next) {
        if(side==next) return; side=next;
        setPadding(dp(next?10:16),0,dp(next?8:12),dp(4));
        top.setOrientation(next?VERTICAL:HORIZONTAL); top.setGravity(Gravity.START);
        scene.setLayoutParams(new LayoutParams(next?-1:0,dp(48),next?0:1));
        // Keep natural readout height when scrolling; share spare rail height around it.
        body.setLayoutParams(new LayoutParams(-1,-2,next?1:0));
        layoutReadout();
        top.removeView(headerAction);
        if(headerAction.getParent()==this) removeView(headerAction);
        if(next) {
            LayoutParams action=new LayoutParams(dp(48),dp(48)); action.gravity=Gravity.CENTER_HORIZONTAL;
            addView(headerAction,action);
        }
        else top.addView(headerAction,new LayoutParams(dp(48),dp(48)));
    }
    private void layoutReadout() {
        body.setOrientation(side?VERTICAL:HORIZONTAL);
        primary.setLayoutParams(side?new LayoutParams(-1,-2):new LayoutParams(0,-2,.60f));
        LayoutParams secondary=side?new LayoutParams(-1,-2):new LayoutParams(0,-2,.40f);
        secondary.leftMargin=side?0:dp(12); auxiliary.setLayoutParams(secondary);
        value.setPreferredSp(compact?28:side?36:56);
        caption.setReservedLines(side || UiStrings.language(getContext())==AppLanguage.ENGLISH?2:1);
        ((ViewGroup)caption.getParent()).removeView(caption);
        if(side) primary.addView(caption,new LayoutParams(-1,-2));
        else auxiliary.addView(caption,new LayoutParams(-1,-2));
        readings.setMinimumHeight(side?dp(48):0);
        for(FitText number:numbers) {
            number.setLayoutParams(new LayoutParams(-1,-2));
            number.setPadding(0,dp(side?6:1),dp(side?10:0),dp(side?6:1));
        }
    }
    public void setCloseAction(Runnable close) {
        headerAction.setLabel("",CameraButton.Icon.CLOSE); headerAction.setContentDescription(UiStrings.text(getContext(),"关闭大图预览")); headerAction.setOnClickListener(v->close.run());
    }
    public void setCompact(boolean value) {
        compact=value; this.value.setPreferredSp(value?28:side?36:56);
        caption.setVisibility(value?GONE:VISIBLE); readings.setVisibility(value?GONE:VISIBLE);
        auxiliary.setVisibility(value?GONE:VISIBLE);
    }
    public void setPrimary(String text,String label) {
        String reading=text==null?"—":text;
        if(!reading.contentEquals(value.getText())) {
            android.text.SpannableString formatted=new android.text.SpannableString(reading);
            int unit=reading.indexOf('℃');
            if(unit>=0) formatted.setSpan(new android.text.style.RelativeSizeSpan(.36f),unit,unit+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            value.setText(formatted);
        }
        primaryCaption=UiStrings.text(getContext(),label); updateCaption(); describe();
    }
    public void setReadings(String surround,String high,String low) {
        String[] values={surround,high,low}; StringBuilder description=new StringBuilder();
        for(int i=0;i<3;i++) {
            String reading=values[i]==null?"—":values[i]; setTextIfChanged(numbers[i],keys[i]+" "+reading.replace("℃","").trim());
            if(i>0) description.append("，"); description.append(names[i]).append(" ").append(reading);
        }
        readings.setContentDescription(UiStrings.text(getContext(),description+"，点按查看测量详情"));
    }
    public void setAverageLabel(String label) { names[0]=label; }
    public void setScene(String label,String description) { setTextIfChanged(scene,label+" ⌄"); scene.setContentDescription(UiStrings.text(getContext(),description)); }
    public void setNotice(String text) {
        noticeText=UiStrings.text(getContext(),text); updateCaption(); describe();
    }
    // A status replaces the ordinary caption in the same fixed line box, never adding a row.
    private void updateCaption() { setTextIfChanged(caption,noticeText.isEmpty()?primaryCaption:noticeText); }
    private void setTextIfChanged(TextView target,String text) { text=UiStrings.text(getContext(),text); if(!text.contentEquals(target.getText())) target.setText(UiStrings.text(getContext(),text)); }
    private void describe() { primary.setContentDescription(UiStrings.text(getContext(),"主读数 "+value.getText()+"，"+primaryCaption+"，"+noticeText+"，点按查看测量详情")); }
    private TextView text(Context context,int sp,int color) {
        TextView t=new TextView(context); t.setTextSize(sp); t.setTextColor(color); t.setIncludeFontPadding(false); return t;
    }
    private int dp(int n) { return UiTheme.dp(getContext(),n); }
    /** Reserve the actual Chinese font height, independent of the current caption's wrapping. */
    private static final class StableCaption extends TextView {
        private int reservedLines=1,cachedHeight;
        private float cachedSize=-1;
        private Typeface cachedTypeface;
        StableCaption(Context context) {
            super(context); setTextSize(12); setTextColor(UiTheme.MUTED); setIncludeFontPadding(false);
            setLines(1); setEllipsize(TextUtils.TruncateAt.END);
        }
        void setReservedLines(int lines) { reservedLines=lines; cachedSize=-1; setLines(lines); }
        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            super.onMeasure(widthSpec,heightSpec);
            if(cachedSize!=getTextSize() || cachedTypeface!=getTypeface()) {
                String sample=reservedLines==1?"温度Ag℃":"温度Ag℃\n温度Ag℃";
                StaticLayout reference;
                if(Build.VERSION.SDK_INT>=23) {
                    StaticLayout.Builder builder=StaticLayout.Builder.obtain(sample,0,sample.length(),getPaint(),10000)
                            .setIncludePad(false).setLineSpacing(getLineSpacingExtra(),getLineSpacingMultiplier());
                    if(Build.VERSION.SDK_INT>=28) builder.setUseLineSpacingFromFallbacks(true);
                    reference=builder.build();
                } else reference=new StaticLayout(sample,getPaint(),10000,Layout.Alignment.ALIGN_NORMAL,
                        getLineSpacingMultiplier(),getLineSpacingExtra(),false);
                cachedHeight=reference.getHeight(); cachedSize=getTextSize(); cachedTypeface=getTypeface();
            }
            setMeasuredDimension(getMeasuredWidthAndState(),resolveSize(cachedHeight+getCompoundPaddingTop()+getCompoundPaddingBottom(),heightSpec));
        }
    }
    /** Fit short numerical readouts without clipping their units. */
    private static final class FitText extends TextView {
        private float preferredSp;
        private final Paint measure=new Paint();
        FitText(Context context,float sp) { super(context); preferredSp=sp; setTextSize(sp); setTextColor(UiTheme.TEXT); setSingleLine(true); setIncludeFontPadding(false); setGravity(Gravity.CENTER_VERTICAL); }
        void setPreferredSp(float sp) { if(preferredSp!=sp) { preferredSp=sp; requestLayout(); } }
        @Override protected void onTextChanged(CharSequence text,int start,int before,int count) {
            super.onTextChanged(text,start,before,count);
            // TextView can reuse a fixed-width layout; refit — -> digits and range limits.
            requestLayout();
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            float size=preferredSp*getResources().getDisplayMetrics().scaledDensity; measure.set(getPaint()); measure.setTextSize(size);
            Paint.FontMetricsInt metrics=measure.getFontMetricsInt();
            int stableHeight=metrics.descent-metrics.ascent+getCompoundPaddingTop()+getCompoundPaddingBottom();
            if(MeasureSpec.getMode(widthSpec)!=MeasureSpec.UNSPECIFIED) {
                float available=Math.max(1,MeasureSpec.getSize(widthSpec)-getCompoundPaddingLeft()-getCompoundPaddingRight());
                float width=measure.measureText(getText().toString()); float fitted=width>available?size*available/width:size;
                if(Math.abs(getTextSize()-fitted)>.1f) setTextSize(TypedValue.COMPLEX_UNIT_PX,fitted);
            }
            super.onMeasure(widthSpec,heightSpec);
            // Fit width without letting — / numbers / range limits change the preview height.
            setMeasuredDimension(getMeasuredWidthAndState(),resolveSize(stableHeight,heightSpec));
        }
    }
}
