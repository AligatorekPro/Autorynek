package pl.autorynek;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Ustawienia moda + reguly kupna/sprzedazy (plik config/autorynek.json). */
public class Cfg {
    // --- rynek (domyslne pod anarchia.gg wzięte z profilu BK) ---
    public String marketCommand = "ah";
    public String marketTitle = "rynek|aukcj|ah|market";
    public String sellCommand = "wystaw {qty} {price}";
    /** true = {price} to cena calego lota, false = cena za sztuke */
    public boolean sellPriceIsTotal = true;
    public int confirmSlot = 11;
    public int sortSlot = 53;
    public String sortKeyword = "najnowsz";
    public String priceRegex = "(?i).*Koszt.*?([\\d.,]+\\s?(?:mld|[km])?).*";

    // --- bezpieczenstwo ---
    public double minBalance = 10000;
    public double taxPercent = 3;
    public int minFreeSlots = 9;
    /** sprzedawaj tylko to, co mod sam kupil (chroni Twoj ekwipunek) */
    public boolean sellOnlyBought = true;
    public boolean autoSell = true;
    /** kupuj nawet gdy nie da sie odczytac stanu konta (NIE polecam - limit minimalnego stanu nie dziala) */
    public boolean buyWhenBalanceUnknown = false;
    /** nie schodz ze sprzedaza nizej niz X% pod cene rynkowa (ochrona przed wojna cenowa) */
    public double maxUndercutPercent = 10;

    // --- skan ---
    public int scanPages = 1;
    public int nextPageSlot = 26;

    // --- zdejmowanie starych ofert (wymaga myOffersCommand - sprawdz F8 w oknie swoich ofert) ---
    public boolean relistEnabled = false;
    /** komenda otwierajaca Twoje oferty, np. "ah moje" (puste = funkcja wylaczona) */
    public String myOffersCommand = "";
    public int relistAfterMs = 1800000;
    public int relistMinAgeMs = 120000;
    public double relistOverpricedPercent = 8;
    public int relistCheckMs = 60000;
    /** zdejmuj oferte tylko gdy w eq jest jeszcze cos do wystawienia */
    public boolean relistRequireOtherItem = true;

    // --- polaczenie ---
    public boolean autoReconnect = true;
    public int reconnectDelayMs = 15000;
    public int resumeDelayMs = 10000;
    public int maxReconnectsPerHour = 5;

    public boolean hud = true;

    // --- czasy (ms) ---
    public int refreshMs = 1000;
    public int clickDelayMs = 60;
    public int confirmDelayMs = 50;
    public int buyTimeoutMs = 3500;
    public int stuckMs = 9000;
    public int stuckPauseMs = 5000;
    public int sellIntervalMs = 25000;
    public int sellStepMs = 700;
    /** losowe opoznienia +- procent */
    public int jitterPercent = 25;

    // --- cena rynkowa ---
    public int refSamples = 3;
    public int bookTtlMs = 900000;

    // --- discord ---
    public String webhookUrl = "";

    // --- wzorce komunikatow serwera (po usunieciu polskich znakow i malych literach) ---
    public String reBought = "(kupiles|zakupiles|zakupiono|kupiono)\\s*(przedmiot|produkt)";
    public String reNoMoney = "nie masz tyle|brak srodkow|za malo (pieniedzy|srodkow)|nie stac cie";
    public String reGone = "juz (sprzedan|kupion)|ktos (cie )?uprzedzil|nie jest juz dostepn";
    public String reSold = "(twoj|twoje|twoja)[^.]{0,60}(zostal|zostala|zostalo)[^.]{0,20}(kupion|sprzedan)|ktos kupil|sprzedales";
    public String reListed = "wystawiles|wystawiono|pomyslnie wystawiles";
    public String reLimit = "limit[^.]{0,40}(przedmiot|produkt|wystawion|ofert)|osiagnales limit";
    public String reConfirmName = "potwierdz|confirm|zakup produkt|na pewno|zakupu";

    public List<Rule> rules = new ArrayList<>();

    private transient Pattern pricePat;

    public Pattern pricePat() {
        if (pricePat == null) pricePat = Pattern.compile(priceRegex);
        return pricePat;
    }

    /** Zakres dodatkowych obrazen (np. miecz 30-44%) z wlasna cena. */
    public static class Tier {
        public int minPct;
        public int maxPct;
        public Double maxUnitPrice;
        public Double percentBelowMarket;

        public Tier() {}

        public Tier(int min, int max, Double maxUnit, Double pct) {
            this.minPct = min; this.maxPct = max; this.maxUnitPrice = maxUnit; this.percentBelowMarket = pct;
        }
    }

    /** Jedna kategoria: filtr przedmiotu + enchanty + ceny. */
    public static class Rule {
        public String name = "Nowa regula";
        public boolean enabled = false;
        /** id przedmiotow: "minecraft:ender_pearl", "*_boots" (koncowka), "minecraft:diamond_*" (poczatek) */
        public List<String> items = new ArrayList<>();
        /** wymagane enchanty i min. poziom, np. {"mending": 1} */
        public Map<String, Integer> requireEnchants = new LinkedHashMap<>();
        /** zakazane enchanty (fragment nazwy), np. ["curse"] = zadne klatwy */
        public List<String> forbidEnchants = new ArrayList<>();

