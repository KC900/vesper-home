package com.vesper.home;

import android.graphics.Bitmap;

import java.nio.charset.StandardCharsets;

/**
 * Minimal, zero-dependency ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level L, Versions 1–5, up to 106 bytes).
 * Used to render a scannable local-Wi-Fi setup URL directly on the TV screen.
 */
final class QrCode {
    private static final int[] DATA_CW = {0, 19, 34, 55, 80, 108};
    private static final int[] EC_CW   = {0,  7, 10, 15, 20,  26};
    private static final int[] ALIGN   = {0,  0, 18, 22, 26,  30};

    private QrCode() {}

    /** Encodes UTF-8 text into a square boolean matrix (true = dark module). */
    static boolean[][] encode(String text) {
        byte[] payload = text.getBytes(StandardCharsets.UTF_8);
        int ver = 0;
        for (int v = 1; v <= 5; v++) {
            // 4-bit mode + 8-bit length + payload bytes + up to 4-bit terminator
            if (payload.length + 2 <= DATA_CW[v]) { ver = v; break; }
        }
        if (ver == 0) throw new IllegalArgumentException("QR payload too long: " + payload.length);

        int dataCap = DATA_CW[ver];
        int ecLen = EC_CW[ver];
        byte[] data = buildDataCodewords(payload, dataCap);
        byte[] ec = reedSolomon(data, ecLen);
        byte[] all = new byte[data.length + ec.length];
        System.arraycopy(data, 0, all, 0, data.length);
        System.arraycopy(ec, 0, all, data.length, ec.length);

        int size = 17 + 4 * ver;
        boolean[][] fn = new boolean[size][size];
        boolean[][] base = new boolean[size][size];
        drawFunctionPatterns(base, fn, ver, size);
        placeCodewords(base, fn, all, size);

        int bestMask = 0;
        int bestPenalty = Integer.MAX_VALUE;
        boolean[][] best = null;
        for (int m = 0; m < 8; m++) {
            boolean[][] cand = applyMask(base, fn, m, size);
            drawFormatBits(cand, m, size);
            int p = penalty(cand, size);
            if (p < bestPenalty) {
                bestPenalty = p;
                bestMask = m;
                best = cand;
            }
        }
        return best != null ? best : applyMask(base, fn, bestMask, size);
    }

