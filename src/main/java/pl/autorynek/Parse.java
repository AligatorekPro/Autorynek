package pl.autorynek;

import java.text.Normalizer;
import java.util.Locale;

/** Pomocnicze: czyszczenie tekstu i parsowanie cen typu 1.5k, 2m, 1mld. */
public final class Parse {
    private Parse() {}

    public static String clean(String s) {
        if (s == null) return "";
        return s.replaceAll("\u00a7.", "").replace('\u00a0', ' ').trim();
    }

    /** Male litery, bez polskich znakow i kolorow - do dopasowywania komunikatow. */
    public static String norm(String s) {
        String n = Normalizer.normalize(clean(s), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).replace('\u0142', 'l');
    }

    public static double price(String raw) {
        if (raw == null) return -1;
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("[\\s\u00a0\u202f$]", "");
        double mult = 1;
        if (s.endsWith("mld")) { mult = 1e9; s = s.substring(0, s.length() - 3); }
        else if (s.endsWith("k")) { mult = 1e3; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("m")) { mult = 1e6; s = s.substring(0, s.length() - 1); }
        else if (s.endsWith("b")) { mult = 1e9; s = s.substring(0, s.length() - 1); }
        s = s.replaceAll("[^0-9.,]", "");
        if (s.isEmpty()) return -1;
        int lastDot = s.lastIndexOf('.');
        int lastCom = s.lastIndexOf(',');
        String num;
        if (lastDot >= 0 && lastCom >= 0) {
            char dec = lastDot > lastCom ? '.' : ',';
            String ths = dec == '.' ? "," : "\\.";
            num = s.replaceAll(ths, "").replace(dec, '.');
        } else if (lastDot >= 0 || lastCom >= 0) {
            char sep = lastDot >= 0 ? '.' : ',';
            int cnt = 0;
            for (char ch : s.toCharArray()) if (ch == sep) cnt++;
            int after = s.length() - s.lastIndexOf(sep) - 1;
            boolean thousands = cnt > 1 || (mult == 1 && after == 3);
            num = thousands ? s.replace(String.valueOf(sep), "") : s.replace(sep, '.');
        } else {
            num = s;
        }
        try {
            return Double.parseDouble(num) * mult;
        } catch (Exception e) {
            return -1;
        }
    }

    public static String money(double v) {
        if (Double.isNaN(v)) return "?";
        double a = Math.abs(v);
        if (a >= 1e9) return String.format(Locale.ROOT, "%.2fmld", v / 1e9);
        if (a >= 1e6) return String.format(Locale.ROOT, "%.2fm", v / 1e6);
        if (a >= 1e3) return String.format(Locale.ROOT, "%.1fk", v / 1e3);
        return String.format(Locale.ROOT, "%.0f", v);
    }
}
