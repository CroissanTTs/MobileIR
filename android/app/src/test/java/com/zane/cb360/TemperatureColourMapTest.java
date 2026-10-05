package com.zane.cb360;

import java.util.Arrays;
import java.util.Locale;
import java.security.MessageDigest;
import org.junit.Test;
import static org.junit.Assert.*;

public class TemperatureColourMapTest {
    @Test public void tenTwentyAndTwentySevenPreserveDifferentColdColours() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            int ten=TemperatureColourMap.color(10,profile),twenty=TemperatureColourMap.color(20,profile),twentySeven=TemperatureColourMap.color(27,profile);
            assertNotEquals("10 and 20℃ must preserve a cold difference",ten,twenty);
            assertNotEquals("20 and 27℃ must preserve a cold difference",twenty,twentySeven);
            assertNotEquals(ten,twentySeven);
        }
    }
    @Test public void lowPixelCountStartsStrictlyBelowTenDegrees() {
        float[] source=new float[10800]; Arrays.fill(source,Float.NaN);
        float[] temperatures={9.99f,10,20,27,28,45,46};
        System.arraycopy(temperatures,0,source,0,temperatures.length);
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            TemperatureColourMap.Result result=TemperatureColourMap.render(source,profile);
            assertEquals(7,result.validPixels); assertEquals("Only <10℃ is the low band",1,result.lowPixels);
            assertEquals(1,result.overPixels); assertEquals(10793,result.unknownPixels);
        }
    }
    @Test public void coldBandMeetsExistingTwentyEightGreenWithoutAColourJump() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            int green=TemperatureColourMap.color(28,profile);
            assertEquals(0xff14b866,green);
            assertTrue("The 28℃ boundary is continuous",channelDistance(green,TemperatureColourMap.color(Math.nextAfter(28f,Double.NEGATIVE_INFINITY),profile))<=1);
        }
    }
    @Test public void thirtyFourDegreesIsYellowOrangeInsteadOfBlue() {
        int color=TemperatureColourMap.color(34,ThermalPalette.RAINBOW);
        int red=(color>>>16)&255,green=(color>>>8)&255,blue=color&255;
        assertTrue("34℃ must be yellow/orange: "+Integer.toHexString(color),red>=green && red>blue+80 && green>blue+40);
    }
    @Test public void thirtyFivePointSixDegreesIsWarmRatherThanCyan() {
        int color=TemperatureColourMap.color(35.6f,ThermalPalette.RAINBOW);
        int red=(color>>>16)&255,green=(color>>>8)&255,blue=color&255;
        assertTrue("35.6℃ must be warm orange/red: "+Integer.toHexString(color),red>green+30 && green>blue+20);
    }
    @Test public void fortyThroughFortyFiveShareOneRedColour() {
        int red=TemperatureColourMap.color(40,ThermalPalette.RAINBOW);
        for(float c:new float[]{40,41,42,43,44,45}) assertEquals("40–45℃ use one red",red,TemperatureColourMap.color(c,ThermalPalette.RAINBOW));
    }
    @Test public void sameThirtyDegreesKeepsItsColourAcrossDifferentBackgrounds() {
        float[] cool=new float[10800],hot=new float[10800]; Arrays.fill(cool,10); Arrays.fill(hot,50);
        int point=45*120+60; cool[point]=hot[point]=30;
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            assertEquals(TemperatureColourMap.render(cool,profile).pixels[point],TemperatureColourMap.render(hot,profile).pixels[point]);
            assertEquals(0xffffe45c,TemperatureColourMap.render(cool,profile).pixels[point]);
        }
    }
    @Test public void tenAndFortyFiveAreInclusiveFixedEndpoints() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(10,profile));
            assertEquals(0xff14b866,TemperatureColourMap.color(28,profile));
            assertEquals(0xfff52a35,TemperatureColourMap.color(45,profile));
            assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(Math.nextAfter(10f,Double.NEGATIVE_INFINITY),profile));
            assertEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.color(Math.nextUp(45f),profile));
        }
    }
    @Test public void fixedSpecialColoursDoNotDependOnPaletteOrScene() {
        for(ThermalPalette palette:ThermalPalette.values()) {
            assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(10,palette));
            assertEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.color(50,palette));
            assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(-Float.MAX_VALUE,palette));
            assertEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.color(Float.MAX_VALUE,palette));
        }
        assertNotEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.OVER_COLOR);
        assertNotEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.UNKNOWN_COLOR);
        assertNotEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.UNKNOWN_COLOR);
    }
    @Test public void nonfiniteInputsUseUnknownColour() {
        for(float value:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY})
            for(ThermalPalette palette:ThermalPalette.values())
                assertEquals(TemperatureColourMap.UNKNOWN_COLOR,TemperatureColourMap.color(value,palette));
    }
    @Test public void middleBandInterpolatesContinuouslyBetweenColourAnchors() {
        assertEquals(0xffffcb4c,TemperatureColourMap.color(32,TemperatureProfile.OBJECT));
        assertEquals(0xffff9c33,TemperatureColourMap.color(35,TemperatureProfile.OBJECT));
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            for(float value:new float[]{30,34,35,35.6f,36,37,38,39,40,42}) {
                int at=TemperatureColourMap.color(value,profile);
                int before=TemperatureColourMap.color(value-.0001f,profile),after=TemperatureColourMap.color(value+.0001f,profile);
                assertTrue("No artificial jump at an in-band knot",channelDistance(at,before)<=1 && channelDistance(at,after)<=1);
            }
        }
    }
    @Test public void resultCountsAllFinitePixelsAndReportsItsApproximateScale() {
        float[] source=new float[10800]; Arrays.fill(source,Float.NaN);
        source[0]=9.9f; source[1]=28; source[2]=45; source[3]=45.1f;
        source[4]=Float.NaN; source[5]=Float.POSITIVE_INFINITY; source[6]=Float.NEGATIVE_INFINITY; source[7]=30;
        TemperatureColourMap.Result result=TemperatureColourMap.render(source,ThermalPalette.IRON);
        assertEquals(10800,result.pixels.length); assertEquals(5,result.validPixels);
        assertEquals(1,result.lowPixels); assertEquals(1,result.overPixels); assertEquals(10795,result.unknownPixels);
        assertTrue(result.mapped); assertTrue(result.status.contains("固定估算温标"));
        assertTrue(result.status.contains("28–45")); assertTrue(result.status.contains("精度未核验"));
        assertSame(TemperatureProfile.OBJECT,result.profile);
        assertTrue(result.status.contains(TemperatureProfile.OBJECT.label));
        assertEquals(TemperatureColourMap.UNKNOWN_COLOR,result.pixels[5]);
    }
    @Test public void oneValidEstimateIsEnoughToReportMapped() {
        float[] source=new float[10800]; Arrays.fill(source,Float.NaN); source[123]=30;
        TemperatureColourMap.Result result=TemperatureColourMap.render(source,ThermalPalette.ARCTIC);
        assertTrue(result.mapped); assertEquals(1,result.validPixels); assertEquals(10799,result.unknownPixels);
    }
    @Test public void anEntirelyUnknownFrameDoesNotClaimAnAvailableScale() {
        float[] source=new float[10800]; Arrays.fill(source,Float.NaN);
        TemperatureColourMap.Result result=TemperatureColourMap.render(source,ThermalPalette.WHITE_HOT);
        assertFalse(result.mapped); assertEquals(0,result.validPixels); assertEquals(0,result.lowPixels); assertEquals(0,result.overPixels);
        assertEquals(10800,result.unknownPixels); assertTrue(result.status.contains("无有效温标"));
        for(int pixel:result.pixels) assertEquals(TemperatureColourMap.UNKNOWN_COLOR,pixel);
    }
    @Test public void inputsAndResultsAreOwnedSeparatelyAcrossRenders() {
        float[] source=new float[10800]; Arrays.fill(source,30); float[] before=source.clone();
        TemperatureColourMap.Result first=TemperatureColourMap.render(source,ThermalPalette.LAVA);
        TemperatureColourMap.Result second=TemperatureColourMap.render(source,ThermalPalette.LAVA);
        assertArrayEquals(before,source,0); assertNotSame(first.pixels,second.pixels);
        int expected=second.pixels[0]; source[0]=50; first.pixels[0]=0;
        assertEquals(expected,second.pixels[0]); assertEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.render(source,ThermalPalette.LAVA).pixels[0]);
    }
    @Test public void incompleteInputsAndMissingPaletteAreRejected() {
        assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(null,ThermalPalette.RAINBOW));
        for(int length:new int[]{0,1,10799,10801})
            assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(new float[length],ThermalPalette.RAINBOW));
        assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(new float[10800],(ThermalPalette)null));
        assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.color(Float.NaN,(ThermalPalette)null));
    }

    @Test public void objectAnchorsExpressGreenYellowOrangeAndOneRedBand() {
        float[] temperatures={28,30,34,36,38,40,45};
        int[] colors={0xff14b866,0xffffe45c,0xffffb13b,0xffff872b,0xfff55429,0xfff52a35,0xfff52a35};
        for(int i=0;i<temperatures.length;i++) assertEquals(colors[i],TemperatureColourMap.color(temperatures[i],TemperatureProfile.OBJECT));
    }
    @Test public void humanSurfaceAddsWarmOrangeRedDetailWithoutChangingTheLimits() {
        float[] temperatures={28,30,34,35,35.6f,36,37,38,39,40,45};
        int[] colors={0xff14b866,0xffffe45c,0xffffbd47,0xffffa33d,0xffff8b2e,0xfff97828,
                0xfff35f28,0xffd84927,0xffae2e34,0xfff52a35,0xfff52a35};
        for(int i=0;i<temperatures.length;i++) assertEquals(colors[i],TemperatureColourMap.color(temperatures[i],TemperatureProfile.HUMAN_SURFACE));
        assertNotEquals(TemperatureColourMap.color(37,TemperatureProfile.OBJECT),TemperatureColourMap.color(37,TemperatureProfile.HUMAN_SURFACE));
        int orange=TemperatureColourMap.color(35.6f,TemperatureProfile.HUMAN_SURFACE);
        assertTrue(((orange>>>16)&255)>((orange>>>8)&255)+60);
        assertTrue(((orange>>>8)&255)>(orange&255)+60);
    }
    @Test public void humanThirtyEightThirtyNineAndFortyDifferInHueAndBrightness() {
        int a=TemperatureColourMap.color(38,TemperatureProfile.HUMAN_SURFACE);
        int b=TemperatureColourMap.color(39,TemperatureProfile.HUMAN_SURFACE);
        int c=TemperatureColourMap.color(40,TemperatureProfile.HUMAN_SURFACE);
        assertTrue(channelDistance(a,b)>=70); assertTrue(channelDistance(b,c)>=70);
        assertTrue(Math.abs(luma(a)-luma(b))>=15); assertTrue(Math.abs(luma(b)-luma(c))>=15);
    }
    @Test public void everyProfileUsesTheSameRedThroughoutFortyToFortyFive() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            int red=TemperatureColourMap.color(40,profile);
            for(int i=0;i<=100;i++) assertEquals(red,TemperatureColourMap.color(40+i*.05f,profile));
            assertTrue(((red>>>16)&255)>((red>>>8)&255)+150);
        }
    }
    @Test public void allFactoryPaletteCompatibilityEntrancesUseTheObjectProfile() {
        float[] temperatures=new float[10800];
        for(int i=0;i<temperatures.length;i++) temperatures[i]=i%47==0?Float.NaN:10+40*i/(temperatures.length-1f);
        TemperatureColourMap.Result expected=TemperatureColourMap.render(temperatures,TemperatureProfile.OBJECT);
        for(ThermalPalette palette:ThermalPalette.values()) {
            for(float c:new float[]{9,10,16,20,22,27,28,30,34,35.6f,38,39,40,45,50,Float.NaN})
                assertEquals(TemperatureColourMap.color(c,TemperatureProfile.OBJECT),TemperatureColourMap.color(c,palette));
            TemperatureColourMap.Result legacy=TemperatureColourMap.render(temperatures,palette);
            assertArrayEquals(expected.pixels,legacy.pixels); assertSame(TemperatureProfile.OBJECT,legacy.profile);
        }
    }
    @Test public void sameHumanTemperatureKeepsItsColourAcrossDifferentBackgrounds() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            float[] cool=new float[10800],hot=new float[10800]; Arrays.fill(cool,27); Arrays.fill(hot,46);
            for(float c:new float[]{34,35.6f,38,39,40,45}) {
                cool[5432]=hot[5432]=c;
                assertEquals(TemperatureColourMap.render(cool,profile).pixels[5432],TemperatureColourMap.render(hot,profile).pixels[5432]);
            }
        }
    }
    @Test public void everyProfilePreservesCountsUnknownsInputAndOutputOwnership() {
        float[] temperatures=new float[10800]; Arrays.fill(temperatures,Float.NaN);
        temperatures[0]=9.9f; temperatures[1]=28; temperatures[2]=35.6f; temperatures[3]=45; temperatures[4]=50;
        temperatures[5]=Float.POSITIVE_INFINITY; temperatures[6]=Float.NEGATIVE_INFINITY;
        float[] before=temperatures.clone();
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            TemperatureColourMap.Result first=TemperatureColourMap.render(temperatures,profile);
            TemperatureColourMap.Result second=TemperatureColourMap.render(temperatures,profile);
            assertSame(profile,first.profile); assertTrue(first.status.contains(profile.label));
            assertEquals(5,first.validPixels); assertEquals(1,first.lowPixels); assertEquals(1,first.overPixels); assertEquals(10795,first.unknownPixels);
            assertArrayEquals(before,temperatures,0); assertNotSame(first.pixels,second.pixels);
            int expected=second.pixels[2]; first.pixels[2]=0; assertEquals(expected,second.pixels[2]);
            for(int pixel:second.pixels) assertEquals(255,pixel>>>24);
            assertFalse(first.status.contains("发热")); assertFalse(first.status.contains("体温"));
        }
    }
    @Test public void everyProfileRecognizesAllUnknownFramesAndSpecialColours() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            float[] missing=new float[10800]; Arrays.fill(missing,Float.NaN);
            TemperatureColourMap.Result result=TemperatureColourMap.render(missing,profile);
            assertFalse(result.mapped); assertEquals(10800,result.unknownPixels); assertTrue(result.status.contains(profile.label));
            for(float value:new float[]{Float.NaN,Float.POSITIVE_INFINITY,Float.NEGATIVE_INFINITY}) assertEquals(TemperatureColourMap.UNKNOWN_COLOR,TemperatureColourMap.color(value,profile));
            assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(-Float.MAX_VALUE,profile));
            assertEquals(TemperatureColourMap.OVER_COLOR,TemperatureColourMap.color(Float.MAX_VALUE,profile));
        }
    }
    @Test public void profileEntrancesRejectMissingContextAndIncompleteFrames() {
        assertEquals("物体巡查",TemperatureProfile.OBJECT.label); assertEquals("人体表面",TemperatureProfile.HUMAN_SURFACE.label);
        assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.color(Float.NaN,(TemperatureProfile)null));
        assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(new float[10800],(TemperatureProfile)null));
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(null,profile));
            for(int size:new int[]{0,1,10799,10801}) assertThrows(IllegalArgumentException.class,()->TemperatureColourMap.render(new float[size],profile));
        }
    }
    @Test public void coldAnchorsAreSharedAndUseBlueCyanThenTheExistingGreen() {
        assertEquals(10,TemperatureColourMap.LOWER,0);
        assertEquals(28,TemperatureColourMap.EMPHASIS_LOWER,0);
        assertEquals(45,TemperatureColourMap.UPPER,0);
        float[] temperatures={10,16,22,28}; int[] colors={0xff082b60,0xff135cc0,0xff18b5c4,0xff14b866};
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            for(int i=0;i<temperatures.length;i++) assertEquals(colors[i],TemperatureColourMap.color(temperatures[i],profile));
            for(float c=10;c<28;c+=.5f) {
                int color=TemperatureColourMap.color(c,profile);
                assertTrue("Cold band has no red/orange masquerading as warm",((color>>>16)&255)<=24);
                assertNotEquals(color,TemperatureColourMap.color(c+.5f,profile));
            }
        }
    }
    @Test public void everyColdKnotIsContinuousIncludingTheDarkLowerBoundary() {
        for(TemperatureProfile profile:TemperatureProfile.values())
            for(float c:new float[]{10,16,22,28}) {
                int at=TemperatureColourMap.color(c,profile);
                assertTrue(channelDistance(at,TemperatureColourMap.color(c-.0001f,profile))<=1);
                assertTrue(channelDistance(at,TemperatureColourMap.color(c+.0001f,profile))<=1);
            }
    }
    @Test public void finiteValuesBelowTenShareOneDarkColourWhileUnknownsStayGray() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            for(float c:new float[]{-Float.MAX_VALUE,-10,0,9,9.999f}) assertEquals(TemperatureColourMap.LOW_COLOR,TemperatureColourMap.color(c,profile));
            assertEquals(TemperatureColourMap.UNKNOWN_COLOR,TemperatureColourMap.color(Float.NaN,profile));
        }
    }
    @Test public void coldTemperaturesRemainBackgroundIndependentWithoutChangingInput() {
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            float[] cold=new float[10800],hot=new float[10800]; Arrays.fill(cold,9); Arrays.fill(hot,46);
            for(float c:new float[]{10.5f,16,20,22,27.99f}) {
                cold[5432]=hot[5432]=c;
                assertEquals(TemperatureColourMap.render(cold,profile).pixels[5432],TemperatureColourMap.render(hot,profile).pixels[5432]);
                assertEquals(c,cold[5432],0); assertEquals(c,hot[5432],0);
            }
        }
    }
    @Test public void entireWarmBandMatchesThePreviousReleaseByteForByte() throws Exception {
        // Captured from 0.2.6 before production changes: 17,001 samples/profile at 0.001℃.
        String[] expected={"04d6cbff02e7a2a371f7bce115c17b237b534906035e5b34b7e381f1f0bb5286",
                "50881661e03a808be299523bec72667a3f9eded20840e364da8552c8e1a33a56"};
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            for(int i=0;i<=17000;i++) {
                int color=TemperatureColourMap.color(28+i/1000f,profile);
                for(int shift=24;shift>=0;shift-=8) digest.update((byte)(color>>>shift));
            }
            StringBuilder hash=new StringBuilder(); for(byte b:digest.digest()) hash.append(String.format(Locale.ROOT,"%02x",b&255));
            assertEquals(expected[profile.ordinal()],hash.toString());
        }
    }
    @Test public void statusSeparatesTheObservationSpanFromWarmEmphasis() {
        float[] source=new float[10800]; Arrays.fill(source,20);
        for(TemperatureProfile profile:TemperatureProfile.values()) {
            TemperatureColourMap.Result result=TemperatureColourMap.render(source,profile);
            assertEquals(0,result.lowPixels); assertTrue(result.status.contains("观察 10–45℃"));
            assertTrue(result.status.contains("重点 28–45℃")); assertTrue(result.status.contains("精度未核验"));
        }
    }
    private int channelDistance(int a,int b) {
        int distance=0;
        for(int shift=0;shift<=16;shift+=8) distance+=Math.abs(((a>>>shift)&255)-((b>>>shift)&255));
        return distance;
    }
    private float luma(int color) { return .299f*((color>>>16)&255)+.587f*((color>>>8)&255)+.114f*(color&255); }
}
