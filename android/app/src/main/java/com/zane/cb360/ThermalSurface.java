// SPDX-License-Identifier: MIT
package com.zane.cb360;

import android.content.Context;
import android.graphics.Bitmap;
import android.widget.FrameLayout;

/** Single independent preview container, shared by main and expanded layouts. */
final class ThermalSurface extends FrameLayout {
    final ThermalView preview;
    ThermalSurface(Context context, ThermalView preview) {
        super(context); this.preview=preview;
        addView(preview,new LayoutParams(-1,-1));
    }
    void setRotation(int rotation) { preview.setThermalRotation(rotation); }
    void showWaiting(String message) { preview.show(null); preview.setEmptyMessage(message); }
    void show(ThermalProcessor.Frame frame,boolean frozen) { preview.setInteractionEnabled(!frozen); }
    Bitmap snapshotBitmap() { return preview.snapshotBitmap(); }
}
