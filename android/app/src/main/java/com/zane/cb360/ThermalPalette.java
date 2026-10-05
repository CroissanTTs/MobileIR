package com.zane.cb360;

/** Independently generated display gradients. Each channel is rounded to an opaque RGB byte. */
public enum ThermalPalette {
    // Keep the existing order: saved appearance preferences use these ordinals.
    // Conventional jet: blue, cyan, yellow, red.
    RAINBOW("热力彩虹",t->1.5-Math.abs(4*t-3),t->1.5-Math.abs(4*t-2),t->1.5-Math.abs(4*t-1)),
    IRON("铁红",t->2*t,t->2*t-1,t->4*t-3),
    WHITE_HOT("白热",t->t,t->t,t->t),
    BLACK_HOT("黑热",t->1-t,t->1-t,t->1-t),
    LAVA("熔岩",t->2*t,t->t*t,t->t*t*t*t),
    HOT_IRON("热铁",t->3*t,t->3*t-1,t->3*t-2),
    ARCTIC("北极",t->t*t,t->t,t->.25+.75*t);

    public final String label;
    private final int[] colours;
    private interface Channel { double value(double t); }

    ThermalPalette(String label,Channel red,Channel green,Channel blue) {
        this.label=label;
        colours=new int[256];
        for(int level=0;level<colours.length;level++) {
            double t=level/255d;
            colours[level]=0xff000000|(channel(red.value(t))<<16)|(channel(green.value(t))<<8)|channel(blue.value(t));
        }
    }
    public int color(int level) {
        if(level<0 || level>255) throw new IllegalArgumentException("色阶超出范围");
        return colours[level];
    }
    public int[] colors() { return colours.clone(); }
    private static int channel(double value) {
        // Division by 255 can place an exact half-byte tie just below its mathematical value.
        return (int)Math.round(255*Math.max(0,Math.min(1,value))+1e-10);
    }
}
