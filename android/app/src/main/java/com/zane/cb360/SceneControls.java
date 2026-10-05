package com.zane.cb360;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One consistent target/mount/lens selector shared by both image tabs. */
final class SceneControls extends LinearLayout {
    interface Listener { void selected(InspectionScene scene); }
    SceneControls(Context context,InspectionScene selected,float distance,Listener listener) {
        super(context);setOrientation(VERTICAL);
        LinearLayout row=new LinearLayout(context);
        for(InspectionScene scene:InspectionScene.values()) {
            Button choice=new Button(context);choice.setText(UiStrings.text(getContext(),scene==InspectionScene.OBJECT?"物体":scene.label));
            choice.setTextSize(14);choice.setTypeface(Typeface.DEFAULT,Typeface.BOLD);choice.setAllCaps(false);choice.setSingleLine(true);
            choice.setMinWidth(0);choice.setMinimumWidth(0);choice.setMinHeight(0);choice.setMinimumHeight(0);choice.setPadding(dp(4),0,dp(4),0);choice.setGravity(Gravity.CENTER);
            boolean active=scene==selected;choice.setSelected(active);choice.setTextColor(active?UiTheme.ACCENT:UiTheme.TEXT);
            GradientDrawable plate=new GradientDrawable();plate.setColor(active?UiTheme.SELECTED:UiTheme.CONTROL);plate.setCornerRadius(dp(12));choice.setBackground(plate);
            choice.setContentDescription(UiStrings.text(getContext(),"使用场景："+scene.label+(active?"，已选":"")));choice.setOnClickListener(v->listener.selected(scene));
            LayoutParams p=new LayoutParams(0,dp(48),1);p.setMargins(dp(2),0,dp(2),0);row.addView(choice,p);
        }
        addView(row,new LayoutParams(-1,dp(48)));
        TextView hint=new TextView(context);hint.setText(UiStrings.text(getContext(),selected.hint(distance)));hint.setTextSize(12);hint.setTextColor(UiTheme.MUTED);hint.setPadding(dp(4),dp(8),dp(4),dp(8));
        addView(hint,new LayoutParams(-1,-2));
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
