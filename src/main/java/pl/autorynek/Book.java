package pl.autorynek;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ksiega cen: obserwowane ceny rynkowe (z odpornoscia na wojne cenowa) + koszty zakupu. */
public class Book {
    private static class Obs {
        final double unit;
        final long t;
        Obs(double unit, long t) { this.unit = unit; this.t = t; }
    }

    private final Map<String, List<Obs>> obs = new HashMap<>();
    /** klucz lota -> {ilosc, lacznyKoszt} */
    public Map<String, double[]> basis = new HashMap<>();

    /** Nasza oferta wystawiona na rynku. */
    public static class Tracked {
        public String key, ruleKey, id, desc;
        public int qty;
        public double unit, total, cost;
        public long at;
    }

    public List<Tracked> listings = new ArrayList<>();
    /** ruleKey -> srednia liczba sekund do sprzedazy */
    public Map<String, Double> speed = new HashMap<>();

    public int samplesNeeded = 3;
    public long ttlMs = 900000;

    public void seen(String key, double unit, long now) {
        if (unit <= 0) return;
        List<Obs> l = obs.computeIfAbsent(key, k -> new ArrayList<>());
        for (int i = l.size() - 1; i >= 0 && i >= l.size() - 20; i--) {
            Obs o = l.get(i);
            if (now - o.t < 10000 && Math.abs(o.unit - unit) < 0.0001) return; // ta sama oferta, nie dubluj
        }
        l.add(new Obs(unit, now));
        while (l.size() > 80) l.remove(0);
    }

    /**
     * Cena referencyjna: odrzuca podejrzanie tanie oferty (ponizej 50% mediany),
     * potem bierze N-ta najtansza. NaN gdy za malo danych.
     */
    public double ref(String key) {
        return ref(key, System.currentTimeMillis());
    }

    public double ref(String key, long now) {
        List<Obs> l = obs.get(key);
        if (l == null) return Double.NaN;
        List<Double> p = new ArrayList<>();
        for (Obs o : l) if (now - o.t <= ttlMs) p.add(o.unit);
        if (p.size() < samplesNeeded) return Double.NaN;
        Collections.sort(p);
        double med = p.get(p.size() / 2);
        List<Double> f = new ArrayList<>();
        for (double x : p) if (x >= med * 0.5) f.add(x);
        if (f.isEmpty()) return Double.NaN;
        return f.get(Math.min(samplesNeeded - 1, f.size() - 1));
    }

    public void addCost(String key, int qty, double total) {
        if (qty <= 0) return;
        double[] b = basis.computeIfAbsent(key, k -> new double[2]);
        b[0] += qty;
        b[1] += total;
    }

    /** koszt zakupu za 1 sztuke, NaN gdy nie kupowalismy */
    public double unitCost(String key) {
        double[] b = basis.get(key);
        if (b == null || b[0] <= 0) return Double.NaN;
        return b[1] / b[0];
    }

    public double ownedQty(String key) {
        double[] b = basis.get(key);
        return b == null ? 0 : b[0];
    }

    public void removeQty(String key, int qty) {
        double[] b = basis.get(key);
        if (b == null) return;
        double unit = b[0] > 0 ? b[1] / b[0] : 0;
        b[0] -= qty;
        b[1] -= unit * qty;
        if (b[0] <= 0.0001) basis.remove(key);
    }
}
