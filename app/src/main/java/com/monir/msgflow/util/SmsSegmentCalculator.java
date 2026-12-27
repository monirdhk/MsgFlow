/*
 * Copyright (C) 2026 MsgFlow contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */

package com.monir.msgflow.util;

/**
 * Computes SMS encoding (GSM-7 vs UCS-2/Unicode) and exact segment counts
 * including GSM-7 extension table double-septet characters and Bangla/emoji UCS-2 handling.
 */
public final class SmsSegmentCalculator {
    private static final String GSM_BASIC =
            "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?"
                    + "¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà";
    private static final String GSM_EXT = "^{}\\[~]|€\f";

    private SmsSegmentCalculator() {
    }

    public static final class SegmentInfo {
        public final boolean isUnicode;
        public final int charCount;
        public final int unitCount;
        public final int segments;
        public final String encoding;

        public SegmentInfo(boolean isUnicode, int charCount, int unitCount, int segments) {
            this.isUnicode = isUnicode;
            this.charCount = charCount;
            this.unitCount = unitCount;
            this.segments = segments;
            this.encoding = isUnicode ? "UCS-2 (Unicode)" : "GSM-7";
        }
    }

    public static SegmentInfo calculate(String text) {
        if (text == null || text.isEmpty()) {
            return new SegmentInfo(false, 0, 0, 0);
        }

        boolean unicode = false;
        int gsmSeptets = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (GSM_BASIC.indexOf(c) >= 0) {
                gsmSeptets += 1;
            } else if (GSM_EXT.indexOf(c) >= 0) {
                gsmSeptets += 2;
            } else {
                unicode = true;
                break;
            }
        }

        if (unicode) {
            int units = text.length(); // UTF-16 code units (surrogate pairs count as 2)
            int segments = units <= 70 ? 1 : (int) Math.ceil(units / 67.0);
            return new SegmentInfo(true, text.codePointCount(0, text.length()), units, segments);
        } else {
            int segments = gsmSeptets <= 160 ? 1 : (int) Math.ceil(gsmSeptets / 153.0);
            return new SegmentInfo(false, text.length(), gsmSeptets, segments);
        }
    }
}
