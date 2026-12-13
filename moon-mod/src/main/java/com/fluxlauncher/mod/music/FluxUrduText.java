package com.fluxlauncher.mod.music;

import java.util.HashMap;
import java.util.Map;

/**
 * Lightweight Arabic/Urdu contextual glyph shaper and RTL visual-order converter for Dear ImGui.
 * Keeps Roman Urdu / English strings untouched with zero allocation on the fast path.
 */
public final class FluxUrduText {
    private FluxUrduText() {}

    // Forms: [isolated, final, initial, medial] (0 = unsupported)
    private static final Map<Character, char[]> FORMS = new HashMap<>();

    static {
        // Core Arabic letters shared with Urdu
        reg('\u0622', '\uFE81', '\uFE82', 0, 0);         // آ
        reg('\u0623', '\uFE83', '\uFE84', 0, 0);         // أ
        reg('\u0624', '\uFE85', '\uFE86', 0, 0);         // ؤ
        reg('\u0625', '\uFE87', '\uFE88', 0, 0);         // إ
        reg('\u0626', '\uFE89', '\uFE8A', '\uFE8B', '\uFE8C'); // ئ
        reg('\u0627', '\uFE8D', '\uFE8E', 0, 0);         // ا
        reg('\u0628', '\uFE8F', '\uFE90', '\uFE91', '\uFE92'); // ب
        reg('\u0629', '\uFE93', '\uFE94', 0, 0);         // ة
        reg('\u062A', '\uFE95', '\uFE96', '\uFE97', '\uFE98'); // ت
        reg('\u062B', '\uFE99', '\uFE9A', '\uFE9B', '\uFE9C'); // ث
        reg('\u062C', '\uFE9D', '\uFE9E', '\uFE9F', '\uFEA0'); // ج
        reg('\u062D', '\uFEA1', '\uFEA2', '\uFEA3', '\uFEA4'); // ح
        reg('\u062E', '\uFEA5', '\uFEA6', '\uFEA7', '\uFEA8'); // خ
        reg('\u062F', '\uFEA9', '\uFEAA', 0, 0);         // د
        reg('\u0630', '\uFEAB', '\uFEAC', 0, 0);         // ذ
        reg('\u0631', '\uFEAD', '\uFEAE', 0, 0);         // ر
        reg('\u0632', '\uFEAF', '\uFEB0', 0, 0);         // ز
        reg('\u0633', '\uFEB1', '\uFEB2', '\uFEB3', '\uFEB4'); // س
        reg('\u0634', '\uFEB5', '\uFEB6', '\uFEB7', '\uFEB8'); // ش
        reg('\u0635', '\uFEB9', '\uFEBA', '\uFEBB', '\uFEBC'); // ص
        reg('\u0636', '\uFEBD', '\uFEBE', '\uFEBF', '\uFEC0'); // ض
        reg('\u0637', '\uFEC1', '\uFEC2', '\uFEC3', '\uFEC4'); // ط
        reg('\u0638', '\uFEC5', '\uFEC6', '\uFEC7', '\uFEC8'); // ظ
        reg('\u0639', '\uFEC9', '\uFECA', '\uFECB', '\uFECC'); // ع
        reg('\u063A', '\uFECD', '\uFECE', '\uFECF', '\uFED0'); // غ
        reg('\u0641', '\uFED1', '\uFED2', '\uFED3', '\uFED4'); // ف
        reg('\u0642', '\uFED5', '\uFED6', '\uFED7', '\uFED8'); // ق
        reg('\u0643', '\uFED9', '\uFEDA', '\uFEDB', '\uFEDC'); // ك
        reg('\u0644', '\uFEDD', '\uFEDE', '\uFEDF', '\uFEE0'); // ل
        reg('\u0645', '\uFEE1', '\uFEE2', '\uFEE3', '\uFEE4'); // م
        reg('\u0646', '\uFEE5', '\uFEE6', '\uFEE7', '\uFEE8'); // ن
        reg('\u0647', '\uFEE9', '\uFEEA', '\uFEEB', '\uFEEC'); // ه
        reg('\u0648', '\uFEED', '\uFEEE', 0, 0);         // و
        reg('\u0649', '\uFEEF', '\uFEF0', 0, 0);         // ى
        reg('\u064A', '\uFEF1', '\uFEF2', '\uFEF3', '\uFEF4'); // ي
        reg('\u0640', '\u0640', '\u0640', '\u0640', '\u0640'); // ـ tatweel

        // Urdu & Persian extensions (Arabic Presentation Forms-A)
        reg('\u0679', '\uFB66', '\uFB67', '\uFB68', '\uFB69'); // ٹ
        reg('\u067E', '\uFB56', '\uFB57', '\uFB58', '\uFB59'); // پ
        reg('\u0686', '\uFB7A', '\uFB7B', '\uFB7C', '\uFB7D'); // چ
        reg('\u0688', '\uFB88', '\uFB89', 0, 0);         // ڈ
        reg('\u0691', '\uFB8C', '\uFB8D', 0, 0);         // ڑ
        reg('\u0698', '\uFB8A', '\uFB8B', 0, 0);         // ژ
        reg('\u06A9', '\uFB8E', '\uFB8F', '\uFB90', '\uFB91'); // ک
        reg('\u06AF', '\uFB92', '\uFB93', '\uFB94', '\uFB95'); // گ
        reg('\u06BA', '\uFB9E', '\uFB9F', 0, 0);         // ں noon ghunna
        reg('\u06BE', '\uFBAA', '\uFBAB', '\uFBAC', '\uFBAD'); // ھ do chashmi he
        reg('\u06C1', '\uFBA6', '\uFBA7', '\uFBA8', '\uFBA9'); // ہ gol he
        reg('\u06C3', '\uFBA8', '\uFBA9', 0, 0);         // ۃ
        reg('\u06CC', '\uFBFC', '\uFBFD', '\uFBFE', '\uFBFF'); // ی choti ye
        reg('\u06D2', '\uFBAE', '\uFBAF', 0, 0);         // ے bari ye
        reg('\u06D3', '\uFBB0', '\uFBB1', 0, 0);         // ۓ
        reg('\u0621', '\uFE80', 0, 0, 0);                // ء hamza
    }

