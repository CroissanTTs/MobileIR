package com.zane.cb360;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Aspect-fitted heat image. Touches and all overlays retain native sensor coordinates. */
public final class ThermalView extends View {
    public interface PointListener { void selected(int x,int y); }
    public interface RegionListener { void selected(int left,int top,int right,int bottom); }
    public PointListener listener;
    public RegionListener regionListener;
    private Bitmap image;
    private String emptyMessage="将热成像设备连接至手机 USB-C 接口，并允许应用访问设备";
    private ThermalProcessor.Frame lastFrame;
    private FusionImage lastFusion;
    private int rotation=90;
    private DisplayOrientation orientation=new DisplayOrientation(90);
    private ThermalTool tool=ThermalTool.CENTER;
    private boolean interactionEnabled=true,dragging,compact,showExtremumValues=true;
    private int dragX,dragY,dragEndX,dragEndY;
    private FaceRegionTouch faceGesture;
    private MeasurementRegion draggedFace;
    private final RectF faceBox=new RectF();
    private int heightLimit=Integer.MAX_VALUE;
    private final RectF area=new RectF();
    private final RectF extremumBounds=new RectF();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path imageCorners=new Path();
    private final Path roundedImage=new Path();
    private final RectF cornerArc=new RectF();
    private float cornerRadius;
    public ThermalView(Context context) { super(context); setContentDescription(UiStrings.text(getContext(),"热成像预览，触摸选点或拖动选择区域")); }
    public void setHeightLimit(int pixels) { heightLimit=Math.max(1,pixels); requestLayout(); }
    public void setEmptyMessage(String message) { emptyMessage=message; invalidate(); }
    public void setCompact(boolean value) { compact=value; invalidate(); }
    public void setExtremumValues(boolean value) { showExtremumValues=value; invalidate(); }
    public void setTool(ThermalTool value) { if(tool!=value) dragging=false; tool=value; invalidate(); }
    public void setInteractionEnabled(boolean enabled) { if(interactionEnabled!=enabled || !enabled) dragging=false; interactionEnabled=enabled; invalidate(); }
    public void setThermalRotation(int degrees) {
        rotation=degrees; orientation=new DisplayOrientation(degrees); area.setEmpty(); dragging=false; show(lastFrame,null); requestLayout();
    }
    public void show(ThermalProcessor.Frame frame) {
        show(frame,null);
    }
    public void show(ThermalProcessor.Frame frame,FusionImage fusion) {
        lastFrame=frame;
        lastFusion=fusion!=null && frame!=null && fusion.thermalTime==frame.time && fusion.rotation==rotation?fusion:null;
        if(frame==null) { dragging=false; releaseImage(); }
        else {
            int width=lastFusion==null?orientation.width():lastFusion.width,height=lastFusion==null?orientation.height():lastFusion.height;
            if(image==null || image.getWidth()!=width || image.getHeight()!=height) {
                releaseImage(); image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            }
            image.setPixels(lastFusion==null?orientation.rotatePixels(frame.pixels):lastFusion.pixels,0,width,0,0,width,height);
            tool=frame.settings.tool;
        }
        invalidate();
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        int width=MeasureSpec.getSize(widthSpec);
        int desired=Math.min(heightLimit,Math.round(width*orientation.height()/(float)orientation.width()));
        setMeasuredDimension(resolveSize(width,widthSpec),resolveSize(desired,heightSpec));
    }
    @Override protected void onDraw(Canvas canvas) { super.onDraw(canvas); drawPreview(canvas); }
    /** Shared by floating controls; independent of whether a frame has arrived or been drawn. */
    void copyImageBounds(RectF destination) { updateImageBounds(); destination.set(area); }
    int widthToFillHeight(int height) { return (int)Math.ceil(height*orientation.width()/(double)orientation.height()); }
    private void updateImageBounds() {
        float scale=Math.min(getWidth()/(float)orientation.width(),getHeight()/(float)orientation.height());
        float w=scale*orientation.width(),h=scale*orientation.height();
        float left=(getWidth()-w)/2,top=(getHeight()-h)/2,right=(getWidth()+w)/2,bottom=(getHeight()+h)/2;
        float radius=Math.min(dp(16),Math.min(w,h)*.08f);
        if(area.left==left && area.top==top && area.right==right && area.bottom==bottom && cornerRadius==radius) return;
        area.set(left,top,right,bottom); cornerRadius=radius;
        roundedImage.rewind(); roundedImage.addRoundRect(area,radius,radius,Path.Direction.CW);
    }
    private void drawPreview(Canvas canvas) {
        canvas.drawColor(UiTheme.BACKGROUND);
        updateImageBounds(); float scale=area.width()/orientation.width();
        if(image==null) {
            android.text.TextPaint hint=new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); hint.setColor(UiTheme.MUTED); hint.setTextSize(sp(14));
            int textWidth=Math.max(1,Math.min(getWidth()-Math.round(dp(40)),Math.round(dp(280))));
            android.text.StaticLayout lines=new android.text.StaticLayout(UiStrings.text(getContext(),emptyMessage),hint,textWidth,android.text.Layout.Alignment.ALIGN_CENTER,1.3f,0,false);
            canvas.save(); canvas.translate((getWidth()-textWidth)/2f,Math.max(0,(getHeight()-lines.getHeight())/2f)); lines.draw(canvas); canvas.restore(); return;
        }
        int save=canvas.save(); canvas.clipPath(roundedImage);
        paint.setFilterBitmap(true); canvas.drawBitmap(image,null,area,paint);
        if(lastFrame!=null) drawMeasurements(canvas,scale);
        canvas.restoreToCount(save);
        drawImageCorners(canvas);
    }
    private void drawMeasurements(Canvas canvas,float scale) {
        ThermalTools.Summary summary=lastFrame.measurements;
        if(tool==ThermalTool.FACE) {
            MeasurementRegion r=dragging && draggedFace!=null?draggedFace:lastFrame.settings.faceRegion;
            drawFaceGuide(canvas,r,scale);
        }
        if(tool==ThermalTool.REGION) {
            MeasurementRegion region=lastFrame.settings.region;
            if(dragging) {
                int[] bounds=RegionTouch.sensorBounds(orientation,dragX,dragY,dragEndX,dragEndY);
                drawRegion(canvas,bounds[0],bounds[1],bounds[2],bounds[3],scale);
            } else drawRegion(canvas,region.left,region.top,region.right,region.bottom,scale);
            if(summary!=null && !dragging) for(ThermalTools.Sample sample:summary.regionSamples) drawDot(canvas,sample.x,sample.y,scale);
        }
        if(tool==ThermalTool.SURROUND && summary!=null) for(ThermalTools.Sample sample:summary.surrounding) drawDot(canvas,sample.x,sample.y,scale);
        if(summary!=null && !(tool==ThermalTool.FACE && dragging)) {
            drawExtremum(canvas,summary.hot,scale,0xffffa793,"H");
            drawExtremum(canvas,summary.cold,scale,0xffa5cde0,"L");
        }
        if(tool!=ThermalTool.FACE) drawCrossAt(canvas,lastFrame.x,lastFrame.y,scale,UiTheme.TEXT,10);
        if(!dragging) drawTargetReading(canvas,scale);
    }
    /** Short arcs follow the inset rounded edge without reserving preview space. */
    private void drawImageCorners(Canvas canvas) {
        float inset=Math.min(dp(2),cornerRadius*.25f),radius=cornerRadius-inset;
        float tail=Math.min(dp(4),Math.min(area.width(),area.height())*.04f);
        if(area.width()<=inset*2 || area.height()<=inset*2) return;
        float left=area.left+inset,top=area.top+inset,right=area.right-inset,bottom=area.bottom-inset;
        imageCorners.rewind();
        imageCorners.moveTo(left,top+radius+tail); imageCorners.lineTo(left,top+radius);
        cornerArc.set(left,top,left+radius*2,top+radius*2); imageCorners.arcTo(cornerArc,180,90,false); imageCorners.lineTo(left+radius+tail,top);
        imageCorners.moveTo(right-radius-tail,top); imageCorners.lineTo(right-radius,top);
        cornerArc.set(right-radius*2,top,right,top+radius*2); imageCorners.arcTo(cornerArc,270,90,false); imageCorners.lineTo(right,top+radius+tail);
        imageCorners.moveTo(right,bottom-radius-tail); imageCorners.lineTo(right,bottom-radius);
        cornerArc.set(right-radius*2,bottom-radius*2,right,bottom); imageCorners.arcTo(cornerArc,0,90,false); imageCorners.lineTo(right-radius-tail,bottom);
        imageCorners.moveTo(left+radius+tail,bottom); imageCorners.lineTo(left+radius,bottom);
        cornerArc.set(left,bottom-radius*2,left+radius*2,bottom); imageCorners.arcTo(cornerArc,90,90,false); imageCorners.lineTo(left,bottom-radius-tail);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(dp(3)); paint.setColor(0x99000000); canvas.drawPath(imageCorners,paint);
        paint.setStrokeWidth(dp(1.5f)); paint.setColor(UiTheme.TEXT); canvas.drawPath(imageCorners,paint);
        paint.setStyle(Paint.Style.FILL);
    }
    private void drawFaceGuide(Canvas canvas,MeasurementRegion region,float scale) {
        int[] a=orientation.toDisplay(region.left,region.top),b=orientation.toDisplay(region.right,region.bottom);
        faceBox.set(area.left+Math.min(a[0],b[0])*scale,area.top+Math.min(a[1],b[1])*scale,
                area.left+(Math.max(a[0],b[0])+1)*scale,area.top+(Math.max(a[1],b[1])+1)*scale);
        if(dragging) {
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));paint.setColor(0xb3000000);canvas.drawRect(faceBox,paint);
            paint.setStrokeWidth(dp(1));paint.setColor(UiTheme.ACCENT);canvas.drawRect(faceBox,paint);
            RectF guide=new RectF(faceBox);guide.inset(guide.width()*.09f,guide.height()*.07f);
            paint.setColor(0x99ffffff);paint.setPathEffect(new DashPathEffect(new float[]{dp(5),dp(4)},0));canvas.drawOval(guide,paint);paint.setPathEffect(null);
        }
        paint.setStyle(Paint.Style.FILL);
        for(float x:new float[]{faceBox.left,faceBox.right})for(float y:new float[]{faceBox.top,faceBox.bottom}) {
            paint.setColor(0xdd101517);canvas.drawCircle(x,y,dp(5),paint);paint.setColor(UiTheme.ACCENT);canvas.drawCircle(x,y,dp(3),paint);
        }
    }
    private void drawRegion(Canvas canvas,int left,int top,int right,int bottom,float scale) {
        int[] a=orientation.toDisplay(left,top),b=orientation.toDisplay(right,bottom);
        float l=area.left+Math.min(a[0],b[0])*scale,t=area.top+Math.min(a[1],b[1])*scale;
        float r=area.left+(Math.max(a[0],b[0])+1)*scale,bt=area.top+(Math.max(a[1],b[1])+1)*scale;
        paint.setStyle(Paint.Style.FILL); paint.setColor(0x1858ddd0); canvas.drawRect(l,t,r,bt,paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(3)); paint.setColor(0xaa000000); canvas.drawRect(l,t,r,bt,paint);
        paint.setStrokeWidth(dp(1.5f)); paint.setColor(0xff58ddd0); canvas.drawRect(l,t,r,bt,paint); paint.setStyle(Paint.Style.FILL);
    }
    private void drawDot(Canvas canvas,int x,int y,float scale) {
        if(x<0 || x>=120 || y<0 || y>=90) return;
        float[] p=position(x,y,scale); paint.setColor(0xdd000000); canvas.drawCircle(p[0],p[1],dp(4),paint);
        paint.setColor(0xffd9fff9); canvas.drawCircle(p[0],p[1],dp(2),paint);
    }
    private void drawCrossAt(Canvas canvas,int x,int y,float scale,int color,int radius) {
        float[] p=position(x,y,scale); paint.setStrokeWidth(dp(3)); paint.setColor(Color.BLACK); drawCross(canvas,p[0],p[1],dp(radius));
        paint.setStrokeWidth(dp(1.4f)); paint.setColor(color); drawCross(canvas,p[0],p[1],dp(radius));
    }
    private void drawExtremum(Canvas canvas,ThermalTools.Sample sample,float scale,int color,String title) {
        if(sample==null || sample.x<0 || sample.x>=120 || sample.y<0 || sample.y>=90) return;
        float[] p=position(sample.x,sample.y,scale);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(3)); paint.setColor(Color.BLACK); canvas.drawCircle(p[0],p[1],dp(5),paint);
        paint.setStrokeWidth(dp(1.5f)); paint.setColor(color); canvas.drawCircle(p[0],p[1],dp(5),paint); paint.setStyle(Paint.Style.FILL);
        String label=extremumLabel(sample,title);
        float padding=dp(4);
        layoutExtremumLabel(p[0],p[1],label);
        paint.setColor(0xd9000000); canvas.drawRoundRect(extremumBounds,dp(3),dp(3),paint);
        paint.setColor(color); canvas.drawText(UiStrings.text(getContext(),label),extremumBounds.left+padding,extremumBounds.top+sp(13),paint);
    }
    private void layoutExtremumLabel(float x,float y,String label) {
        paint.setTextSize(sp(11)); paint.setTextAlign(Paint.Align.LEFT);
        float width=paint.measureText(label),padding=dp(4);
        float left=Math.max(area.left,Math.min(area.right-width-padding*2,x+dp(8)));
        float top=Math.max(area.top,Math.min(area.bottom-sp(18),y-sp(20)));
        extremumBounds.set(left,top,left+width+padding*2,top+sp(18));
        // Edge labels leave the short image brackets visible without moving their sensor points.
        float clearance=Math.max(dp(18),cornerRadius+dp(6));
        if(area.height()>=extremumBounds.height()+clearance*2
                && (extremumBounds.left<area.left+clearance || extremumBounds.right>area.right-clearance)) {
            if(extremumBounds.top<area.top+clearance) extremumBounds.offset(0,area.top+clearance-extremumBounds.top);
            if(extremumBounds.bottom>area.bottom-clearance) extremumBounds.offset(0,area.bottom-clearance-extremumBounds.bottom);
        }
        android.view.ViewParent ancestor=getParent();
        while(ancestor!=null && !(ancestor instanceof ThermalViewport)) ancestor=ancestor.getParent();
        if(ancestor instanceof ThermalViewport) ((ThermalViewport)ancestor).avoidFloatingActions(this,extremumBounds);
        if(extremumBounds.top<area.top) extremumBounds.offset(0,area.top-extremumBounds.top);
    }
    private String extremumLabel(ThermalTools.Sample sample,String title) {
        return showExtremumValues?title+" "+TemperatureReadout.format(sample,lastFrame!=null && lastFrame.canShowMeasurements()):title;
    }
    private void drawTargetReading(Canvas canvas,float scale) {
        String label=TemperatureReadout.primary(lastFrame);
        float[] point=position(lastFrame.x,lastFrame.y,scale);
        paint.setTextSize(sp(13)); paint.setTextAlign(Paint.Align.LEFT); paint.setStyle(Paint.Style.FILL);
        float width=paint.measureText(label)+dp(16),height=sp(17)+dp(8);
        float left=Math.max(area.left,Math.min(area.right-width,point[0]-width/2));
        float top=point[1]+dp(18); if(top+height>area.bottom) top=point[1]-dp(18)-height;
        top=Math.max(area.top,top); paint.setColor(0xd91b2023);
        canvas.drawRoundRect(left,top,left+width,top+height,dp(6),dp(6),paint);
        paint.setColor(UiTheme.TEXT); canvas.drawText(UiStrings.text(getContext(),label),left+dp(8),top+dp(4)-paint.ascent(),paint);
    }
    private float[] position(int x,int y,float scale) {
        int[] displayed=orientation.toDisplay(x,y); return new float[]{area.left+(displayed[0]+.5f)*scale,area.top+(displayed[1]+.5f)*scale};
    }
    private void drawCross(Canvas canvas,float x,float y,float radius) { canvas.drawLine(x-radius,y,x+radius,y,paint); canvas.drawLine(x,y-radius,x,y+radius,paint); }
    @Override public boolean onTouchEvent(MotionEvent event) {
        if(!interactionEnabled || image==null || area.width()<=0 || area.height()<=0) return false;
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            if(!insideRoundedImage(event.getX(),event.getY())) return false;
            int[] point=displayPoint(event); dragX=dragEndX=point[0]; dragY=dragEndY=point[1]; dragging=true;
            if(tool==ThermalTool.FACE && lastFrame!=null) {
                faceGesture=FaceRegionTouch.begin(lastFrame.settings.faceRegion,orientation,point[0],point[1],Math.max(1,Math.round(dp(14)/(area.width()/orientation.width()))));
                draggedFace=faceGesture.update(point[0],point[1]);
            }
            if(getParent()!=null) getParent().requestDisallowInterceptTouchEvent(true); invalidate(); return true;
        }
        if(!dragging) return false;
        if(action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP) {
            int[] point=displayPoint(event); dragEndX=point[0]; dragEndY=point[1];
            if(tool==ThermalTool.FACE && faceGesture!=null)draggedFace=faceGesture.update(point[0],point[1]);
            invalidate();
            if(action==MotionEvent.ACTION_UP) {
                dragging=false;
                if(tool==ThermalTool.FACE && draggedFace!=null) {
                    if(regionListener!=null)regionListener.selected(draggedFace.left,draggedFace.top,draggedFace.right,draggedFace.bottom);
                    faceGesture=null;draggedFace=null;
                } else if(tool==ThermalTool.REGION) {
                    int[] bounds=RegionTouch.sensorBounds(orientation,dragX,dragY,dragEndX,dragEndY);
                    if(regionListener!=null) regionListener.selected(bounds[0],bounds[1],bounds[2],bounds[3]);
                } else {
                    int[] sensor=orientation.toSensor(dragEndX,dragEndY);
                    if(listener!=null) listener.selected(sensor[0],sensor[1]);
                }
                if(getParent()!=null) getParent().requestDisallowInterceptTouchEvent(false); performClick();
            }
            return true;
        }
        if(action==MotionEvent.ACTION_CANCEL) { dragging=false; invalidate(); if(getParent()!=null) getParent().requestDisallowInterceptTouchEvent(false); return true; }
        return true;
    }
    private boolean insideRoundedImage(float x,float y) {
        if(!area.contains(x,y)) return false;
        float nearestX=Math.max(area.left+cornerRadius,Math.min(area.right-cornerRadius,x));
        float nearestY=Math.max(area.top+cornerRadius,Math.min(area.bottom-cornerRadius,y));
        float dx=x-nearestX,dy=y-nearestY;
        return dx*dx+dy*dy<=cornerRadius*cornerRadius;
    }
    private int[] displayPoint(MotionEvent event) {
        return new int[]{Math.max(0,Math.min(orientation.width()-1,(int)((event.getX()-area.left)*orientation.width()/area.width()))),
                Math.max(0,Math.min(orientation.height()-1,(int)((event.getY()-area.top)*orientation.height()/area.height())))};
    }
    /** Caller owns this bitmap; image, sensor markers and labels come from one rendered frame. */
    public Bitmap snapshotBitmap() {
        if(!canSnapshotBitmap()) return null;
        Bitmap snapshot=Bitmap.createBitmap(getWidth(),getHeight(),Bitmap.Config.ARGB_8888); drawPreview(new Canvas(snapshot)); return snapshot;
    }
    boolean canSnapshotBitmap() { return !dragging && image!=null && lastFrame!=null && getWidth()>0 && getHeight()>0; }
    private float dp(float value) { return value*getResources().getDisplayMetrics().density; }
    private float sp(float value) { return value*getResources().getDisplayMetrics().scaledDensity; }
    private void releaseImage() { if(image!=null) image.recycle(); image=null; }
    @Override protected void onDetachedFromWindow() { releaseImage(); lastFrame=null; lastFusion=null; super.onDetachedFromWindow(); }
    @Override public boolean performClick() { super.performClick(); return true; }
}
