package com.zane.cb360;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Relative signal or frame-validated estimated temperature legend. */
public final class ColourLegend extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final float[] OBJECT_TICKS={28,20,40},HUMAN_TICKS={28,20,40,35.6f};
    // Drawing runs on the UI thread; reuse the small label-layout buffers each frame.
    private final float[] labelStarts=new float[6],labelEnds=new float[6];
    private ThermalPalette palette=ThermalPalette.RAINBOW;
    private TemperatureProfile profile=TemperatureProfile.OBJECT;
    private boolean corrected;
    private boolean vertical;
    private boolean fixedTemperature,mapped;
    private boolean adaptive;
    private AdaptiveRainbow.Result adaptiveColors;
    public ColourLegend(Context context) { super(context); setContentDescription(UiStrings.text(getContext(),"颜色表示相对冷暖，不是温度刻度")); }
    public void setPalette(ThermalPalette value) { palette=value; invalidate(); }
    public void setVertical(boolean value) { vertical=value; requestLayout(); invalidate(); }
    public void setCorrected(boolean value) {
        corrected=value; describe(); invalidate();
    }
    public void setTemperatureScale(boolean fixed,TemperatureColourMap.Result colors) { fixedTemperature=fixed; mapped=fixed && colors!=null && colors.mapped; if(mapped) profile=colors.profile; describe(); invalidate(); }
    public void setAdaptiveScale(boolean enabled,AdaptiveRainbow.Result colors) { adaptive=enabled; adaptiveColors=colors; if(enabled) { fixedTemperature=false; mapped=false; } describe(); invalidate(); }
    private void describe() { setContentDescription(UiStrings.text(getContext(),adaptive?(adaptiveColors==null?"自适应热力彩虹，颜色仅比较温差":adaptiveColors.status)+"；颜色不是固定摄氏度刻度":mapped?profile.label+"固定估算温标10至45摄氏度。低于10统一深暗色，10至28连续冷色渐变；28绿，30黄，34暖色，40至45同红，高于45紫，未知灰。精度未核验。"+(profile==TemperatureProfile.HUMAN_SURFACE?"35.6为暖色，38和39有皮肤表面热区细阶，不能据此判断临床发热。":""):fixedTemperature?"灰度信号，温标不可用":corrected?"相对信号配色，无摄氏度温标":"未校正相对信号配色，无摄氏度温标")); }
    private int color(int index) { return adaptive?(adaptiveColors==null?ThermalPalette.RAINBOW.color(Math.round(index*192/255f)):adaptiveColors.legendColors[index]):mapped?TemperatureColourMap.color(TemperatureColourMap.LOWER+(TemperatureColourMap.UPPER-TemperatureColourMap.LOWER)*index/255f,profile):(fixedTemperature?ThermalPalette.WHITE_HOT:palette).color(index); }
    @Override protected void onMeasure(int widthSpec,int heightSpec) {
        if(vertical) { setMeasuredDimension(resolveSize(Math.round(30*getResources().getDisplayMetrics().density),widthSpec),resolveSize(Math.round(180*getResources().getDisplayMetrics().density),heightSpec)); return; }
        int height=Math.round(16*getResources().getDisplayMetrics().density+17*getResources().getDisplayMetrics().scaledDensity);
        setMeasuredDimension(MeasureSpec.getSize(widthSpec),resolveSize(height,heightSpec));
    }
    @Override protected void onDraw(Canvas canvas) {
        float density=getResources().getDisplayMetrics().density;
        if(vertical) {
            paint.setTextSize(Math.min(10*getResources().getDisplayMetrics().scaledDensity,Math.max(1,getHeight()/4f)));
            String top=adaptive?"暖":mapped?"45℃":fixedTemperature?"高":corrected?"热":"高",bottom=adaptive?"冷":mapped?"10℃":fixedTemperature?"低":corrected?"冷":"低";
            top=UiStrings.text(getContext(),top); bottom=UiStrings.text(getContext(),bottom);
            float barLeft=getWidth()-9*density,textRight=barLeft-3*density;
            float labelWidth=Math.max(paint.measureText(top),paint.measureText(bottom));
            if(mapped && profile==TemperatureProfile.HUMAN_SURFACE) labelWidth=Math.max(labelWidth,paint.measureText("35.6"));
            float availableLabel=Math.max(1,textRight-2*density);
            if(labelWidth>availableLabel && labelWidth>0) paint.setTextSize(paint.getTextSize()*availableLabel/labelWidth);
            Paint.FontMetrics metrics=paint.getFontMetrics(); float topBaseline=2*density-metrics.ascent,bottomBaseline=getHeight()-2*density-metrics.descent;
            float padding=topBaseline+metrics.descent+6*density,height=Math.max(1,bottomBaseline+metrics.ascent-6*density-padding);
            for(int i=0;i<256;i++) { paint.setColor(color(255-i)); canvas.drawRect(barLeft,padding+i*height/256f,barLeft+6*density,padding+(i+1)*height/256f,paint); }
            if(mapped) { paint.setColor(TemperatureColourMap.OVER_COLOR); canvas.drawRect(barLeft,padding-4*density,barLeft+6*density,padding,paint); paint.setColor(TemperatureColourMap.LOW_COLOR); canvas.drawRect(barLeft,padding+height,barLeft+6*density,padding+height+4*density,paint); }
            paint.setColor(0xffd3e2ed); paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(UiStrings.text(getContext(),top),barLeft-3*density,topBaseline,paint); canvas.drawText(UiStrings.text(getContext(),bottom),barLeft-3*density,bottomBaseline,paint);
            if(mapped) {
                // Keep the cold gradient references first when a short window needs fewer labels.
                float[] ticks=profile==TemperatureProfile.HUMAN_SURFACE?HUMAN_TICKS:OBJECT_TICKS;
                float[] baselines=labelStarts; baselines[0]=topBaseline; baselines[1]=bottomBaseline; int count=2; float gap=metrics.descent-metrics.ascent+2*density;
                for(float temperature:ticks) { float y=padding+(TemperatureColourMap.UPPER-temperature)*height/(TemperatureColourMap.UPPER-TemperatureColourMap.LOWER),baseline=y-(metrics.ascent+metrics.descent)/2;
                    boolean fits=true; for(int i=0;i<count;i++) if(Math.abs(baseline-baselines[i])<gap) { fits=false; break; } if(!fits) continue;
                    canvas.drawLine(barLeft-2*density,y,barLeft+6*density,y,paint); canvas.drawText(UiStrings.text(getContext(),temperature==35.6f?"35.6":Integer.toString((int)temperature)),barLeft-3*density,baseline,paint); baselines[count++]=baseline;
                }
            } return;
        }
        for(int i=0;i<256;i++) {
            paint.setColor(color(i));
            canvas.drawRect(i*getWidth()/256f,2*density,(i+1)*getWidth()/256f,12*density,paint);
        }
        paint.setTextSize(11*getResources().getDisplayMetrics().scaledDensity); paint.setColor(0xffa3b5c4);
        float y=getHeight()-3*density;
        paint.setTextAlign(Paint.Align.LEFT); canvas.drawText(UiStrings.text(getContext(),adaptive?"冷":mapped?"10℃":"信号低"),0,y,paint);
        paint.setTextAlign(Paint.Align.CENTER);
        if(mapped) {
            float[] ticks=profile==TemperatureProfile.HUMAN_SURFACE?HUMAN_TICKS:OBJECT_TICKS;
            float[] lefts=labelStarts,rights=labelEnds; lefts[0]=0; rights[0]=paint.measureText("10℃"); lefts[1]=getWidth()-paint.measureText("45℃"); rights[1]=getWidth(); int count=2;
            for(float temperature:ticks) { float x=(temperature-TemperatureColourMap.LOWER)*getWidth()/(TemperatureColourMap.UPPER-TemperatureColourMap.LOWER); String label=temperature==35.6f?"35.6":Integer.toString((int)temperature); float half=paint.measureText(label)/2; boolean fits=true;
                for(int i=0;i<count;i++) if(x-half<rights[i]+3*density && x+half>lefts[i]-3*density) { fits=false; break; } if(!fits) continue;
                canvas.drawLine(x,12*density,x,16*density,paint); canvas.drawText(UiStrings.text(getContext(),label),x,y,paint); lefts[count]=x-half; rights[count++]=x+half;
            }
        } else canvas.drawText(UiStrings.text(getContext(),adaptive?"自适应彩虹 · 无固定 ℃ 刻度":fixedTemperature?"灰度 · 温标不可用":"相对信号配色"),getWidth()/2f,y,paint);
        paint.setTextAlign(Paint.Align.RIGHT); canvas.drawText(UiStrings.text(getContext(),adaptive?"暖":mapped?"45℃":"信号高"),getWidth(),y,paint);
    }
}
