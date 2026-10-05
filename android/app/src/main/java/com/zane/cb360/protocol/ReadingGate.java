package com.zane.cb360.protocol;

/** Conservative verification limits from the CB360 brochure, without asserting measurement accuracy. */
public final class ReadingGate {
    private ReadingGate() { }

    public static String reason(boolean calibrated, boolean shutterReference, boolean shutterClosed, boolean parametersValid, float temperature, long frameAgeMs) {
        if (!calibrated) return "未载入有效校准参数";
        if (!shutterReference) return "尚未建立快门参考";
        if (shutterClosed) return "快门关闭中";
        if (!parametersValid) return "测温参数无效";
        if (Float.isNaN(temperature) || Float.isInfinite(temperature)) return "测温结果无效";
        if (temperature < 28f || temperature > 40f) return "超出 28–40℃ 验证范围";
        if (frameAgeMs < 0) return "帧时间无效";
        if (frameAgeMs > 1500) return "画面已过期";
        return null;
    }
}
