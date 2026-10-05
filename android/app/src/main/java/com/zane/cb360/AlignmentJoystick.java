package com.zane.cb360;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** A single-pointer, spring-return velocity joystick. The owner validates each emitted step. */
final class AlignmentJoystick extends View {
    interface Listener { void started(); boolean move(double dx,double dy); }
    private static final int LEFT=0x00cb3601,UP=LEFT+1,DOWN=LEFT+2,RIGHT=LEFT+3;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Listener listener;
    private int pointer=-1;
    private float pushX,pushY;
    private long lastTick;
    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if(pointer<0 || !isEnabled() || !isShown() || !hasWindowFocus()) { cancelMotion(); return; }
            long now=SystemClock.elapsedRealtime();
            double[] step=AlignmentJoystickMath.step(pushX,pushY,now-lastTick); lastTick=now;
            if(!listener.move(step[0],step[1])) { cancelMotion(); return; }
            if(pointer>=0) postDelayed(this,50);
        }
    };
    AlignmentJoystick(Context context,Listener listener) {
        super(context); this.listener=listener; setFocusable(true); setClickable(true);
        setContentDescription(UiStrings.text(getContext(),"RGB 位置摇杆：沿屏幕方向拖动，推远加速，松手停止。支持方向键单步微调"));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }
    void cancelMotion() {
        if(tick!=null) removeCallbacks(tick);
        boolean moving=pointer>=0 || pushX!=0 || pushY!=0;
        pointer=-1; pushX=pushY=0;
        if(getParent()!=null) getParent().requestDisallowInterceptTouchEvent(false);
        if(moving) invalidate();
    }
    private float dp(float value) { return value*getResources().getDisplayMetrics().density; }
    private float radius() { return Math.max(1,Math.min(getWidth(),getHeight())/2f-dp(5)); }
    private float travel() { return Math.max(1,radius()-dp(26)); }
    @Override protected void onMeasure(int width,int height) { setMeasuredDimension(resolveSize(Math.round(dp(136)),width),resolveSize(Math.round(dp(136)),height)); }
    @Override protected void onDraw(Canvas c) {
        float x=getWidth()/2f,y=getHeight()/2f,r=radius();
        paint.setStyle(Paint.Style.FILL); paint.setColor(isEnabled()?UiTheme.CONTROL:UiTheme.SURFACE); c.drawCircle(x,y,r,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1)); paint.setColor(isEnabled()?UiTheme.MUTED:UiTheme.STROKE); c.drawCircle(x,y,r-dp(1),paint);
        c.drawCircle(x,y,travel()*.12f,paint);
        paint.setStrokeWidth(dp(2)); float edge=r-dp(10),a=dp(4);
        for(int turn=0;turn<4;turn++) { c.save(); c.rotate(turn*90,x,y); c.drawLine(x-a,y-edge+a,x,y-edge,paint); c.drawLine(x,y-edge,x+a,y-edge+a,paint); c.restore(); }
        paint.setStrokeWidth(dp(2)); paint.setColor(UiTheme.ACCENT); c.drawLine(x,y,x+pushX*travel(),y+pushY*travel(),paint);
        paint.setStyle(Paint.Style.FILL); paint.setColor(isEnabled()?pointer>=0?UiTheme.ACCENT:UiTheme.TEXT:UiTheme.MUTED);
        c.drawCircle(x+pushX*travel(),y+pushY*travel(),dp(20),paint);
        paint.setColor(UiTheme.BACKGROUND); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(10)); c.drawText(UiStrings.text(getContext(),"RGB"),x+pushX*travel(),y+pushY*travel()+dp(3),paint);
        if(isFocused()) { paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2)); paint.setColor(0xffffae61); c.drawCircle(x,y,r,paint); paint.setStyle(Paint.Style.FILL); }
    }
    private void updatePush(MotionEvent event,int index) {
        double x=(event.getX(index)-getWidth()/2f)/travel(),y=(event.getY(index)-getHeight()/2f)/travel();
        double length=Math.max(1,Math.hypot(x,y)); pushX=(float)(x/length); pushY=(float)(y/length); invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(!isEnabled()) { cancelMotion(); return false; }
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            cancelMotion();
            if(Math.hypot(event.getX()-getWidth()/2f,event.getY()-getHeight()/2f)>radius()) return false;
            pointer=event.getPointerId(0); if(getParent()!=null) getParent().requestDisallowInterceptTouchEvent(true);
            listener.started(); updatePush(event,0); lastTick=SystemClock.elapsedRealtime(); postDelayed(tick,50); return true;
        }
        if(pointer<0) return false;
        if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL || action==MotionEvent.ACTION_POINTER_DOWN || action==MotionEvent.ACTION_POINTER_UP) {
            cancelMotion(); if(action==MotionEvent.ACTION_UP) performClick(); return true;
        }
        int index=event.findPointerIndex(pointer); if(index<0) { cancelMotion(); return true; }
        if(action==MotionEvent.ACTION_MOVE) updatePush(event,index);
        return true;
    }
    @Override public boolean performClick() { super.performClick(); return true; }
    private boolean singleStep(int action) {
        if(!isEnabled() || !isShown() || !hasWindowFocus()) return false;
        double dx=action==LEFT?-1:action==RIGHT?1:0,dy=action==UP?-1:action==DOWN?1:0;
        if(dx==0 && dy==0) return false;
        cancelMotion(); listener.started(); return listener.move(dx,dy);
    }
    @Override public boolean onKeyDown(int keyCode,KeyEvent event) {
        int action=keyCode==KeyEvent.KEYCODE_DPAD_LEFT?LEFT:keyCode==KeyEvent.KEYCODE_DPAD_UP?UP:keyCode==KeyEvent.KEYCODE_DPAD_DOWN?DOWN:keyCode==KeyEvent.KEYCODE_DPAD_RIGHT?RIGHT:0;
        return action!=0?singleStep(action):super.onKeyDown(keyCode,event);
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if(isEnabled()) { info.addAction(new AccessibilityNodeInfo.AccessibilityAction(LEFT,UiStrings.text(getContext(),"RGB 向左微调"))); info.addAction(new AccessibilityNodeInfo.AccessibilityAction(UP,UiStrings.text(getContext(),"RGB 向上微调"))); info.addAction(new AccessibilityNodeInfo.AccessibilityAction(DOWN,UiStrings.text(getContext(),"RGB 向下微调"))); info.addAction(new AccessibilityNodeInfo.AccessibilityAction(RIGHT,UiStrings.text(getContext(),"RGB 向右微调"))); }
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args) { return action>=LEFT && action<=RIGHT?singleStep(action):super.performAccessibilityAction(action,args); }
    @Override public void setEnabled(boolean enabled) { if(!enabled) cancelMotion(); super.setEnabled(enabled); invalidate(); }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) { cancelMotion(); super.onSizeChanged(w,h,oldW,oldH); }
    @Override public void onWindowFocusChanged(boolean focused) { if(!focused) cancelMotion(); super.onWindowFocusChanged(focused); }
    @Override protected void onVisibilityChanged(View changed,int visibility) { if(visibility!=VISIBLE) cancelMotion(); super.onVisibilityChanged(changed,visibility); }
    @Override protected void onWindowVisibilityChanged(int visibility) { if(visibility!=VISIBLE) cancelMotion(); super.onWindowVisibilityChanged(visibility); }
    @Override protected void onDetachedFromWindow() { cancelMotion(); super.onDetachedFromWindow(); }
}
