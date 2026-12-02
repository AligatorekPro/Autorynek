package pl.autorynek;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;

/** Mozg moda: maszyna stanow kupowania + wystawiania. Gdy on == false nic nie jest wysylane ani klikane. */
public class Bot {
    enum S { IDLE, OPENING, SCAN, CONFIRM, WAIT, SELL, RELIST }

    static class Cand {
        Lot lot; Cfg.Rule rule; int tier;
    }

    static class Pending {
        Lot lot; Cfg.Rule rule; int tier; int countBefore; int syncId; long clickT;
    }

    static class Job {
        int inv; String id; String key; int qty; double total; double unit; Cfg.Rule rule; int tier;
        int countBefore; String desc;
    }

    static class Later {
        long at; Runnable r;
    }

    final MinecraftClient mc = MinecraftClient.getInstance();
    final Path cfgFile = FabricLoader.getInstance().getConfigDir().resolve("autorynek.json");
    final Path basisFile = FabricLoader.getInstance().getConfigDir().resolve("autorynek_state.json");
    final Path gameDir = FabricLoader.getInstance().getGameDir();
    final Random rnd = new Random();

    Cfg cfg;
    final Book book = new Book();
    final Stats st = new Stats();

    boolean on = false;
    boolean logChat = false;
    S s = S.IDLE;
    long stateT, nextAct, pauseUntil, lastProgress, lastSell, listBlockUntil, blockedSince;
    int lastHash, sortClicks, sellPhase;
    boolean full;
    long phaseT;
    long fBought, fNoMoney, fGone, fListed, fLimit;
    Pending pend;
    Job job;
    double lastBal = -1;
    final ArrayDeque<Job> sellQ = new ArrayDeque<>();
    final Map<Integer, Long> failedSlots = new HashMap<>();
    final Map<String, Long> skipKeys = new HashMap<>();
    final List<Later> delayed = new ArrayList<>();

    // skan stron
    int pageIdx;
    // zdejmowanie ofert
    long relistNext, relistT;
    int relistPhase, relistSync, relistCountBefore;
    Book.Tracked relistTarget;
    // polaczenie
    boolean wasOn, reconnectInitiated;
    long reconnectAt, resumeAt, hourStart;
    int reconnectsHour;
    ServerInfo lastInfo;
    /** GUI otwieramy z ticku (komenda zamyka czat po wykonaniu) */
    public boolean openGui;

    public Bot() {
        Hist.dir = gameDir;
        reload();
        CfgIO.loadBook(basisFile, book);
    }

    public void reload() {
        cfg = CfgIO.load(cfgFile);
        book.samplesNeeded = Math.max(1, cfg.refSamples);
        book.ttlMs = cfg.bookTtlMs;
    }

    // ---------- pomocnicze ----------

