// SPDX-License-Identifier: MIT
package com.zane.cb360;

/**
 * Java port of the private, blackbox-derived 2026-10-05 CB360 image candidate.
 * Provenance: docs/PROVENANCE.md. Not a strict clean-room claim.
 * Runtime computation uses only raw samples and supplied calibration; no JNI,
 * vendor executable, or recorded vendor output is loaded here.
 *
 * Supported path: 120x92 nonnegative signed-short detector samples, positive
 * unflagged Q13 gains, default raw temporal filter, and 120x90 signed output.
 * Each instance belongs to one ordered stream. Calibration updates retain raw
 * history; construct a new instance to start a new stream.
 */
public final class IndependentImageCore {
    private static final int WIDTH = 120, HEIGHT = 92, SAMPLES = WIDTH * HEIGHT;
    private static final int VISIBLE_START = WIDTH * 2;
    private static final int[] TEMPORAL_WEIGHTS = temporalWeights();
    private short[] reference, gain, previous;
    private int avgB;

    public static final class Result {
        public final short[] y16;
        public final int avgB;
        private Result(short[] y16, int avgB) { this.y16 = y16; this.avgB = avgB; }
    }

    public IndependentImageCore(short[] reference, short[] gainTable) {
        setCalibration(reference, gainTable);
    }

    /** Copies both arrays after validation; an invalid update preserves state. */
    public void setCalibration(short[] newReference, short[] gainTable) {
        checkSamples(newReference, "reference");
        checkSamples(gainTable, "gain");
        int total = 0;
        for (int i = 0; i < SAMPLES; i++) {
            if (gainTable[i] == 0)
                throw new IllegalArgumentException("Zero/flagged gain repair is outside the validated image path");
            total += newReference[i];
        }
        short[] ownedReference = newReference.clone(), ownedGain = gainTable.clone();
        reference = ownedReference; gain = ownedGain; avgB = total / SAMPLES;
    }

    /** A rejected frame never advances history or changes caller-owned data. */
    public Result process(short[] originalRaw) {
        checkSamples(originalRaw, "raw");
        // Match the candidate's pre-filter domain guard, including overflow.
        checkCorrection(originalRaw);
        short[] filtered = previous == null ? originalRaw.clone() : filter(originalRaw);
        short[] y16 = correct(filtered);
        previous = filtered;
        return new Result(y16, avgB);
    }

    private static void checkSamples(short[] data, String name) {
        if (data == null || data.length != SAMPLES)
            throw new IllegalArgumentException(name + " requires 11040 detector samples");
        for (short sample : data) if (sample < 0)
            throw new IllegalArgumentException(name + " leaves the validated nonnegative signed-short domain");
    }

    private int corrected(short[] raw, int i) {
        // Signed integer division truncates toward zero, including negative deltas.
        return (raw[i] - reference[i]) * gain[i] / 8192 + avgB;
    }

    private void checkCorrection(short[] raw) {
        for (int i = VISIBLE_START; i < SAMPLES; i++) {
            int value = corrected(raw, i);
            if (value < Short.MIN_VALUE || value > Short.MAX_VALUE)
                throw new IllegalArgumentException("Corrected signal leaves the validated signed-short domain");
        }
    }

    private short[] correct(short[] raw) {
        short[] output = new short[SAMPLES - VISIBLE_START];
        for (int i = VISIBLE_START; i < SAMPLES; i++) {
            int value = corrected(raw, i);
            if (value < Short.MIN_VALUE || value > Short.MAX_VALUE)
                throw new IllegalArgumentException("Corrected signal leaves the validated signed-short domain");
            output[i - VISIBLE_START] = (short) value;
        }
        return output;
    }

    private short[] filter(short[] current) {
        int[] delta = new int[SAMPLES], horizontal = new int[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) delta[i] = Math.abs(current[i] - previous[i]);
        // Replicated borders and separable sliding sums give the exact integer
        // 5x5 sum without 25 neighborhood reads per detector sample.
        for (int row = 0; row < HEIGHT; row++) {
            int start = row * WIDTH;
            int sum = 3 * delta[start] + delta[start + 1] + delta[start + 2];
            for (int x = 0; x < WIDTH; x++) {
                horizontal[start + x] = sum;
                sum += delta[start + Math.min(WIDTH - 1, x + 3)]
                        - delta[start + Math.max(0, x - 2)];
            }
        }
        short[] output = new short[SAMPLES];
        for (int x = 0; x < WIDTH; x++) {
            int sum = 3 * horizontal[x] + horizontal[WIDTH + x] + horizontal[2 * WIDTH + x];
            for (int row = 0; row < HEIGHT; row++) {
                int i = row * WIDTH + x, difference = sum / 25;
                int weight = difference < TEMPORAL_WEIGHTS.length ? TEMPORAL_WEIGHTS[difference] : 0;
                output[i] = (short) ((weight * previous[i] + (4096 - weight) * current[i]) >> 12);
                sum += horizontal[Math.min(HEIGHT - 1, row + 3) * WIDTH + x]
                        - horizontal[Math.max(0, row - 2) * WIDTH + x];
            }
        }
        return output;
    }

    private static int[] temporalWeights() {
        int[] result = new int[1024];
        for (int difference = 0; difference < result.length; difference++) {
            float d = difference;
            float exponent = (float) Math.exp(-0.5f * d * d / 2500f);
            float ratio = 2f * exponent / (1f + exponent);
            float power = (float) Math.pow(ratio, 5f);
            result[difference] = (int) (4096f * power);
        }
        return result;
    }
}