    /** Renders the QR code to a crisp ARGB_8888 Bitmap with a 4-module white quiet zone. */
    static Bitmap toBitmap(String text, int targetPx) {
        boolean[][] m = encode(text);
        int n = m.length;
        int quiet = 4;
        int total = n + quiet * 2;
        int scale = Math.max(1, targetPx / total);
        int px = total * scale;
        int[] pixels = new int[px * px];
        java.util.Arrays.fill(pixels, 0xFFFFFFFF);
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (!m[r][c]) continue;
                int y0 = (r + quiet) * scale;
                int x0 = (c + quiet) * scale;
                for (int dy = 0; dy < scale; dy++) {
                    int rowOff = (y0 + dy) * px + x0;
                    for (int dx = 0; dx < scale; dx++) pixels[rowOff + dx] = 0xFF0A0D14;
                }
            }
        }
        Bitmap bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        bm.setPixels(pixels, 0, px, 0, 0, px, px);
        return bm;
    }

    private static byte[] buildDataCodewords(byte[] payload, int dataCap) {
        byte[] out = new byte[dataCap];
        int bitPos = 0;
        bitPos = appendBits(out, bitPos, 0b0100, 4); // Byte mode
        bitPos = appendBits(out, bitPos, payload.length, 8);
        for (byte b : payload) bitPos = appendBits(out, bitPos, b & 0xFF, 8);
        int capBits = dataCap * 8;
        int term = Math.min(4, capBits - bitPos);
        bitPos = appendBits(out, bitPos, 0, term);
        while ((bitPos & 7) != 0) bitPos++;
        int idx = bitPos / 8;
        for (int pad = 0; idx < dataCap; idx++, pad++) {
            out[idx] = (byte) ((pad & 1) == 0 ? 0xEC : 0x11);
        }
        return out;
    }

    private static int appendBits(byte[] buf, int bitPos, int val, int count) {
        for (int i = count - 1; i >= 0; i--) {
            if (((val >>> i) & 1) != 0) buf[bitPos >>> 3] |= (byte) (1 << (7 - (bitPos & 7)));
            bitPos++;
        }
        return bitPos;
    }

    private static byte[] reedSolomon(byte[] data, int ecLen) {
        int[] gen = new int[ecLen];
        gen[ecLen - 1] = 1;
        int root = 1;
        for (int i = 0; i < ecLen; i++) {
            for (int j = 0; j < ecLen; j++) {
                gen[j] = gfMul(gen[j], root);
                if (j + 1 < ecLen) gen[j] ^= gen[j + 1];
            }
            root = gfMul(root, 2);
        }
        int[] rem = new int[ecLen];
        for (byte b : data) {
            int factor = (b & 0xFF) ^ rem[0];
            System.arraycopy(rem, 1, rem, 0, ecLen - 1);
            rem[ecLen - 1] = 0;
            for (int j = 0; j < ecLen; j++) rem[j] ^= gfMul(gen[j], factor);
        }
        byte[] ec = new byte[ecLen];
        for (int i = 0; i < ecLen; i++) ec[i] = (byte) rem[i];
        return ec;
    }

    private static int gfMul(int a, int b) {
        int r = 0;
        for (int i = 0; i < 8; i++) {
            if ((b & 1) != 0) r ^= a;
            boolean hi = (a & 0x80) != 0;
            a = (a << 1) & 0xFF;
            if (hi) a ^= 0x1D;
            b >>>= 1;
        }
        return r;
    }

    private static void drawFunctionPatterns(boolean[][] m, boolean[][] fn, int ver, int size) {
        // Timing patterns
        for (int i = 0; i < size; i++) {
            setFn(m, fn, 6, i, (i & 1) == 0);
            setFn(m, fn, i, 6, (i & 1) == 0);
        }
        // Three finder patterns + 1-module white separators
        drawFinder(m, fn, 0, 0, size);
        drawFinder(m, fn, 0, size - 7, size);
        drawFinder(m, fn, size - 7, 0, size);
        // Alignment pattern (Versions 2–5)
        int a = ALIGN[ver];
        if (a > 0) {
            for (int dr = -2; dr <= 2; dr++) {
                for (int dc = -2; dc <= 2; dc++) {
                    int dist = Math.max(Math.abs(dr), Math.abs(dc));
                    setFn(m, fn, a + dr, a + dc, dist != 1);
                }
            }
        }
        // Reserve format info strips + fixed dark module
        for (int i = 0; i <= 8; i++) {
            if (i != 6) { fn[8][i] = true; fn[i][8] = true; }
        }
        for (int i = 0; i < 8; i++) fn[8][size - 1 - i] = true;
        for (int i = 0; i < 7; i++) fn[size - 1 - i][8] = true;
        setFn(m, fn, size - 8, 8, true);
    }

    private static void drawFinder(boolean[][] m, boolean[][] fn, int r0, int c0, int size) {
        for (int dr = -1; dr <= 7; dr++) {
            for (int dc = -1; dc <= 7; dc++) {
                int r = r0 + dr, c = c0 + dc;
                if (r < 0 || c < 0 || r >= size || c >= size) continue;
                boolean dark = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6
                        && (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
                setFn(m, fn, r, c, dark);
            }
        }
    }

    private static void setFn(boolean[][] m, boolean[][] fn, int r, int c, boolean dark) {
        m[r][c] = dark;
        fn[r][c] = true;
    }

    private static void placeCodewords(boolean[][] m, boolean[][] fn, byte[] all, int size) {
        int bitIdx = 0;
        int totalBits = all.length * 8;
        boolean up = true;
        for (int right = size - 1; right >= 1; right -= 2) {
            if (right == 6) right = 5;
            for (int step = 0; step < size; step++) {
                int r = up ? (size - 1 - step) : step;
                for (int dx = 0; dx < 2; dx++) {
                    int c = right - dx;
                    if (!fn[r][c]) {
                        boolean dark = bitIdx < totalBits && (((all[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1) != 0);
                        m[r][c] = dark;
                        bitIdx++;
                    }
                }
            }
            up = !up;
        }
    }

    private static boolean[][] applyMask(boolean[][] base, boolean[][] fn, int mask, int size) {
        boolean[][] out = new boolean[size][size];
        for (int r = 0; r < size; r++) {
            for (int c = 0; c < size; c++) {
                boolean flip = !fn[r][c] && maskBit(mask, r, c);
                out[r][c] = base[r][c] ^ flip;
            }
        }
        return out;
    }

    private static boolean maskBit(int mask, int r, int c) {
        switch (mask) {
            case 0: return ((r + c) & 1) == 0;
            case 1: return (r & 1) == 0;
            case 2: return c % 3 == 0;
            case 3: return (r + c) % 3 == 0;
            case 4: return (((r / 2) + (c / 3)) & 1) == 0;
            case 5: return ((r * c) % 2) + ((r * c) % 3) == 0;
            case 6: return ((((r * c) % 2) + ((r * c) % 3)) & 1) == 0;
            default: return ((((r + c) % 2) + ((r * c) % 3)) & 1) == 0;
        }
    }

    private static void drawFormatBits(boolean[][] m, int mask, int size) {
        int data = (0b01 << 3) | mask; // ECC Level L = 01
        int rem = data;
        for (int i = 0; i < 10; i++) rem = (rem << 1) ^ (((rem >>> 9) & 1) * 0x537);
        int bits = ((data << 10) | rem) ^ 0x5412;
        // Copy 1 (around top-left finder: MSB bit 14 at (8,0) .. LSB bit 0 at (0,8))
        int[] r1 = {8, 8, 8, 8, 8, 8, 8, 8, 7, 5, 4, 3, 2, 1, 0};
        int[] c1 = {0, 1, 2, 3, 4, 5, 7, 8, 8, 8, 8, 8, 8, 8, 8};
        for (int i = 0; i < 15; i++) {
            boolean dark = ((bits >>> (14 - i)) & 1) != 0;
            m[r1[i]][c1[i]] = dark;
            if (i < 7) m[size - 1 - i][8] = dark;
            else m[8][size - 15 + i] = dark;
        }
    }

    private static int penalty(boolean[][] m, int size) {
        int score = 0;
        // Rule 1: adjacent runs >= 5
        for (int r = 0; r < size; r++) {
            int run = 1;
            for (int c = 1; c < size; c++) {
                if (m[r][c] == m[r][c - 1]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score++;
                } else run = 1;
            }
        }
        for (int c = 0; c < size; c++) {
            int run = 1;
            for (int r = 1; r < size; r++) {
                if (m[r][c] == m[r - 1][c]) {
                    run++;
                    if (run == 5) score += 3;
                    else if (run > 5) score++;
                } else run = 1;
            }
        }
        // Rule 2: 2x2 blocks
        for (int r = 0; r < size - 1; r++) {
            for (int c = 0; c < size - 1; c++) {
                boolean v = m[r][c];
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3;
            }
        }
        // Rule 4: dark ratio balance
        int dark = 0;
        for (int r = 0; r < size; r++) for (int c = 0; c < size; c++) if (m[r][c]) dark++;
        int pct = (dark * 100) / (size * size);
        score += (Math.abs(pct - 50) / 5) * 10;
        return score;
    }
}