        // kupno
        public boolean buy = true;
        public int minCount = 1;
        public int maxCount = 64;
        /** max cena za 1 sztuke */
        public Double maxUnitPrice;
        /** kupuj gdy cena za sztuke jest co najmniej X% tansza od ceny rynkowej */
        public Double percentBelowMarket;
        /** max cena calego lota (0 = bez limitu) */
        public double maxTotalPrice = 0;
        /** zakresy dodatkowych obrazen (puste = brak) */
        public List<Tier> tiers = new ArrayList<>();

        // sprzedaz
        public boolean sell = false;
        /** wystawiaj X% taniej od ceny rynkowej */
        public double sellUndercutPercent = 3;
        /** albo X$ taniej (>=0 wlacza i ma pierwszenstwo) */
        public double sellUndercutFlat = -1;
        /** wystawiaj partiami po tyle sztuk (0 = caly stack) */
        public int sellCount = 0;
        /** zostaw w ekwipunku tyle sztuk */
        public int reserve = 0;
        /** nigdy nie wystawiaj taniej niz (za sztuke) */
        public double minSellPrice = 0;
        /** minimalny zysk ponad koszt+podatek w % */
        public double minProfitPercent = 0;
        /** cena awaryjna gdy brak danych z rynku (0 = nie wystawiaj) */
        public double fixedSellPrice = 0;

        public boolean matchesItem(Lot l) {
            if (items == null || items.isEmpty()) return false;
            for (String it : items) {
                String x = it.toLowerCase();
                if (x.startsWith("*")) {
                    if (l.id.endsWith(x.substring(1))) return true;
                } else if (x.endsWith("*")) {
                    String p = x.substring(0, x.length() - 1);
                    if (!p.contains(":")) p = "minecraft:" + p;
                    if (l.id.startsWith(p)) return true;
                } else {
                    String full = x.contains(":") ? x : "minecraft:" + x;
                    if (l.id.equals(full)) return true;
                }
            }
            return false;
        }

        public boolean matchesEnchants(Lot l) {
            for (Map.Entry<String, Integer> e : requireEnchants.entrySet()) {
                Integer lv = l.ench.get(e.getKey().toLowerCase());
                if (lv == null || lv < e.getValue()) return false;
            }
            for (String f : forbidEnchants) {
                String ff = f.toLowerCase();
                for (String k : l.ench.keySet()) if (k.contains(ff)) return false;
            }
            return true;
        }

        /** -1 = regula bez zakresow, -2 = ma zakresy ale ten przedmiot w zaden nie wpada, >=0 numer zakresu */
        public int tierIndex(Lot l) {
            if (tiers == null || tiers.isEmpty()) return -1;
            if (l.xd < 0) return -2;
            for (int i = 0; i < tiers.size(); i++) {
                Tier t = tiers.get(i);
                if (l.xd >= t.minPct && l.xd <= t.maxPct) return i;
            }
            return -2;
        }

        public String key(int tier) {
            return name + "#" + tier;
        }

        /** Maksymalna cena za sztuke, jaka moze zaplacic. NaN = nie kupuj. */
        public double buyLimit(int tier, Book book) {
            Double abs = maxUnitPrice;
            Double pct = percentBelowMarket;
            if (tier >= 0) {
                Tier t = tiers.get(tier);
                if (t.maxUnitPrice != null) abs = t.maxUnitPrice;
                if (t.percentBelowMarket != null) pct = t.percentBelowMarket;
            }
            double lim = Double.NaN;
            if (abs != null) lim = abs;
            if (pct != null) {
                double ref = book.ref(key(tier));
                if (Double.isNaN(ref)) {
                    if (abs == null) return Double.NaN;
                } else {
                    double v = ref * (1 - pct / 100.0);
                    lim = Double.isNaN(lim) ? v : Math.min(lim, v);
                }
            }
            return lim;
        }
    }

    public static Cfg defaults() {
        Cfg c = new Cfg();

        Rule boots = new Rule();
        boots.name = "Buty z mendingiem (bez klatw)";
        boots.items.add("*_boots");
        boots.requireEnchants.put("mending", 1);
        boots.forbidEnchants.add("curse");
        boots.percentBelowMarket = 20.0;
        boots.minCount = 1; boots.maxCount = 1;
        boots.sell = true; boots.sellUndercutPercent = 3;
        c.rules.add(boots);

        Rule sword = new Rule();
        sword.name = "Miecze wg dodatkowych obrazen";
        sword.items.add("*_sword");
        sword.forbidEnchants.add("curse");
        sword.minCount = 1; sword.maxCount = 1;
        sword.tiers.add(new Tier(0, 15, 50000.0, null));
        sword.tiers.add(new Tier(16, 29, 150000.0, null));
        sword.tiers.add(new Tier(30, 44, 500000.0, null));
        sword.tiers.add(new Tier(45, 60, 1500000.0, null));
        sword.sell = true; sword.sellUndercutPercent = 3;
        c.rules.add(sword);

        Rule pearl = new Rule();
        pearl.name = "Perly";
        pearl.items.add("minecraft:ender_pearl");
        pearl.minCount = 1; pearl.maxCount = 64;
        pearl.maxUnitPrice = 1000.0;
        pearl.sell = true; pearl.sellCount = 64; pearl.reserve = 0;
        c.rules.add(pearl);

        return c;
    }
}
