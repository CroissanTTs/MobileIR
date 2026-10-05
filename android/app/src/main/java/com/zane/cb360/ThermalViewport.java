package com.zane.cb360;

import android.content.Context;
import android.graphics.RectF;
import android.graphics.Rect;
import android.view.View;
import android.widget.FrameLayout;

/** Keeps floating actions on the fitted thermal image, including on very wide displays. */
final class ThermalViewport extends FrameLayout {
    private ThermalView preview;
    private View photo,calibration;
    private final RectF imageBounds=new RectF();

    ThermalViewport(Context context) { super(context); }

    void setFloatingActions(ThermalView preview,View photo,View calibration) {
        this.preview=preview; this.photo=photo; this.calibration=calibration; requestLayout();
    }

    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom) {
        super.onLayout(changed,left,top,right,bottom);
        if(preview==null || photo==null || calibration==null) return;
        preview.copyImageBounds(imageBounds);
        Rect origin=new Rect(0,0,preview.getWidth(),preview.getHeight()); offsetDescendantRectToMyCoords(preview,origin);
        imageBounds.offset(origin.left,origin.top);
        if(imageBounds.isEmpty()) return;
        int inset=UiTheme.dp(getContext(),8);
        int l=(int)Math.ceil(imageBounds.left),r=(int)Math.floor(imageBounds.right);
        int t=(int)Math.ceil(imageBounds.top),b=(int)Math.floor(imageBounds.bottom);
        int horizontalInset=Math.min(inset,Math.max(0,(r-l-photo.getMeasuredWidth()-calibration.getMeasuredWidth())/2));
        place(photo,l+horizontalInset,t,b,inset);
        place(calibration,r-horizontalInset-calibration.getMeasuredWidth(),t,b,inset);
    }

    private void place(View action,int left,int imageTop,int imageBottom,int inset) {
        int width=action.getMeasuredWidth(),height=action.getMeasuredHeight();
        int top=Math.max(imageTop,imageBottom-height-inset);
        action.layout(left,top,left+width,top+height);
    }

    /** Move only the label plate; its sensor marker keeps the measured position. */
    void avoidFloatingActions(ThermalView source,RectF label) {
        avoidAction(source,label,photo); avoidAction(source,label,calibration);
    }
    private void avoidAction(ThermalView source,RectF label,View action) {
        if(source==null || action==null || action.getVisibility()!=VISIBLE || action.getWidth()==0) return;
        int gap=UiTheme.dp(getContext(),4);
        Rect origin=new Rect(0,0,source.getWidth(),source.getHeight()); offsetDescendantRectToMyCoords(source,origin);
        float left=action.getLeft()-origin.left,top=action.getTop()-origin.top;
        if(label.left<left+action.getWidth()+gap && label.right>left-gap && label.top<top+action.getHeight()+gap && label.bottom>top-gap)
            label.offset(0,top-gap-label.bottom);
    }
}
