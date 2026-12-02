package pl.autorynek;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;

/** Zamiana ItemStack z Minecrafta na nasz Lot. */
public final class Items {
    private Items() {}

    private static final Pattern XD =
        Pattern.compile("(?i)dodatkowe\\s+obra[z\u017c]enia\\s*\\+?\\s*(\\d+(?:[.,]\\d+)?)\\s*%");

    public static List<String> lore(ItemStack s) {
        List<String> out = new ArrayList<>();
        LoreComponent lc = s.get(DataComponentTypes.LORE);
        if (lc != null) {
            for (Text line : lc.lines()) out.add(Parse.clean(line.getString()));
        }
        return out;
    }

    public static Lot lot(ItemStack s, int slot, Pattern pricePat) {
        Lot l = new Lot();
        l.slot = slot;
        l.id = Registries.ITEM.getId(s.getItem()).toString();
        l.name = Parse.clean(s.getName().getString());
        l.count = s.getCount();
        readEnch(s.get(DataComponentTypes.ENCHANTMENTS), l);
        readEnch(s.get(DataComponentTypes.STORED_ENCHANTMENTS), l);
        for (String t : lore(s)) {
            if (pricePat != null && l.price < 0) {
                Matcher m = pricePat.matcher(t);
                if (m.find()) l.price = Parse.price(m.group(1));
            }
            if (l.xd < 0) {
                Matcher x = XD.matcher(t);
                if (x.find()) {
                    try {
                        l.xd = (int) Double.parseDouble(x.group(1).replace(',', '.'));
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return l;
    }

    private static void readEnch(ItemEnchantmentsComponent c, Lot l) {
        if (c == null) return;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : c.getEnchantmentEntries()) {
            int lv = e.getIntValue();
            e.getKey().getKey().ifPresent(k -> l.ench.put(k.getValue().getPath(), lv));
        }
    }
}
