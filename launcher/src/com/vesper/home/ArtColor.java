package com.vesper.home;

import android.graphics.Bitmap;
import android.graphics.Color;

/**
 * Finds the colour that gives a piece of artwork its character, for the accent and the glow behind Home.
 * It started from Veil's ArtColor (github.com/trbrnt/Veil, Copyright trbrnt, GPL-3.0), by way of Horizon Home Kit.
 *
 * The artwork is shrunk to a few hundred pixels and each pixel goes into one cell of a 6x6x6 colour cube.
 * A pixel's vote is its colourfulness (how far its strongest channel rises above its weakest), squared, times
 * its brightness, so a small red title outvotes a big grey sky and dark shadows hardly count. Cells also
 * get half the votes of the cells touching them, so one colour that straddles a cell border isn't split in two.
 */
final class ArtColor {
    private ArtColor() {}

    private static final int N = 6;           // cells per channel
    private static final int MIN_CHROMA = 40; // below this a pixel is grey
    private static final int MIN_BRIGHT = 50; // below this a pixel is shadow

    /** The artwork's most characterful colour, or null when it's essentially grey. */
    static Integer extract(Bitmap bmp) {
        if (bmp == null || bmp.getWidth() <= 0 || bmp.getHeight() <= 0) return null;
        try {
            int w = 48, h = Math.max(1, Math.round(48f * bmp.getHeight() / bmp.getWidth()));
            Bitmap small = Bitmap.createScaledBitmap(bmp, w, h, true);
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);
            if (small != bmp) small.recycle();

            float[] vote = new float[N * N * N], sumR = new float[N * N * N], sumG = new float[N * N * N], sumB = new float[N * N * N];
            for (int c : px) {
                int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                int hi = Math.max(r, Math.max(g, b)), chroma = hi - Math.min(r, Math.min(g, b));
                if (chroma < MIN_CHROMA || hi < MIN_BRIGHT) continue;
                float v = (chroma / 255f) * (chroma / 255f) * (hi / 255f);
                int cell = cell(r * N / 256, g * N / 256, b * N / 256);
                vote[cell] += v;
                sumR[cell] += v * r; sumG[cell] += v * g; sumB[cell] += v * b;
            }

            int best = -1;
            float bestScore = 0.6f; // about one fully saturated pixel; less than that and the art is grey
            for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) for (int k = 0; k < N; k++) {
                int cell = cell(i, j, k);
                if (vote[cell] <= 0f) continue;
                float score = vote[cell] + 0.5f * (at(vote, i - 1, j, k) + at(vote, i + 1, j, k) + at(vote, i, j - 1, k)
                        + at(vote, i, j + 1, k) + at(vote, i, j, k - 1) + at(vote, i, j, k + 1));
                if (score > bestScore) { bestScore = score; best = cell; }
            }
            if (best < 0) return null;
            float v = vote[best];
            return Color.rgb(Math.round(sumR[best] / v), Math.round(sumG[best] / v), Math.round(sumB[best] / v));
        } catch (Throwable t) {
            return null;
        }
    }

    private static int cell(int r, int g, int b) { return (r * N + g) * N + b; }

    private static float at(float[] vote, int r, int g, int b) {
        return r < 0 || g < 0 || b < 0 || r >= N || g >= N || b >= N ? 0f : vote[cell(r, g, b)];
    }

    /** Raised until the strongest channel is full, keeping the hue. */
    private static float[] atFullBrightness(int c) {
        float r = Color.red(c), g = Color.green(c), b = Color.blue(c);
        float k = 255f / Math.max(1f, Math.max(r, Math.max(g, b)));
        return new float[] {r * k, g * k, b * k};
    }

    /** Moves each channel toward white by t (0 = unchanged, 1 = white). */
    private static int towardWhite(float[] rgb, float t) {
        return Color.rgb(Math.round(rgb[0] + (255f - rgb[0]) * t), Math.round(rgb[1] + (255f - rgb[1]) * t),
                Math.round(rgb[2] + (255f - rgb[2]) * t));
    }

    /**
     * The accent: light enough that dark text on it stays readable, never neon. At full brightness, then
     * mixed with white until it's at least half as light as white, and always by a fifth or more.
     */
    static int asAccent(int c) {
        float[] rgb = atFullBrightness(c);
        float light = (0.2126f * rgb[0] + 0.7152f * rgb[1] + 0.0722f * rgb[2]) / 255f;
        float t = light >= 0.5f ? 0f : (0.5f - light) / (1f - light);
        return towardWhite(rgb, Math.max(0.2f, t));
    }

    /**
     * The glow: full brightness, and clearly a colour. Pale colours are pushed away from white and the
     * purest ones are softened a little, so every glow is equally gentle.
     */
    static int asGlow(int c) {
        float[] rgb = atFullBrightness(c);
        float lowest = Math.min(rgb[0], Math.min(rgb[1], rgb[2]));
        float colourful = (255f - lowest) / 255f; // 0 = white, 1 = a pure colour
        if (colourful <= 0.001f) return towardWhite(rgb, 0f);
        float target = Math.max(0.5f, Math.min(0.88f, colourful));
        float k = target / colourful; // stretch or shrink each channel's distance below full
        return Color.rgb(Math.round(255f - (255f - rgb[0]) * k), Math.round(255f - (255f - rgb[1]) * k),
                Math.round(255f - (255f - rgb[2]) * k));
    }
}
