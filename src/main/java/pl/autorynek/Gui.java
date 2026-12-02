package pl.autorynek;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/** Ekran ustawien AutoRynek: Ogolne / Reguly / Statystyki. Zmiany zapisuja sie przy zamknieciu. */
public class Gui extends Screen {
    static final int BG = 0xE6080810, PANEL = 0xFF151522, PANEL2 = 0xFF1D1D30, LINE = 0xFF2D2D48, HOVER = 0xFF2B2B47;
    static final int ACC = 0xFF7C5CFF, TXT = 0xFFE8E8F4, DIM = 0xFF8E8EAA, GOOD = 0xFF34D399, BAD = 0xFFF87171;
    static final Gson G = new Gson();

    final Bot bot;
    int tab = 0, selRule = 0, sub = 0, scroll = 0;
    int px, py, pw, ph;

    static class Lbl {
        String t; int x, y, c;
    }

    final List<Lbl> labels = new ArrayList<>();

    public Gui(Bot bot) {
        super(Text.literal("AutoRynek"));
        this.bot = bot;
    }

    Cfg c() {
        return bot.cfg;
    }

    // ---------- wlasny przycisk ----------

    class Btn extends ButtonWidget {
        boolean sel;
        int txt = TXT;

        Btn(int x, int y, int w, int h, String label, Runnable r) {
            super(x, y, w, h, Text.literal(label), b -> r.run(), DEFAULT_NARRATION_SUPPLIER);
        }

