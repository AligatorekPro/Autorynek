package pl.autorynek;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rozpoznawanie komunikatow serwera. Wiadomosci wygladajace na czat graczy sa ignorowane. */
public final class Msg {
    private Msg() {}

    private static final Map<String, Pattern> CACHE = new HashMap<>();
    private static final Pattern PLAYER_CHAT =
        Pattern.compile("^\\s*(?:\\[[^\\]]{1,24}\\]\\s*)*(?:<[^>]{2,20}>\\s*|[A-Za-z0-9_]{3,16}\\s*[\u00bb:>]\\s+)");
    private static final Pattern MONEY =
        Pattern.compile("(?:za|cena|kwota|otrzymales|zarobiles|kosztowal\\w*)\\D{0,8}([0-9][0-9., ]*(?:mld|[kmb])?)");

    private static Pattern p(String re) {
        return CACHE.computeIfAbsent(re, r -> Pattern.compile(r));
    }

    public static boolean looksLikePlayerChat(String raw) {
        return PLAYER_CHAT.matcher(Parse.clean(raw)).find();
    }

    public static boolean has(String re, String normalized) {
        return p(re).matcher(normalized).find();
    }

    /** pierwsza kwota z komunikatu (np. "za $1.5k"), -1 gdy brak */
    public static double money(String normalized) {
        Matcher m = MONEY.matcher(normalized);
        return m.find() ? Parse.price(m.group(1)) : -1;
    }
}