    private static void reg(char base, int iso, int fin, int ini, int med) {
        FORMS.put(base, new char[]{(char) iso, (char) fin, (char) ini, (char) med});
    }

    public static boolean containsRtlScript(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x0600 && c <= 0x06FF) || (c >= 0x0750 && c <= 0x077F) || (c >= 0x08A0 && c <= 0x08FF)) {
                return true;
            }
        }
        return false;
    }

    public static String shapeForImGui(String input) {
        if (input == null || input.isEmpty() || !containsRtlScript(input)) {
            return input;
        }
        String clean = stripMarks(input);
        String shaped = applyContextualForms(clean);
        return reorderVisualRuns(shaped);
    }

    private static String stripMarks(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // Strip Arabic harakat/tashkeel & bidi control marks so glyph widths stay clean
            if ((c >= 0x064B && c <= 0x065F) || c == 0x0670 || c == 0x200E || c == 0x200F
                    || (c >= 0x202A && c <= 0x202E)) {
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static boolean joinsNext(char c) {
        char[] f = FORMS.get(c);
        return f != null && f[2] != 0;
    }

    private static boolean joinsPrev(char c) {
        char[] f = FORMS.get(c);
        return f != null && f[1] != 0;
    }

    private static String applyContextualForms(String s) {
        int n = s.length();
        StringBuilder out = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            // Lam + Alef ligatures
            if (c == '\u0644' && i + 1 < n) {
                char next = s.charAt(i + 1);
                char[] lig = switch (next) {
                    case '\u0622' -> new char[]{'\uFEF5', '\uFEF6'};
                    case '\u0623' -> new char[]{'\uFEF7', '\uFEF8'};
                    case '\u0625' -> new char[]{'\uFEF9', '\uFEFA'};
                    case '\u0627' -> new char[]{'\uFEFB', '\uFEFC'};
                    default -> null;
                };
                if (lig != null) {
                    boolean connPrev = i > 0 && joinsNext(s.charAt(i - 1));
                    out.append(connPrev ? lig[1] : lig[0]);
                    i++;
                    continue;
                }
            }

            char[] forms = FORMS.get(c);
            if (forms == null) {
                out.append(c);
                continue;
            }
            boolean prevConn = i > 0 && joinsNext(s.charAt(i - 1));
            boolean nextConn = i + 1 < n && joinsPrev(s.charAt(i + 1));

            char chosen;
            if (prevConn && nextConn && forms[3] != 0) chosen = forms[3];
            else if (prevConn && forms[1] != 0) chosen = forms[1];
            else if (nextConn && forms[2] != 0) chosen = forms[2];
            else chosen = forms[0];
            out.append(chosen != 0 ? chosen : c);
        }
        return out.toString();
    }

    private static boolean isRtlChar(char c) {
        return (c >= 0x0600 && c <= 0x06FF)
                || (c >= 0x0750 && c <= 0x077F)
                || (c >= 0xFB50 && c <= 0xFDFF)
                || (c >= 0xFE70 && c <= 0xFEFF);
    }

    private static String reorderVisualRuns(String shaped) {
        StringBuilder out = new StringBuilder(shaped.length());
        int n = shaped.length();
        // Split top-level into RTL runs (bridging spaces/punctuation between RTL chars) vs LTR runs
        int i = 0;
        while (i < n) {
            if (isRtlChar(shaped.charAt(i))) {
                int end = i;
                int lastRtl = i;
                while (end < n) {
                    char ch = shaped.charAt(end);
                    if (isRtlChar(ch)) {
                        lastRtl = end;
                        end++;
                    } else if ((ch == ' ' || ch == '\u060C' || ch == '\u061B' || ch == '\u061F' || ch == '-' || ch == ',')
                            && hasRtlAhead(shaped, end + 1)) {
                        end++;
                    } else {
                        break;
                    }
                }
                int rtlEnd = lastRtl + 1;
                for (int k = rtlEnd - 1; k >= i; k--) {
                    out.append(shaped.charAt(k));
                }
                i = rtlEnd;
            } else {
                out.append(shaped.charAt(i));
                i++;
            }
        }
        return out.toString();
    }

    private static boolean hasRtlAhead(String s, int from) {
        for (int i = from; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (isRtlChar(ch)) return true;
            if (ch != ' ' && ch != '\u060C' && ch != '-' && ch != ',') return false;
        }
        return false;
    }
}
