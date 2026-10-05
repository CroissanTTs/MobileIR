package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class ThermalPaletteTest {
    @Test public void savedPreferencesKeepTheSamePaletteNamesOrderAndLabels() {
        String[] names={"RAINBOW","IRON","WHITE_HOT","BLACK_HOT","LAVA","HOT_IRON","ARCTIC"};
        String[] labels={"热力彩虹","铁红","白热","黑热","熔岩","热铁","北极"};
        ThermalPalette[] palettes=ThermalPalette.values();
        assertEquals(names.length,palettes.length);
        for(int i=0;i<names.length;i++) {
            assertEquals(names[i],palettes[i].name());
            assertEquals(labels[i],palettes[i].label);
        }
    }

    @Test public void rainbowUsesRoundedJetAnchorsWithoutExternalResources() {
        int[] levels={0,32,64,96,128,160,192,224,255};
        int[] colours={0xff000080,0xff0001ff,0xff0081ff,0xff02fffe,0xff82ff7e,
                0xfffffd00,0xffff7d00,0xfffc0000,0xff800000};
        try {
            for(int i=0;i<levels.length;i++)
                assertEquals("Jet level "+levels[i],colours[i],ThermalPalette.RAINBOW.color(levels[i]));
        } catch(ExceptionInInitializerError error) {
            fail("Formula colours must initialize without external resources: "+error.getCause());
        }
    }

    @Test public void grayscaleMapsEveryLevelInOppositeDirections() {
        for(int level=0;level<256;level++) {
            int inverse=255-level;
            assertEquals(0xff000000|(level<<16)|(level<<8)|level,ThermalPalette.WHITE_HOT.color(level));
            assertEquals(0xff000000|(inverse<<16)|(inverse<<8)|inverse,ThermalPalette.BLACK_HOT.color(level));
        }
    }

    @Test public void independentWarmAndColdGradientsHaveDistinctChannelProgressions() {
        assertEquals(0xff000000,ThermalPalette.IRON.color(0));
        assertEquals(0xffaa0000,ThermalPalette.IRON.color(85));
        assertEquals(0xffff5500,ThermalPalette.IRON.color(170));
        assertEquals(0xffffffff,ThermalPalette.IRON.color(255));
        assertEquals(0xff000000,ThermalPalette.LAVA.color(0));
        assertEquals(0xffaa1c03,ThermalPalette.LAVA.color(85));
        assertEquals(0xffff7132,ThermalPalette.LAVA.color(170));
        assertEquals(0xffffffff,ThermalPalette.LAVA.color(255));
        assertEquals(0xff000000,ThermalPalette.HOT_IRON.color(0));
        assertEquals(0xffff0000,ThermalPalette.HOT_IRON.color(85));
        assertEquals(0xffffff00,ThermalPalette.HOT_IRON.color(170));
        assertEquals(0xffffffff,ThermalPalette.HOT_IRON.color(255));
        assertEquals(0xff000040,ThermalPalette.ARCTIC.color(0));
        assertEquals(0xff1c5580,ThermalPalette.ARCTIC.color(85));
        assertEquals(0xff71aabf,ThermalPalette.ARCTIC.color(170));
        assertEquals(0xffffffff,ThermalPalette.ARCTIC.color(255));
        for(ThermalPalette palette:new ThermalPalette[]{ThermalPalette.IRON,ThermalPalette.LAVA,
                ThermalPalette.HOT_IRON,ThermalPalette.ARCTIC}) {
            for(int level=1;level<256;level++) for(int shift=0;shift<=16;shift+=8)
                assertTrue(palette.name()+" channel "+shift,
                        ((palette.color(level)>>>shift)&255)>=((palette.color(level-1)>>>shift)&255));
        }
    }

    @Test public void everyPaletteRejectsLevelsOutsideTheByteRange() {
        for(ThermalPalette palette:ThermalPalette.values()) {
            assertThrows(IllegalArgumentException.class,()->palette.color(-1));
            assertThrows(IllegalArgumentException.class,()->palette.color(256));
        }
    }

    @Test public void consumersReceiveAnOpaqueDefensiveCopyOfAll256Colours() {
        for(ThermalPalette palette:ThermalPalette.values()) {
            int[] before=palette.colors(),copy=palette.colors();
            assertEquals(256,copy.length);
            assertNotSame(before,copy);
            for(int level=0;level<256;level++) {
                assertEquals(255,copy[level]>>>24);
                assertEquals(copy[level],palette.color(level));
                copy[level]=0;
            }
            assertArrayEquals(before,palette.colors());
        }
    }
}
