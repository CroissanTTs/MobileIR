// SPDX-License-Identifier: MIT
package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class UiTextTest {
    private final UiText english=new UiText(AppLanguage.ENGLISH);
    @Test public void chinesePresentationRetainsCanonicalSource() {
        String message="框内温度 >40℃，均温不可用";
        assertEquals(message,new UiText(AppLanguage.CHINESE).text(message));
        assertEquals(message,new UiText(null).text(message));
    }
    @Test public void completeMessagesHaveReadableEnglish() {
        assertEquals("Waiting for device",english.text("等待设备"));
        assertEquals("Connect the thermal camera to USB-C and allow device access",english.text("将热成像设备连接至手机 USB-C 接口，并允许应用访问设备"));
        assertEquals("Box temperature >40℃; average unavailable",english.text("框内温度 >40℃，均温不可用"));
    }
    @Test public void composedStatusesPreserveSensorNumbersAndUnits() {
        assertEquals("Rear camera · RGB capture started",english.text("后置摄像头 · 可见光采集已启动"));
        assertEquals("Valid 63 / 84 pixels",english.text("有效 63 / 84 像素"));
        assertEquals("USB connected · Live capture",english.text("USB 已连接 · 实时采集"));
        assertEquals("Compensation 0.5 m · Not measured distance",english.text("补偿 0.5 m · 非实测距离"));
        assertEquals("Stable · Last 3 s range 0.12 ℃ · Trend +0.003 ℃/s · 31 samples",english.text("读数稳定 · 近3秒波动 0.12 ℃ · 趋势 +0.003 ℃/秒 · 31 样本"));
    }
    @Test public void translatingTwiceLeavesEnglishAndProtocolIdentifiersIntact() {
        String source="RGB 与热像未及时配对，当前显示纯热像";
        String translated=english.text(source);
        assertFalse(translated.matches(".*[\\p{IsHan}].*"));
        assertEquals(translated,english.text(translated));
        assertEquals("SetDetectIndex=3 / USB 0BDA:3901 / 28～40℃",english.text("SetDetectIndex=3 / USB 0BDA:3901 / 28～40℃"));
        assertEquals("",english.text(null));
    }
    @Test public void liveFrameGuidanceAndFaceStatisticsRemainComplete() {
        String adaptive="热力彩虹 自动 · 相对冷暖 · 暖色按同帧估算温区约束 · 未知温标 23/10800，仅比较温差";
        assertEquals("Auto rainbow · Relative warmth · Warm colors guided by same-frame temperature estimates · Unknown scale 23/10800; compare differences only",english.text(adaptive));
        String face="有效 12 / 36 像素 · 方框内全像素统计\n30＜T≤40℃ · 排除 ≤30℃ 20 / >40℃ 3 / 无效 1 个像素";
        assertEquals("Valid 12 / 36 pixels · Every pixel in the box\n30＜T≤40℃ · Excluded ≤30℃ 20 / >40℃ 3 / Invalid 1 pixels",english.text(face));
        assertEquals("Full shutter calibration; about 3 s",english.text("完整快门校正中，约 3 秒"));
        assertEquals("Independent algorithm: Differential signal outside range; relative warmth for now",english.text("独立算法：差分信号超出范围；暂时观察相对冷暖"));
    }
    @Test public void formattingBeforeOrAfterTranslationKeepsTheSameMeasurement() {
        String template="读数仍变化 · 波动 %.2f ℃ · 趋势 %+.3f ℃/秒 · 保持目标与距离";
        String first=String.format(java.util.Locale.ROOT,english.text(template),0.25,-0.013);
        String second=english.text(String.format(java.util.Locale.ROOT,template,0.25,-0.013));
        assertEquals("Still changing · Range 0.25 ℃ · Trend -0.013 ℃/s · Keep target and distance steady",first);
        assertEquals(first,second);
    }
    @Test public void labelsDerivedFromCanonicalCameraAndRainbowStringsTranslateCompletely() {
        assertEquals("Align rear lens",english.text("对齐"+"后置摄像头".replace("摄像头","镜头")));
        assertEquals("Align front lens",english.text("对齐"+"前置摄像头".replace("摄像头","镜头")));
        String rainbow="热力彩虹 自动 · 相对冷暖 · 温标未确认";
        assertEquals("Relative warmth · Temperature scale unconfirmed",english.text(rainbow.replace("热力彩虹 自动 · ","")));
    }
    @Test public void pointChoiceAndSnapshotCaptionUseEnglishWithoutChangingTheReading() {
        assertEquals("Point",english.text("测点"));
        assertEquals("Point  36.5℃",english.text("测点  36.5℃"));
        assertEquals("Point  >40℃",english.text("测点  >40℃"));
        assertEquals("Point  —",english.text("测点  —"));
        assertEquals("测点  36.5℃",new UiText(AppLanguage.CHINESE).text("测点  36.5℃"));
    }
    @Test public void acquisitionAndCalibrationFailuresKeepCountsAndThresholds() {
        assertEquals("Connection stopped: USB response timed out 128/22320",english.text("连接停止：USB 响应超时 128/22320"));
        assertEquals("USB response length invalid",english.text("USB 响应长度异常"));
        assertEquals("Independent algorithm: Internal temperature outside available FPA calibration range; relative warmth for now",english.text("独立算法：内部温度超出可用 FPA 校准区间；暂时观察相对冷暖"));
        assertEquals("Active device calibration range invalid",english.text("设备活动档位越界"));
        assertEquals("Device near/far temperature coefficients missing",english.text("设备近远测温系数缺失"));
        assertEquals("Internal FPA drift reached 1.5℃; recalibrate",english.text("内部 FPA 温漂达到 1.5℃，需要重新校正"));
        assertEquals("Shutter reference older than 30 s; recalibrate",english.text("快门参考已超过 30 秒，需要重新校正"));
        assertEquals("Accuracy unverified (no reference temperature)",english.text("未核验（缺少参考温度）"));
    }
}