        @Override
        public void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            int bg = sel ? ACC : (isHovered() ? HOVER : PANEL2);
            ctx.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
            ctx.drawBorder(getX(), getY(), getWidth(), getHeight(), sel ? ACC : LINE);
            ctx.drawCenteredTextWithShadow(textRenderer, getMessage(), getX() + getWidth() / 2,
                getY() + (getHeight() - 8) / 2, sel ? 0xFFFFFFFF : txt);
        }
    }

    // ---------- helpery do liczb i tekstu ----------

    static Double D(String s) {
        if (s == null || s.isBlank()) return null;
        double v = Parse.price(s);
        return v < 0 ? null : v;
    }

    static double d(String s, double def) {
        Double v = D(s);
        return v == null ? def : v;
    }

    static int i(String s, int def) {
        Double v = D(s);
        return v == null ? def : (int) Math.round(v);
    }

    static String f(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    static String f(Double v) {
        return v == null ? "" : f(v.doubleValue());
    }

    static List<String> csv(String s) {
        List<String> out = new ArrayList<>();
        for (String p : s.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    static Map<String, Integer> ench(String s) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (String p : csv(s)) {
            String[] kv = p.split(":");
            int lv = 1;
            if (kv.length > 1) {
                try { lv = Integer.parseInt(kv[1].trim()); } catch (Exception ignored) { }
            }
            m.put(kv[0].trim().toLowerCase(), lv);
        }
        return m;
    }

    static String enchText(Map<String, Integer> m) {
        List<String> l = new ArrayList<>();
        for (Map.Entry<String, Integer> e : m.entrySet()) l.add(e.getKey() + ":" + e.getValue());
        return String.join(", ", l);
    }

    static String tiersText(List<Cfg.Tier> ts) {
        List<String> segs = new ArrayList<>();
        for (Cfg.Tier t : ts) {
            List<String> parts = new ArrayList<>();
            if (t.maxUnitPrice != null) parts.add(f(t.maxUnitPrice));
            if (t.percentBelowMarket != null) parts.add(f(t.percentBelowMarket) + "%");
            segs.add(t.minPct + "-" + t.maxPct + "=" + String.join(",", parts));
        }
        return String.join("; ", segs);
    }

    static List<Cfg.Tier> tiersParse(String s) {
        List<Cfg.Tier> out = new ArrayList<>();
        for (String seg : s.split(";")) {
            String t = seg.trim();
            if (t.isEmpty()) continue;
            try {
                String[] kv = t.split("=", 2);
                String[] mm = kv[0].trim().split("-");
                int a = Integer.parseInt(mm[0].trim());
                int b = mm.length > 1 ? Integer.parseInt(mm[1].trim()) : a;
                Double maxPrice = null, pct = null;
                if (kv.length > 1) {
                    for (String part : kv[1].split(",")) {
                        String q = part.trim();
                        if (q.isEmpty()) continue;
                        if (q.endsWith("%")) pct = D(q.substring(0, q.length() - 1));
                        else maxPrice = D(q);
                    }
                }
                out.add(new Cfg.Tier(a, b, maxPrice, pct));
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    // ---------- budowanie widgetow ----------

    @Override
    protected void init() {
        pw = Math.min(width - 16, 640);
        ph = Math.min(height - 16, 330);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        rebuild();
    }

    void rebuild() {
        clearChildren();
        labels.clear();

        // naglowek
        Btn pill = new Btn(px + pw - 120, py + 8, 84, 18, "", () -> { bot.set(!bot.on); rebuild(); });
        pill.setMessage(Text.literal(bot.on ? "WŁĄCZONY" : "WYŁĄCZONY"));
        pill.txt = bot.on ? GOOD : BAD;
        addDrawableChild(pill);
        addDrawableChild(new Btn(px + pw - 30, py + 8, 20, 18, "X", this::close));

        String[] names = {"Ogólne", "Reguły", "Statystyki"};
        for (int t = 0; t < 3; t++) {
            final int tt = t;
            Btn b = new Btn(px + 12 + t * 92, py + 34, 88, 20, names[t], () -> { tab = tt; scroll = 0; rebuild(); });
            b.sel = tab == t;
            addDrawableChild(b);
        }

        if (tab == 0) buildGeneral();
        else if (tab == 1) buildRules();
        else buildStats();
    }

    void lbl(String t, int x, int y, int col) {
        Lbl l = new Lbl();
        l.t = t; l.x = x; l.y = y; l.c = col;
        labels.add(l);
    }

    TextFieldWidget tf(int x, int y, int w, String val, int max, Consumer<String> on) {
        TextFieldWidget fld = new TextFieldWidget(textRenderer, x, y, w, 16, Text.literal(""));
        fld.setMaxLength(max);
        fld.setText(val);
        fld.setChangedListener(on);
        addDrawableChild(fld);
        return fld;
    }

    void row(String label, int x, int y, int lw, int fw, String val, Consumer<String> on) {
        lbl(label, x, y + 4, DIM);
        tf(x + lw, y, fw, val, 600, on);
    }

    void paint(Btn b, String name, boolean v) {
        b.setMessage(Text.literal(name + ": " + (v ? "TAK" : "NIE")));
        b.txt = v ? GOOD : BAD;
    }

    Btn tog(int x, int y, int w, String name, boolean val, Consumer<Boolean> set) {
        boolean[] st = {val};
        Btn[] b = new Btn[1];
        b[0] = new Btn(x, y, w, 16, "", () -> {
            st[0] = !st[0];
            set.accept(st[0]);
            paint(b[0], name, st[0]);
        });
        paint(b[0], name, val);
        addDrawableChild(b[0]);
        return b[0];
    }

    void buildGeneral() {
        Cfg c = c();
        int lx = px + 16, rx = px + pw / 2 + 6, y0 = py + 70, st = 22;
        int lw = 150, fw = 90;
        row("Min. stan konta", lx, y0, lw, fw, f(c.minBalance), s -> c.minBalance = d(s, c.minBalance));
        row("Podatek rynku %", lx, y0 + st, lw, fw, f(c.taxPercent), s -> c.taxPercent = d(s, c.taxPercent));
        row("Min. wolnych slotów", lx, y0 + st * 2, lw, fw, f(c.minFreeSlots), s -> c.minFreeSlots = i(s, c.minFreeSlots));
        row("Odświeżanie rynku (ms)", lx, y0 + st * 3, lw, fw, f(c.refreshMs), s -> c.refreshMs = Math.max(200, i(s, c.refreshMs)));
        row("Wystawianie co (ms)", lx, y0 + st * 4, lw, fw, f(c.sellIntervalMs), s -> c.sellIntervalMs = i(s, c.sellIntervalMs));
        row("Max zjazd ceny %", lx, y0 + st * 5, lw, fw, f(c.maxUndercutPercent), s -> c.maxUndercutPercent = d(s, c.maxUndercutPercent));
        row("Stron do skanu", lx, y0 + st * 6, lw, fw, f(c.scanPages), s -> c.scanPages = Math.max(1, i(s, c.scanPages)));

        int tw = pw / 2 - 22;
        tog(rx, y0, tw, "Auto-wystawianie", c.autoSell, v -> c.autoSell = v);
        tog(rx, y0 + st, tw, "Wystawiaj tylko kupione", c.sellOnlyBought, v -> c.sellOnlyBought = v);
        tog(rx, y0 + st * 2, tw, "Auto-reconnect", c.autoReconnect, v -> c.autoReconnect = v);
        tog(rx, y0 + st * 3, tw, "HUD", c.hud, v -> c.hud = v);
        tog(rx, y0 + st * 4, tw, "Zdejmuj stare oferty", c.relistEnabled, v -> c.relistEnabled = v);
        tog(rx, y0 + st * 5, tw, "Kupuj bez salda (ryzyko)", c.buyWhenBalanceUnknown, v -> c.buyWhenBalanceUnknown = v);
        lbl("Zdejmuj po (min)", rx, y0 + st * 6 + 4, DIM);
        tf(rx + 110, y0 + st * 6, 60, f(c.relistAfterMs / 60000.0), 8, s -> c.relistAfterMs = (int) (d(s, c.relistAfterMs / 60000.0) * 60000));

        int wy = y0 + st * 7 + 6;
        row("Webhook Discord", lx, wy, 100, pw - 32 - 100, c.webhookUrl, s -> c.webhookUrl = s.trim());
        row("Komenda moich ofert", lx, wy + st, 120, 150, c.myOffersCommand, s -> c.myOffersCommand = s.trim());
    }

    List<Cfg.Rule> rules() {
        return c().rules;
    }

    Cfg.Rule cur() {
        List<Cfg.Rule> r = rules();
        if (r.isEmpty()) return null;
        selRule = Math.max(0, Math.min(selRule, r.size() - 1));
        return r.get(selRule);
    }

    int listTop() { return py + 62; }
    int listBottom() { return py + ph - 34; }
    int rowsVisible() { return Math.max(1, (listBottom() - listTop()) / 18); }

    void buildRules() {
        int lx = px + 12;
        int by = py + ph - 28;
        addDrawableChild(new Btn(lx, by, 46, 18, "+ Nowa", () -> {
            Cfg.Rule r = new Cfg.Rule();
            r.name = "Nowa reguła " + (rules().size() + 1);
            rules().add(r);
            selRule = rules().size() - 1;
            rebuild();
        }));
        addDrawableChild(new Btn(lx + 50, by, 46, 18, "Kopiuj", () -> {
            Cfg.Rule r = cur();
            if (r == null) return;
            Cfg.Rule cp = G.fromJson(G.toJson(r), Cfg.Rule.class);
            cp.name = r.name + " (kopia)";
            rules().add(cp);
            selRule = rules().size() - 1;
            rebuild();
        }));
        addDrawableChild(new Btn(lx + 100, by, 46, 18, "Usuń", () -> {
            if (cur() == null) return;
            rules().remove(selRule);
            selRule = Math.max(0, selRule - 1);
            rebuild();
        }));

        Cfg.Rule r = cur();
        if (r == null) return;
        int ex = px + 170, ew = pw - 182;
        String[] sn = {"Ogólne", "Kupno", "Sprzedaż"};
        for (int k = 0; k < 3; k++) {
            final int kk = k;
            Btn b = new Btn(ex + k * 84, py + 62, 80, 18, sn[k], () -> { sub = kk; rebuild(); });
            b.sel = sub == k;
            addDrawableChild(b);
        }
        int y = py + 90, st = 24, lw = 118, fw = ew - lw;
        if (sub == 0) {
            tog(ex, y, 160, "Reguła włączona", r.enabled, v -> r.enabled = v);
            row("Nazwa", ex, y + st, lw, fw, r.name, s -> r.name = s.isBlank() ? r.name : s);
            row("Przedmioty", ex, y + st * 2, lw, fw, String.join(", ", r.items), s -> r.items = csv(s));
            row("Wymagane enchanty", ex, y + st * 3, lw, fw, enchText(r.requireEnchants), s -> r.requireEnchants = ench(s));
            row("Zakazane enchanty", ex, y + st * 4, lw, fw, String.join(", ", r.forbidEnchants), s -> r.forbidEnchants = csv(s));
            row("Zakresy obrażeń %", ex, y + st * 5, lw, fw, tiersText(r.tiers), s -> r.tiers = tiersParse(s));
            lbl("Przedmioty: *_boots, *_sword, minecraft:ender_pearl   Enchanty: mending:1   Zakazane: curse", ex, y + st * 6 + 2, DIM);
            lbl("Zakresy: 0-15=50k; 30-44=500k; 45-60=20%   (liczba = max cena/szt., % = tańsze od rynku)", ex, y + st * 6 + 14, DIM);
        } else if (sub == 1) {
            tog(ex, y, 160, "Kupuj", r.buy, v -> r.buy = v);
            row("Min. sztuk w ofercie", ex, y + st, lw, 70, f(r.minCount), s -> r.minCount = Math.max(1, i(s, r.minCount)));
            row("Max sztuk w ofercie", ex, y + st * 2, lw, 70, f(r.maxCount), s -> r.maxCount = Math.max(1, i(s, r.maxCount)));
            row("Max cena za sztukę", ex, y + st * 3, lw, 110, f(r.maxUnitPrice), s -> r.maxUnitPrice = D(s));
            row("Taniej od rynku (%)", ex, y + st * 4, lw, 110, f(r.percentBelowMarket), s -> r.percentBelowMarket = D(s));
            row("Max cena całej oferty", ex, y + st * 5, lw, 110, f(r.maxTotalPrice), s -> r.maxTotalPrice = d(s, 0));
            lbl("Gdy ustawisz obie ceny, mod bierze niższą z nich. Puste pole = wyłączone.", ex, y + st * 6 + 2, DIM);
        } else {
            tog(ex, y, 160, "Wystawiaj", r.sell, v -> r.sell = v);
            row("Taniej od rynku (%)", ex, y + st, lw, 70, f(r.sellUndercutPercent), s -> r.sellUndercutPercent = d(s, r.sellUndercutPercent));
            row("Albo taniej o ($)", ex, y + st * 2, lw, 90, r.sellUndercutFlat < 0 ? "" : f(r.sellUndercutFlat), s -> r.sellUndercutFlat = s.isBlank() ? -1 : d(s, -1));
            row("Partie po (szt., 0=stack)", ex, y + st * 3, lw + 30, 60, f(r.sellCount), s -> r.sellCount = Math.max(0, i(s, r.sellCount)));
            row("Zostaw w eq (szt.)", ex, y + st * 4, lw, 60, f(r.reserve), s -> r.reserve = Math.max(0, i(s, r.reserve)));
            row("Min. cena za sztukę", ex, y + st * 5, lw, 100, f(r.minSellPrice), s -> r.minSellPrice = d(s, 0));
            row("Min. zysk (%)", ex, y + st * 6, lw, 70, f(r.minProfitPercent), s -> r.minProfitPercent = d(s, 0));
            row("Cena awaryjna/szt.", ex, y + st * 7, lw, 100, f(r.fixedSellPrice), s -> r.fixedSellPrice = d(s, 0));
        }
    }

    void buildStats() {
        addDrawableChild(new Btn(px + 12, py + ph - 28, 110, 18, "Zeruj statystyki", () -> { bot.resetStats(); }));
    }

    // ---------- rysowanie ----------

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // celowo puste - rysujemy wlasne tlo (unika podwojnego rozmycia)
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        ctx.fill(0, 0, width, height, BG);
        ctx.fill(px, py, px + pw, py + ph, PANEL);
        ctx.drawBorder(px, py, pw, ph, LINE);
        ctx.fill(px, py, px + pw, py + 3, ACC);
        ctx.drawTextWithShadow(textRenderer, "AutoRynek", px + 14, py + 13, TXT);
        ctx.drawText(textRenderer, bot.statusText(), px + 80, py + 13, DIM, false);
        ctx.fill(px + 8, py + 58, px + pw - 8, py + 59, LINE);

        for (Lbl l : labels) ctx.drawText(textRenderer, l.t, l.x, l.y, l.c, false);

        if (tab == 1) renderRuleList(ctx, mx, my);
        if (tab == 2) renderStats(ctx);
        super.render(ctx, mx, my, delta);
    }

    void renderRuleList(DrawContext ctx, int mx, int my) {
        int x = px + 12, w = 150;
        ctx.fill(x, listTop(), x + w, listBottom(), PANEL2);
        ctx.drawBorder(x, listTop(), w, listBottom() - listTop(), LINE);
        List<Cfg.Rule> r = rules();
        int vis = rowsVisible();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, r.size() - vis)));
        for (int k = 0; k < vis && k + scroll < r.size(); k++) {
            int idx = k + scroll;
            int ry = listTop() + k * 18;
            boolean hov = mx >= x && mx < x + w && my >= ry && my < ry + 18;
            if (idx == selRule) ctx.fill(x + 1, ry, x + w - 1, ry + 18, 0xFF34305A);
            else if (hov) ctx.fill(x + 1, ry, x + w - 1, ry + 18, HOVER);
            Cfg.Rule rr = r.get(idx);
            ctx.fill(x + 6, ry + 6, x + 12, ry + 12, rr.enabled ? GOOD : 0xFF55556E);
            String nm = rr.name;
            if (textRenderer.getWidth(nm) > w - 26) nm = textRenderer.trimToWidth(nm, w - 32) + "…";
            ctx.drawText(textRenderer, nm, x + 18, ry + 5, idx == selRule ? 0xFFFFFFFF : TXT, false);
        }
        if (r.isEmpty()) ctx.drawText(textRenderer, "Brak reguł - dodaj nową", x + 8, listTop() + 8, DIM, false);
    }

    void renderStats(DrawContext ctx) {
        int x = px + 16, y = py + 70;
        ctx.drawText(textRenderer, "Sesja", x, y, 0xFFB9A8FF, false);
        y += 14;
        for (String line : bot.statsText().split("\n")) {
            ctx.drawText(textRenderer, line, x, y, TXT, false);
            y += 13;
        }
        y += 8;
        ctx.drawText(textRenderer, "Bieżące ustawienia", x, y, 0xFFB9A8FF, false);
        y += 14;
        ctx.drawText(textRenderer, "Reguł aktywnych: " + c().rules.stream().filter(r -> r.enabled).count() + " / " + c().rules.size()
            + "   |   min. stan konta: " + Parse.money(c().minBalance) + "   |   podatek " + f(c().taxPercent) + "%", x, y, DIM, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (tab == 1 && button == 0) {
            int x = px + 12, w = 150;
            if (mx >= x && mx < x + w && my >= listTop() && my < listBottom()) {
                int idx = (int) ((my - listTop()) / 18) + scroll;
                if (idx >= 0 && idx < rules().size()) {
                    selRule = idx;
                    rebuild();
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (tab == 1 && mx < px + 170) {
            scroll -= (int) Math.signum(vAmount);
            return true;
        }
        return super.mouseScrolled(mx, my, hAmount, vAmount);
    }

    @Override
    public void removed() {
        Cfg c = c();
        c.rules.removeIf(r -> r == null);
        CfgIO.save(bot.cfgFile, c);
        bot.book.samplesNeeded = Math.max(1, c.refSamples);
        bot.book.ttlMs = c.bookTtlMs;
        super.removed();
    }
}
