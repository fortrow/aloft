package io.extendedweb.aloft.lib.lang.base;

import com.fortrow.jflux.crypto.Rand;
import com.fortrow.jflux.crypto.builtin.A32;

import java.util.Locale;

/**
 * Deterministic compact identifier utilities built on JFlux's Adler-32 and Rand primitives.
 */
public final class AloftId {

    private AloftId() { }

    public static String a32(String input) {
        return A32.get(input);
    }

    public static String casified(String input) {
        String hex = A32.get(input);
        String cased = caseify(hex);
        return Rand.letter(cased) + cased;
    }

    public static String caseify(String input) {
        final int start = 48;
        final int startDisregard = 57;
        final int stopDisregard = 64;
        final int end = 90;
        String upper = input.toUpperCase(Locale.ROOT);
        StringBuilder ret = new StringBuilder(upper.length());
        for (int i = 0; i < upper.length(); i++) {
            final char c = upper.charAt(i);
            final int v = (byte) c;
            final boolean odd = (v % 2) == 1;
            final boolean alpha = !Character.isDigit(c);
            int finalVal;
            if (alpha && odd) {
                final int k = v - stopDisregard;
                finalVal = (k > 7) ? (v - 7) : (startDisregard - (7 - k));
            } else if (alpha) {
                final int k = end - v;
                finalVal = (k > 7) ? (v + 7) : ((7 - k) + start);
            } else if (odd) {
                final int k = stopDisregard - v;
                finalVal = (k < 7) ? (v + 7) : (end - k);
            } else {
                final int k = v - start;
                finalVal = (k > 7) ? (v - 7) : (start + (7 - k));
            }
            char finalChar = (char) finalVal;
            if (alpha) ret.append(Character.toUpperCase(finalChar));
            else ret.append(Character.toLowerCase(finalChar));
        }
        return ret.toString();
    }
}