    void say(String m) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("\u00a7b[AutoRynek] \u00a7f" + m), false);
    }

    void hook(String title, String desc, int color) {
        Hook.send(cfg.webhookUrl, title, desc, color);
    }

    void later(long ms, Runnable r) {
        Later l = new Later();
        l.at = System.currentTimeMillis() + ms;
        l.r = r;
        delayed.add(l);
    }

    long jit(int ms) {
        long j = (long) ms * cfg.jitterPercent / 100;
        return j > 0 ? ms + rnd.nextInt((int) (2 * j + 1)) - j : ms;
    }

    void go(S ns, long now) {
        s = ns;
        stateT = now;
        lastProgress = now;
        if (ns == S.SCAN) { sortClicks = 0; pageIdx = 0; }
    }

    void prog(long now) {
        lastProgress = now;
    }

    GenericContainerScreenHandler cont(ClientPlayerEntity p) {
        return p.currentScreenHandler instanceof GenericContainerScreenHandler g ? g : null;
    }

    int free(ClientPlayerEntity p) {
        int n = 0;
        for (int i = 0; i < 36; i++) if (p.getInventory().getStack(i).isEmpty()) n++;
        return n;
    }

    static String idOf(ItemStack st) {
        return Registries.ITEM.getId(st.getItem()).toString();
    }

    int countItem(ClientPlayerEntity p, String id) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (!st.isEmpty() && idOf(st).equals(id)) n += st.getCount();
        }
        return n;
    }

    boolean hasPrice(ItemStack st) {
        for (String t : Items.lore(st)) if (cfg.pricePat().matcher(t).find()) return true;
        return false;
    }

    boolean hasSellerLore(ItemStack st) {
        for (String t : Items.lore(st)) if (Parse.norm(t).contains("wystawi")) return true;
        return false;
    }

    int findConfirm(GenericContainerScreenHandler g) {
        int n = g.getRows() * 9;
        if (cfg.confirmSlot >= 0 && cfg.confirmSlot < n) {
            ItemStack st = g.getSlot(cfg.confirmSlot).getStack();
            if (!st.isEmpty() && Msg.has(cfg.reConfirmName, Parse.norm(st.getName().getString()))) return cfg.confirmSlot;
        }
        for (int i = 0; i < n; i++) {
            ItemStack st = g.getSlot(i).getStack();
            if (st.isEmpty()) continue;
            if (!Msg.has(cfg.reConfirmName, Parse.norm(st.getName().getString()))) continue;
            if (hasSellerLore(st)) continue;
            return i;
        }
        return -1;
    }

    boolean isMarket(GenericContainerScreenHandler g) {
        if (findConfirm(g) >= 0) return false;
        int n = g.getRows() * 9;
        for (int i = 0; i < n; i++) {
            ItemStack st = g.getSlot(i).getStack();
            if (!st.isEmpty() && hasPrice(st)) return true;
        }
        String title = mc.currentScreen != null ? Parse.norm(mc.currentScreen.getTitle().getString()) : "";
        return !title.isEmpty() && Msg.has(cfg.marketTitle, title);
    }

    int hash(ClientPlayerEntity p) {
        GenericContainerScreenHandler g = cont(p);
        if (g == null) return mc.currentScreen == null ? 0 : mc.currentScreen.getClass().hashCode();
        int ne = 0;
        int n = g.getRows() * 9;
        for (int i = 0; i < n; i++) if (!g.getSlot(i).getStack().isEmpty()) ne++;
        return g.syncId * 31 + ne;
    }

    // ---------- wlaczanie / wylaczanie ----------

    public void set(boolean v) {
        if (!v) wasOn = false;
        if (v == on) return;
        on = v;
        long now = System.currentTimeMillis();
        resetAll(now);
        if (on) {
            lastSell = now;
            double bal = Balance.get();
            lastBal = bal;
            if (st.startBalance < 0) st.startBalance = bal;
            say("\u00a7aWLACZONY");
            if (bal < 0) say("\u00a7eNie widze stanu konta na scoreboardzie - bez tego nie kupuje (zmien buyWhenBalanceUnknown w configu na wlasne ryzyko).");
        } else {
            say("\u00a7cWYLACZONY - nic nie wysylam i nie klikam.");
        }
    }

    void resetAll(long now) {
        s = S.IDLE;
        stateT = lastProgress = now;
        nextAct = 0;
        pauseUntil = 0;
        pend = null;
        job = null;
        sellQ.clear();
        sellPhase = 0;
        delayed.clear();
        failedSlots.clear();
        full = false;
        blockedSince = 0;
    }

    // ---------- wiadomosci z czatu ----------

    public void onMessage(Text msg, boolean overlay) {
        if (overlay) return;
        String raw = msg.getString();
        if (logChat) Hist.append("autorynek_chat.log", java.time.LocalTime.now().withNano(0) + "\t" + raw.replace('\n', ' '));
        if (!on) return;
        if (Msg.looksLikePlayerChat(raw)) return;
        String n = Parse.norm(raw);
        long now = System.currentTimeMillis();
        if (Msg.has(cfg.reBought, n)) fBought = now;
        if (Msg.has(cfg.reNoMoney, n)) fNoMoney = now;
        if (Msg.has(cfg.reGone, n)) fGone = now;
        if (Msg.has(cfg.reListed, n)) fListed = now;
        if (Msg.has(cfg.reLimit, n)) fLimit = now;
        if (Msg.has(cfg.reSold, n)) {
            double v = Msg.money(n);
            st.sold(v);
            matchSold(v, now);
            String line = Parse.clean(raw);
            Hist.log("SOLD", line);
            later(1500, () -> {
                double bal = Balance.get();
                hook("Sprzedano", line + "\n\nStan konta: " + Parse.money(bal), 0x2ECC71);
            });
        }
    }

    // ---------- glowna petla ----------

    public void tick() {
        reconnectTick(System.currentTimeMillis());
        if (!on) return;
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.interactionManager == null) return;
        long now = System.currentTimeMillis();

        Iterator<Later> it = delayed.iterator();
        List<Runnable> run = new ArrayList<>();
        while (it.hasNext()) {
            Later l = it.next();
            if (now >= l.at) { run.add(l.r); it.remove(); }
        }
        for (Runnable r : run) r.run();

        if (now < pauseUntil) return;
        watch(now, p);
        switch (s) {
            case IDLE -> idle(now, p);
            case OPENING -> opening(now, p);
            case SCAN -> scan(now, p);
            case CONFIRM -> confirm(now, p);
            case WAIT -> waitBuy(now, p);
            case SELL -> sell(now, p);
            case RELIST -> relist(now, p);
        }
    }

    void watch(long now, ClientPlayerEntity p) {
        int h = hash(p);
        if (h != lastHash) { lastHash = h; prog(now); }
        if (s == S.IDLE) { lastProgress = now; return; }
        if (now - lastProgress > cfg.stuckMs) {
            say("\u00a7eZacielo sie - zamykam rynek i robie " + (cfg.stuckPauseMs / 1000) + "s przerwy.");
            Hist.log("STUCK", s.toString());
            hook("Zacięcie", "Stan: " + s + " - przerwa " + (cfg.stuckPauseMs / 1000) + "s", 0xE67E22);
            if (cont(p) != null) p.closeHandledScreen();
            pend = null; job = null; sellQ.clear(); sellPhase = 0;
            pauseUntil = now + cfg.stuckPauseMs;
            go(S.IDLE, now);
        }
    }

    void idle(long now, ClientPlayerEntity p) {
        if (now < nextAct) return;
        GenericContainerScreenHandler g = cont(p);
        if (g != null && isMarket(g)) { blockedSince = 0; go(S.SCAN, now); return; }
        if (mc.currentScreen != null) {
            if (blockedSince == 0) blockedSince = now;
            if (g != null && now - blockedSince > 3000) { p.closeHandledScreen(); blockedSince = 0; }
            return;
        }
        blockedSince = 0;

        int fr = free(p);
        if (fr == 0) full = true;
        if (full && fr >= cfg.minFreeSlots) full = false;

        boolean sellDue = cfg.autoSell && now >= listBlockUntil && (full || now - lastSell > cfg.sellIntervalMs);
        if (sellDue) {
            if (startSell(p, now)) return;
            lastSell = now;
        }
        if (cfg.relistEnabled && !cfg.myOffersCommand.isBlank() && now >= relistNext && !book.listings.isEmpty()) {
            if (startRelist(p, now)) return;
        }
        if (full) return; // pelne eq - nie skanujemy dopoki nie zrobi sie miejsce

        p.networkHandler.sendChatCommand(cfg.marketCommand);
        go(S.OPENING, now);
        nextAct = now + jit(cfg.clickDelayMs);
    }

    void opening(long now, ClientPlayerEntity p) {
        GenericContainerScreenHandler g = cont(p);
        if (g != null && isMarket(g)) { go(S.SCAN, now); return; }
        if (now - stateT > 3000) { go(S.IDLE, now); nextAct = now + jit(800); }
    }

    boolean sortOk(GenericContainerScreenHandler g, ClientPlayerEntity p, long now) {
        if (cfg.sortSlot < 0 || cfg.sortSlot >= g.getRows() * 9) return true;
        ItemStack st = g.getSlot(cfg.sortSlot).getStack();
        if (st.isEmpty()) return true;
        LoreComponent lc = st.get(DataComponentTypes.LORE);
        if (lc == null) return true;
        for (Text line : lc.lines()) {
            if (!Parse.norm(line.getString()).contains(cfg.sortKeyword)) continue;
            if (isHighlighted(line)) return true;
            if (sortClicks < 3) {
                mc.interactionManager.clickSlot(g.syncId, cfg.sortSlot, 0, SlotActionType.PICKUP, p);
                sortClicks++;
                nextAct = now + jit(450);
                prog(now);
                return false;
            }
            return true;
        }
        return true;
    }

    static boolean isHighlighted(Text line) {
        if (colorHl(line)) return true;
        for (Text sib : line.getSiblings()) if (colorHl(sib)) return true;
        return false;
    }

    static boolean colorHl(Text t) {
        TextColor c = t.getStyle().getColor();
        return c != null && (c.getRgb() == 0xFFFF55 || c.getRgb() == 0xFFAA00);
    }

    void scan(long now, ClientPlayerEntity p) {
        GenericContainerScreenHandler g = cont(p);
        if (g == null || !isMarket(g)) {
            if (now - stateT > 2000) go(S.IDLE, now);
            return;
        }
        if (now < nextAct) return;
        if (!sortOk(g, p, now)) return;
        prog(now);

        double bal = Balance.get();
        lastBal = bal;
        int fr = free(p);
        List<Cand> cands = new ArrayList<>();
        int n = g.getRows() * 9;
        for (int i = 0; i < n; i++) {
            ItemStack stack = g.getSlot(i).getStack();
            if (stack.isEmpty()) continue;
            Lot l = Items.lot(stack, i, cfg.pricePat());
            if (l.price <= 0) continue;
            Cfg.Rule r = null;
            int t = -1;
            for (Cfg.Rule c : cfg.rules) {
                if (!c.enabled || !c.matchesItem(l) || !c.matchesEnchants(l)) continue;
                int ti = c.tierIndex(l);
                if (ti == -2) continue;
                r = c; t = ti;
                break;
            }
            if (r == null) continue;
            book.seen(r.key(t), l.unit(), now);
            if (!r.buy) continue;
            if (l.count < r.minCount || l.count > r.maxCount) continue;
            if (r.maxTotalPrice > 0 && l.price > r.maxTotalPrice) continue;
            double lim = r.buyLimit(t, book);
            if (Double.isNaN(lim) || l.unit() > lim) continue;
            if (bal >= 0) {
                if (bal - l.price < cfg.minBalance) continue;
            } else if (!cfg.buyWhenBalanceUnknown) {
                continue;
            }
            if (fr < 1) continue;
            Long fu = failedSlots.get(i);
            if (fu != null && fu > now) continue;
            Cand c = new Cand();
            c.lot = l; c.rule = r; c.tier = t;
            cands.add(c);
        }

        if (!cands.isEmpty()) {
            cands.sort(Comparator.comparingDouble((Cand x) -> -score(x, now)).thenComparingDouble(x -> x.lot.unit()));
            Cand c = cands.get(0);
            Pending pd = new Pending();
            pd.lot = c.lot; pd.rule = c.rule; pd.tier = c.tier;
            pd.countBefore = countItem(p, c.lot.id);
            pd.syncId = g.syncId;
            pd.clickT = now;
            pend = pd;
            fBought = fNoMoney = fGone = 0;
            mc.interactionManager.clickSlot(g.syncId, c.lot.slot, 0, SlotActionType.PICKUP, p);
            go(S.CONFIRM, now);
            nextAct = now + jit(cfg.clickDelayMs);
            return;
        }

        if (pageIdx < cfg.scanPages - 1 && cfg.nextPageSlot >= 0 && cfg.nextPageSlot < n
            && !g.getSlot(cfg.nextPageSlot).getStack().isEmpty()) {
            mc.interactionManager.clickSlot(g.syncId, cfg.nextPageSlot, 0, SlotActionType.PICKUP, p);
            pageIdx++;
            nextAct = now + jit(300);
            return;
        }
        pageIdx = 0;
        // nic do kupienia - odswiez rynek
        p.networkHandler.sendChatCommand(cfg.marketCommand);
        nextAct = now + jit(cfg.refreshMs);
    }

    void confirm(long now, ClientPlayerEntity p) {
        if (pend == null) { go(S.IDLE, now); return; }
        if (checkBought(now, p)) return;
        GenericContainerScreenHandler g = cont(p);
        if (g == null) {
            if (now - stateT > cfg.buyTimeoutMs) fail(now, "brak okna potwierdzenia");
            return;
        }
        if (g.syncId == pend.syncId) {
            if (now - stateT > 1500) fail(now, "nie otworzylo sie potwierdzenie");
            return;
        }
        if (now < nextAct) return;
        int c = findConfirm(g);
        if (c < 0) {
            if (now - stateT > cfg.buyTimeoutMs) fail(now, "nie znalazlem przycisku potwierdzenia");
            return;
        }
        if (now - stateT < cfg.confirmDelayMs) return;
        mc.interactionManager.clickSlot(g.syncId, c, 0, SlotActionType.PICKUP, p);
        go(S.WAIT, now);
    }

    void waitBuy(long now, ClientPlayerEntity p) {
        if (pend == null) { go(S.IDLE, now); return; }
        if (checkBought(now, p)) return;
        if (fNoMoney >= pend.clickT) { fail(now, "brak srodkow"); return; }
        if (fGone >= pend.clickT) { fail(now, "oferta juz nie istnieje"); return; }
        if (now - stateT > cfg.buyTimeoutMs) fail(now, fBought >= pend.clickT ? "komunikat bez przedmiotu w eq (niepotwierdzone)" : "timeout");
    }

    /** Prawdziwy zakup = przedmiot faktycznie pojawil sie w ekwipunku. */
    boolean checkBought(long now, ClientPlayerEntity p) {
        int delta = countItem(p, pend.lot.id) - pend.countBefore;
        if (delta <= 0) return false;
        Pending pd = pend;
        pend = null;
        double paid = pd.lot.price;
        String key = pd.lot.key();
        book.addCost(key, delta, paid);
        CfgIO.saveBook(basisFile, book);
        double ref = book.ref(pd.rule.key(pd.tier), now);
        double est = Double.isNaN(ref) ? Double.NaN : ref * (1 - cfg.taxPercent / 100.0) * delta - paid;
        st.bought(delta, paid, est);
        String desc = pd.lot.describe();
        Hist.log("BUY", desc + "\tx" + delta + "\t" + (long) paid);
        say("\u00a7aKupiono: \u00a7f" + desc + " x" + delta + " za " + Parse.money(paid));
        later(1200, () -> {
            double bal = Balance.get();
            hook("Kupiono",
                "**" + desc + "**\nIlość: " + delta + "\nZa: " + Parse.money(paid)
                    + " (" + Parse.money(paid / delta) + "/szt.)\nCena rynkowa: " + Parse.money(ref)
                    + "\nSzacowany zarobek: " + Parse.money(est)
                    + "\nStan konta: " + Parse.money(bal), 0x3498DB);
        });
        go(S.IDLE, now);
        nextAct = now + jit(300);
        return true;
    }

    void fail(long now, String why) {
        if (pend != null) {
            failedSlots.put(pend.lot.slot, now + 3000);
            Hist.log("BUY_FAIL", pend.lot.describe() + "\t" + why);
        }
        pend = null;
        go(S.IDLE, now);
        nextAct = now + jit(500);
    }

    // ---------- wystawianie ----------

    double sellUnit(Cfg.Rule r, int tier, String key) {
        double ref = book.ref(r.key(tier));
        double cost = book.unitCost(key);
        double floor = r.minSellPrice;
        if (!Double.isNaN(cost)) {
            floor = Math.max(floor, cost / (1 - cfg.taxPercent / 100.0) * (1 + r.minProfitPercent / 100.0));
        }
        double p;
        if (Double.isNaN(ref)) {
            if (r.fixedSellPrice > 0) p = r.fixedSellPrice;
            else return Double.NaN;
        } else {
            p = r.sellUndercutFlat >= 0 ? ref - r.sellUndercutFlat : ref * (1 - r.sellUndercutPercent / 100.0);
            p = Math.max(p, ref * (1 - cfg.maxUndercutPercent / 100.0));
        }
        return Math.max(p, floor);
    }

    List<Job> buildJobs(ClientPlayerEntity p, long now) {
        class Row { int i; Lot lot; Cfg.Rule rule; int tier; }
        List<Row> rows = new ArrayList<>();
        Map<String, Integer> total = new HashMap<>();
        for (int i = 0; i < 36; i++) {
            ItemStack st = p.getInventory().getStack(i);
            if (st.isEmpty()) continue;
            Lot l = Items.lot(st, i, null);
            for (Cfg.Rule r : cfg.rules) {
                if (!r.enabled || !r.sell || !r.matchesItem(l) || !r.matchesEnchants(l)) continue;
                int t = r.tierIndex(l);
                if (t == -2) continue;
                Row row = new Row();
                row.i = i; row.lot = l; row.rule = r; row.tier = t;
                rows.add(row);
                total.merge(l.key(), l.count, Integer::sum);
                break;
            }
        }
        List<Job> out = new ArrayList<>();
        Map<String, Integer> left = new HashMap<>();
        for (Row row : rows) {
            String key = row.lot.key();
            Long skip = skipKeys.get(key);
            if (skip != null && skip > now) continue;
            double owned = book.ownedQty(key);
            if (cfg.sellOnlyBought && owned <= 0) continue;
            int sellable = left.computeIfAbsent(key, k -> total.get(k) - row.rule.reserve);
            if (sellable <= 0) continue;
            int qty = row.rule.sellCount > 0 ? row.rule.sellCount : row.lot.count;
            if (qty > row.lot.count) {
                if (row.rule.sellCount > 0) continue;
                qty = row.lot.count;
            }
            qty = Math.min(qty, sellable);
            if (cfg.sellOnlyBought) qty = Math.min(qty, (int) owned);
            if (qty <= 0) continue;
            double unit = sellUnit(row.rule, row.tier, key);
            if (Double.isNaN(unit) || unit <= 0) continue;
            Job j = new Job();
            j.inv = row.i; j.id = row.lot.id; j.key = key; j.qty = qty; j.unit = unit; j.total = unit * qty;
            j.rule = row.rule; j.tier = row.tier; j.desc = row.lot.describe();
            out.add(j);
            left.put(key, sellable - qty);
        }
        out.sort((a, b) -> {
            Double sa = book.speed.get(a.rule.key(a.tier));
            Double sb2 = book.speed.get(b.rule.key(b.tier));
            if (sa != null && sb2 != null && !sa.equals(sb2)) return Double.compare(sa, sb2);
            if (sa != null && sb2 == null) return -1;
            if (sa == null && sb2 != null) return 1;
            return Double.compare(b.total, a.total);
        });
        return out;
    }

    boolean startSell(ClientPlayerEntity p, long now) {
        List<Job> jobs = buildJobs(p, now);
        if (jobs.isEmpty()) return false;
        sellQ.clear();
        sellQ.addAll(jobs);
        sellPhase = 0;
        go(S.SELL, now);
        nextAct = now;
        return true;
    }

    void endSell(long now) {
        sellQ.clear();
        job = null;
        sellPhase = 0;
        lastSell = now;
        go(S.IDLE, now);
        nextAct = now + jit(300);
    }

    void sell(long now, ClientPlayerEntity p) {
        if (!cfg.autoSell) { endSell(now); return; }
        if (now < nextAct) return;
        switch (sellPhase) {
            case 0 -> {
                if (mc.currentScreen != null) {
                    if (cont(p) != null) { p.closeHandledScreen(); nextAct = now + jit(250); }
                    else nextAct = now + 300;
                    return;
                }
                job = sellQ.poll();
                if (job == null) { endSell(now); return; }
                ItemStack st = p.getInventory().getStack(job.inv);
                if (st.isEmpty() || !idOf(st).equals(job.id) || st.getCount() < job.qty) { nextAct = now; return; }
                sellPhase = 1;
                prog(now);
            }
            case 1 -> {
                int hot;
                if (job.inv < 9) {
                    p.getInventory().selectedSlot = job.inv;
                } else {
                    hot = p.getInventory().selectedSlot;
                    mc.interactionManager.clickSlot(p.playerScreenHandler.syncId, job.inv, hot, SlotActionType.SWAP, p);
                }
                sellPhase = 2;
                nextAct = now + jit(cfg.sellStepMs);
                prog(now);
            }
            case 2 -> {
                ItemStack hand = p.getMainHandStack();
                if (hand.isEmpty() || !idOf(hand).equals(job.id) || hand.getCount() < job.qty) {
                    sellPhase = 0;
                    nextAct = now + jit(300);
                    return;
                }
                long price = Math.max(1, Math.round(cfg.sellPriceIsTotal ? job.total : job.unit));
                String cmd = cfg.sellCommand.replace("{qty}", String.valueOf(job.qty)).replace("{price}", String.valueOf(price));
                if (cmd.startsWith("/")) cmd = cmd.substring(1);
                job.countBefore = countItem(p, job.id);
                fListed = fLimit = 0;
                p.networkHandler.sendChatCommand(cmd);
                phaseT = now;
                sellPhase = 3;
                nextAct = now + 150;
                prog(now);
            }
            case 3 -> {
                if (fLimit >= phaseT && fLimit > 0) {
                    listBlockUntil = now + 120000;
                    say("\u00a7eLimit ofert - przerwa od wystawiania na 2 min.");
                    endSell(now);
                    return;
                }
                int delta = job.countBefore - countItem(p, job.id);
                if (delta > 0) {
                    listed(job, delta);
                    sellPhase = 0;
                    nextAct = now + jit(cfg.sellStepMs);
                    prog(now);
                } else if (now - phaseT > 2500) {
                    Hist.log("LIST_FAIL", job.desc);
                    skipKeys.put(job.key, now + 60000);
                    sellPhase = 0;
                    nextAct = now + jit(300);
                }
            }
            default -> sellPhase = 0;
        }
    }

    void listed(Job j, int delta) {
        double value = j.unit * delta;
        st.listed(value);
        double cost = book.unitCost(j.key);
        Book.Tracked tr = new Book.Tracked();
        tr.key = j.key; tr.ruleKey = j.rule.key(j.tier); tr.id = j.id; tr.desc = j.desc;
        tr.qty = delta; tr.unit = j.unit; tr.total = value;
        tr.cost = Double.isNaN(cost) ? 0 : cost * delta;
        tr.at = System.currentTimeMillis();
        book.listings.add(tr);
        book.removeQty(j.key, delta);
        CfgIO.saveBook(basisFile, book);
        Hist.log("LIST", j.desc + "\tx" + delta + "\t" + (long) value);
        say("\u00a7aWystawiono: \u00a7f" + j.desc + " x" + delta + " za " + Parse.money(value));
        double net = value * (1 - cfg.taxPercent / 100.0) - (Double.isNaN(cost) ? 0 : cost * delta);
        hook("Wystawiono",
            "**" + j.desc + "**\nIlość: " + delta + "\nCena: " + Parse.money(value)
                + "\nKoszt zakupu: " + Parse.money(Double.isNaN(cost) ? Double.NaN : cost * delta)
                + "\nZysk po podatku (jeśli się sprzeda): " + Parse.money(net), 0xF1C40F);
    }

    // ---------- statystyki i diagnostyka ----------

    public String statsText() {
        ClientPlayerEntity p = mc.player;
        double bal = Balance.get();
        double potInv = 0;
        if (p != null) {
            for (Job j : buildJobs(p, System.currentTimeMillis())) potInv += j.total * (1 - cfg.taxPercent / 100.0);
        }
        double potList = st.listedValue * (1 - cfg.taxPercent / 100.0);
        return "Czas: " + st.time() + " | konto: start " + Parse.money(st.startBalance) + " -> teraz " + Parse.money(bal)
            + " (zmiana " + (st.startBalance < 0 || bal < 0 ? "?" : Parse.money(bal - st.startBalance)) + ")\n"
            + "Kupione: " + st.boughtItems + " szt. (" + st.buyActions + " zakupow), wydane " + Parse.money(st.spent) + "\n"
            + "Wystawione: " + st.listedActions + ", sprzedane: " + st.soldActions + " (wartosc " + Parse.money(st.soldValue) + ")\n"
            + "Szacowany zarobek z kupionych: " + Parse.money(st.estProfit) + "\n"
            + "Moze jeszcze wpasc: z eq ~" + Parse.money(potInv) + ", z ofert na rynku ~" + Parse.money(potList) + "\n" + fastest();
    }

    public String statusText() {
        return (on ? "WLACZONY" : "WYLACZONY") + " | stan: " + s + " | konto: " + Parse.money(Balance.get())
            + " | reguly aktywne: " + cfg.rules.stream().filter(r -> r.enabled).count() + "/" + cfg.rules.size()
            + (full ? " | PELNE EQ" : "");
    }

    public void resetStats() {
        st.reset(Balance.get());
    }

    /** Zrzut aktualnego okna (rynek) do pliku autorynek_dump.txt - do strojenia ustawien. */
    public void dump() {
        ClientPlayerEntity p = mc.player;
        if (p == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("Tytul: ").append(mc.currentScreen == null ? "-" : mc.currentScreen.getTitle().getString()).append('\n');
        sb.append("Handler: ").append(p.currentScreenHandler.getClass().getName()).append('\n');
        GenericContainerScreenHandler g = cont(p);
        if (g != null) {
            sb.append("Rzedy: ").append(g.getRows()).append(" | market=").append(isMarket(g))
                .append(" | confirmSlot=").append(findConfirm(g)).append('\n');
            for (int i = 0; i < g.getRows() * 9; i++) {
                ItemStack st = g.getSlot(i).getStack();
                if (st.isEmpty()) continue;
                Lot l = Items.lot(st, i, cfg.pricePat());
                sb.append("--- slot ").append(i).append(": ").append(l.id).append(" | ").append(l.name)
                    .append(" x").append(l.count).append(" | cena=").append(l.price).append(" | xd=").append(l.xd)
                    .append(" | ench=").append(l.ench).append('\n');
                for (String t : Items.lore(st)) sb.append("      ").append(t).append('\n');
            }
        } else {
            sb.append("(brak okna kontenera)\n");
        }
        sb.append("\nBalans odczytany: ").append(Balance.get()).append('\n');
        try {
            Files.writeString(gameDir.resolve("autorynek_dump.txt"), sb.toString(), StandardCharsets.UTF_8);
            say("Zapisano autorynek_dump.txt w folderze gry.");
        } catch (Exception e) {
            say("Blad zapisu zrzutu: " + e);
        }
    }

    // ---------- ranking, szybkosc sprzedazy ----------

    /** Im wyzszy wynik, tym lepsza okazja: wieksza znizka wzgledem rynku, lekko premiowane szybko sprzedajace sie. */
    double score(Cand c, long now) {
        String rk = c.rule.key(c.tier);
        double ref = book.ref(rk, now);
        double disc = Double.isNaN(ref) || ref <= 0 ? 0 : (ref - c.lot.unit()) / ref;
        Double sp = book.speed.get(rk);
        double f = sp == null ? 1.0 : Math.max(0.5, Math.min(1.5, 1.5 - sp / 3600.0));
        return disc * f;
    }

    void matchSold(double v, long now) {
        if (v <= 0) return;
        Book.Tracked best = null;
        for (Book.Tracked t : book.listings) {
            double a = t.total;
            double b = t.total * (1 - cfg.taxPercent / 100.0);
            if (Math.abs(v - a) <= a * 0.03 || Math.abs(v - b) <= b * 0.03) {
                if (best == null || t.at < best.at) best = t;
            }
        }
        if (best == null) return;
        book.listings.remove(best);
        double sec = (now - best.at) / 1000.0;
        Double old = book.speed.get(best.ruleKey);
        book.speed.put(best.ruleKey, old == null ? sec : old * 0.7 + sec * 0.3);
        CfgIO.saveBook(basisFile, book);
    }

    String fastest() {
        List<Map.Entry<String, Double>> l = new ArrayList<>(book.speed.entrySet());
        l.sort(Map.Entry.comparingByValue());
        if (l.isEmpty()) return "Szybkosc sprzedazy: brak danych (potrzeba kilku sprzedazy)";
        StringBuilder sb = new StringBuilder("Najszybciej schodzi: ");
        for (int i = 0; i < Math.min(3, l.size()); i++) {
            String k = l.get(i).getKey();
            int h = k.lastIndexOf('#');
            sb.append(i > 0 ? ", " : "").append(h > 0 ? k.substring(0, h) : k).append(" (").append(Math.round(l.get(i).getValue() / 60)).append(" min)");
        }
        return sb.toString();
    }

    // ---------- zdejmowanie starych ofert ----------

    boolean relistWanted(Book.Tracked t, long now) {
        long age = now - t.at;
        if (age > cfg.relistAfterMs) return true;
        if (age > cfg.relistMinAgeMs) {
            double ref = book.ref(t.ruleKey, now);
            return !Double.isNaN(ref) && t.unit > ref * (1 + cfg.relistOverpricedPercent / 100.0);
        }
        return false;
    }

    Book.Tracked findTracked(Lot l) {
        for (Book.Tracked t : book.listings) {
            if (t.key.equals(l.key()) && t.qty == l.count && Math.abs(t.total - l.price) <= Math.max(1, t.total * 0.02)) return t;
        }
        return null;
    }

    boolean startRelist(ClientPlayerEntity p, long now) {
        relistNext = now + cfg.relistCheckMs;
        boolean due = false;
        for (Book.Tracked t : book.listings) {
            if (relistWanted(t, now)) { due = true; break; }
        }
        if (!due) return false;
        if (free(p) < 1) return false;
        if (cfg.relistRequireOtherItem && buildJobs(p, now).isEmpty()) return false;
        relistPhase = 0;
        relistTarget = null;
        go(S.RELIST, now);
        nextAct = now;
        return true;
    }

    void endRelist(long now) {
        relistTarget = null;
        relistPhase = 0;
        if (mc.player != null && cont(mc.player) != null) mc.player.closeHandledScreen();
        go(S.IDLE, now);
        nextAct = now + jit(500);
    }

    void relist(long now, ClientPlayerEntity p) {
        if (now < nextAct) return;
        switch (relistPhase) {
            case 0 -> {
                if (mc.currentScreen != null) {
                    if (cont(p) != null) p.closeHandledScreen();
                    nextAct = now + jit(300);
                    return;
                }
                String cmd = cfg.myOffersCommand.startsWith("/") ? cfg.myOffersCommand.substring(1) : cfg.myOffersCommand;
                p.networkHandler.sendChatCommand(cmd);
                relistPhase = 1;
                relistT = now;
                prog(now);
            }
            case 1 -> {
                GenericContainerScreenHandler g = cont(p);
                if (g == null) {
                    if (now - relistT > 3500) endRelist(now);
                    return;
                }
                int n = g.getRows() * 9;
                Book.Tracked target = null;
                int slot = -1;
                for (int i = 0; i < n; i++) {
                    ItemStack stack = g.getSlot(i).getStack();
                    if (stack.isEmpty()) continue;
                    Lot l = Items.lot(stack, i, cfg.pricePat());
                    if (l.price <= 0) continue;
                    Book.Tracked t = findTracked(l);
                    if (t == null || !relistWanted(t, now)) continue;
                    target = t;
                    slot = i;
                    break;
                }
                if (target == null) {
                    if (now - relistT > 1500) endRelist(now);
                    return;
                }
                relistTarget = target;
                relistCountBefore = countItem(p, target.id);
                relistSync = g.syncId;
                relistT = now;
                mc.interactionManager.clickSlot(g.syncId, slot, 0, SlotActionType.PICKUP, p);
                relistPhase = 2;
                nextAct = now + jit(cfg.clickDelayMs);
                prog(now);
            }
            case 2 -> {
                int delta = countItem(p, relistTarget.id) - relistCountBefore;
                if (delta > 0) { relistDone(now, delta); return; }
                GenericContainerScreenHandler g = cont(p);
                if (g != null && g.syncId != relistSync) {
                    int c = findConfirm(g);
                    if (c >= 0) {
                        mc.interactionManager.clickSlot(g.syncId, c, 0, SlotActionType.PICKUP, p);
                        relistSync = g.syncId;
                        relistT = now;
                        nextAct = now + jit(cfg.clickDelayMs);
                        prog(now);
                        return;
                    }
                }
                if (now - relistT > 3500) {
                    Hist.log("RELIST_FAIL", relistTarget.desc);
                    endRelist(now);
                }
            }
            default -> relistPhase = 0;
        }
    }

    void relistDone(long now, int delta) {
        Book.Tracked t = relistTarget;
        book.listings.remove(t);
        if (t.cost > 0) book.addCost(t.key, delta, t.cost * (delta / (double) Math.max(1, t.qty)));
        st.listedValue = Math.max(0, st.listedValue - t.total);
        CfgIO.saveBook(basisFile, book);
        Hist.log("RELIST", t.desc + "\tx" + delta);
        say("\u00a7eZdjeto stara oferte: \u00a7f" + t.desc + " x" + delta + " (wystawie ponownie po nowej cenie)");
        hook("Zdjęto starą ofertę", "**" + t.desc + "**\nIlość: " + delta + "\nStara cena: " + Parse.money(t.total), 0x95A5A6);
        lastSell = 0;
        endRelist(now);
    }

    // ---------- polaczenie ----------

    public void onDisconnect() {
        boolean w = on;
        if (on) {
            on = false;
            resetAll(System.currentTimeMillis());
        }
        wasOn = w;
    }

    public void onJoin() {
        if (wasOn && reconnectInitiated && cfg.autoReconnect) resumeAt = System.currentTimeMillis() + cfg.resumeDelayMs;
    }

    void reconnectTick(long now) {
        if (mc.player != null && mc.world != null) {
            ServerInfo si = mc.getCurrentServerEntry();
            if (si != null) lastInfo = si;
        }
        if (wasOn && cfg.autoReconnect && mc.currentScreen instanceof DisconnectedScreen) {
            if (reconnectAt == 0) {
                reconnectAt = now + cfg.reconnectDelayMs;
            } else if (now >= reconnectAt && lastInfo != null) {
                if (now - hourStart > 3600000L) { hourStart = now; reconnectsHour = 0; }
                reconnectAt = 0;
                if (reconnectsHour >= cfg.maxReconnectsPerHour) { wasOn = false; return; }
                reconnectsHour++;
                reconnectInitiated = true;
                ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(lastInfo.address), lastInfo, false, null);
            }
        }
        if (resumeAt > 0 && now >= resumeAt && mc.player != null && mc.world != null) {
            resumeAt = 0;
            wasOn = false;
            reconnectInitiated = false;
            set(true);
        }
    }

    public String hudLine() {
        return "\u00a7bAutoRynek \u00a7a\u25cf \u00a7f" + s + " \u00a77| \u00a7f" + Parse.money(lastBal)
            + " \u00a77| kupione " + st.buyActions + " | sprzedane " + st.soldActions;
    }
}
