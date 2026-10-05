package com.zane.cb360;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

/** Font-independent camera actions with a labelled, accessible 48 dp minimum touch target. */
final class CameraButton extends View {
    enum Icon { PALETTE,MEASURE,PHOTO,NUC,FREEZE,LIVE,SETTINGS,CLOSE,POINT,SURROUND,REGION,EXTREMES,RGB }
    private Icon icon;
    private String label;
    private boolean floating,primaryAction;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetrics labelMetrics=new Paint.FontMetrics();
    private final Path cameraPath=new Path(),playPath=new Path();
    CameraButton(Context context,Icon icon,String label,String description) {
        super(context); this.icon=icon; this.label=UiStrings.text(context,normalLabel(label,icon)); setContentDescription(UiStrings.text(getContext(),description));
        setMinimumWidth(dp(48)); setMinimumHeight(dp(48)); setClickable(true); setFocusable(true);
        setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),null,null));
        cameraPath.moveTo(3,8); cameraPath.lineTo(6,8); cameraPath.lineTo(8,5); cameraPath.lineTo(16,5); cameraPath.lineTo(18,8); cameraPath.lineTo(21,8); cameraPath.lineTo(21,20); cameraPath.lineTo(3,20); cameraPath.close();
        playPath.moveTo(7,4); playPath.lineTo(19,12); playPath.lineTo(7,20); playPath.close();
    }
    void setLabel(String value,Icon valueIcon) { label=UiStrings.text(getContext(),normalLabel(value,valueIcon)); icon=valueIcon; invalidate(); }
    public void setFloating(boolean value) {
        if(floating==value) return;
        floating=value; updateBackground(); invalidate();
    }
    public void setPrimaryAction(boolean value) {
        if(primaryAction==value) return;
        primaryAction=value; invalidate();
    }
    private void updateBackground() {
        Drawable plate=null;
        if(floating) {
            GradientDrawable shape=UiTheme.background(getContext(),(UiTheme.SURFACE&0x00ffffff)|0xdd000000,24);
            shape.setStroke(dp(1),(UiTheme.STROKE&0x00ffffff)|0x80000000);
            plate=new InsetDrawable(shape,dp(4));
        }
        setBackground(new RippleDrawable(ColorStateList.valueOf(UiTheme.RIPPLE),plate,null));
    }
    @Override public void setSelected(boolean selected) { super.setSelected(selected); invalidate(); }
    @Override public void setEnabled(boolean enabled) { super.setEnabled(enabled); invalidate(); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int color=isEnabled()?(isSelected() || primaryAction?UiTheme.ACCENT:floating?UiTheme.TEXT:UiTheme.MUTED):(UiTheme.MUTED&0x00ffffff)|0x80000000;
        paint.setStyle(Paint.Style.FILL);
        float labelBaseline=0,labelSize=12*getResources().getDisplayMetrics().scaledDensity;
        float iconHeight=getHeight();
        if(!label.isEmpty()) {
            paint.setTextSize(labelSize); float labelWidth=paint.measureText(label),available=Math.max(1,getWidth()-dp(8));
            if(labelWidth>available) labelSize*=available/labelWidth;
            labelSize=Math.min(labelSize,Math.max(dp(10),getHeight()*.28f)); paint.setTextSize(labelSize); paint.getFontMetrics(labelMetrics);
            labelBaseline=getHeight()-dp(5)-labelMetrics.descent; iconHeight=Math.max(dp(24),labelBaseline+labelMetrics.ascent-dp(4));
        }
        float cy=iconHeight/2f;
        if(primaryAction) {
            float radius=Math.max(1,Math.min(dp(25),Math.min(getWidth(),iconHeight)/2f-dp(4)));
            paint.setColor(!isEnabled()?(UiTheme.ACCENT&0x00ffffff)|0x0c000000:isSelected()?UiTheme.SELECTED:(UiTheme.ACCENT&0x00ffffff)|0x18000000);
            canvas.drawCircle(getWidth()/2f,cy,radius,paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(UiTheme.MUTED);
            canvas.drawCircle(getWidth()/2f,cy,radius+dp(3),paint); paint.setStyle(Paint.Style.FILL);
        }
        if(icon==Icon.PHOTO && !floating) {
            float radius=Math.max(dp(10),Math.min(dp(23),Math.min(getWidth()/2f-dp(6),iconHeight/2f-dp(4))));
            paint.setColor(isEnabled()?UiTheme.TEXT:UiTheme.STROKE); canvas.drawCircle(getWidth()/2f,cy,radius,paint);
        }
        float iconSize=dp(floating?26:24),iconScale=iconSize/24f;
        canvas.save(); canvas.translate(getWidth()/2f-iconSize/2f,cy-iconSize/2f); canvas.scale(iconScale,iconScale);
        paint.setColor(icon==Icon.PHOTO && !floating?UiTheme.BACKGROUND:color); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.7f); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);
        switch(icon) {
            case PALETTE:
                canvas.drawRoundRect(3,3,21,21,4,4,paint); canvas.drawCircle(15,8,2,paint);
                line(canvas,3,17,9,11); line(canvas,9,11,15,17); line(canvas,15,17,19,13); line(canvas,19,13,21,15); break;
            case MEASURE:
                line(canvas,4,9,4,4); line(canvas,4,4,9,4); line(canvas,15,4,20,4); line(canvas,20,4,20,9);
                line(canvas,20,15,20,20); line(canvas,20,20,15,20); line(canvas,9,20,4,20); line(canvas,4,20,4,15); line(canvas,12,8,12,16); line(canvas,8,12,16,12); break;
            case PHOTO:
                canvas.drawPath(cameraPath,paint); canvas.drawCircle(12,13,4,paint); break;
            case NUC:
                canvas.drawArc(4,4,20,20,210,145,false,paint); canvas.drawArc(4,4,20,20,30,145,false,paint);
                line(canvas,20,4,20,10); line(canvas,20,10,14,10); line(canvas,4,20,4,14); line(canvas,4,14,10,14); break;
            case FREEZE: line(canvas,8,5,8,19); line(canvas,16,5,16,19); break;
            case LIVE: canvas.drawPath(playPath,paint); break;
            case SETTINGS: line(canvas,3,7,21,7); line(canvas,3,17,21,17); canvas.drawCircle(9,7,3,paint); canvas.drawCircle(15,17,3,paint); break;
            case CLOSE: line(canvas,6,6,18,18); line(canvas,18,6,6,18); break;
            case POINT: canvas.drawCircle(12,12,7,paint); line(canvas,12,2,12,7); line(canvas,12,17,12,22); line(canvas,2,12,7,12); line(canvas,17,12,22,12); break;
            case SURROUND: canvas.drawCircle(12,12,1,paint); canvas.drawCircle(12,4,2,paint); canvas.drawCircle(12,20,2,paint); canvas.drawCircle(4,12,2,paint); canvas.drawCircle(20,12,2,paint); break;
            case REGION: canvas.drawRect(4,5,20,19,paint); for(int y=9;y<=15;y+=3) for(int x=8;x<=16;x+=4) canvas.drawCircle(x,y,.5f,paint); break;
            case EXTREMES: line(canvas,4,15,9,10); line(canvas,9,10,13,14); line(canvas,13,14,20,5); line(canvas,16,5,20,5); line(canvas,20,5,20,9); line(canvas,4,20,20,20); break;
            case RGB: canvas.drawRoundRect(2,4,16,16,2,2,paint); canvas.drawRoundRect(8,8,22,20,2,2,paint); canvas.drawCircle(15,14,3,paint); break;
        }
        canvas.restore(); paint.setStyle(Paint.Style.FILL);
        if(!label.isEmpty()) { paint.setColor(color); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(labelSize); canvas.drawText(UiStrings.text(getContext(),label),getWidth()/2f,labelBaseline,paint); }
        if(isFocused()) { paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(UiTheme.ACCENT); canvas.drawRoundRect(dp(2),dp(2),getWidth()-dp(2),getHeight()-dp(2),dp(8),dp(8),paint); paint.setStyle(Paint.Style.FILL); }
    }
    private static String normalLabel(String value,Icon icon) { return value==null?icon==Icon.PHOTO?"拍照":"":value; }
    private void line(Canvas canvas,float x1,float y1,float x2,float y2) { canvas.drawLine(x1,y1,x2,y2,paint); }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
