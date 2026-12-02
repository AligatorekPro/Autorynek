package pl.autorynek;

import java.util.Map;
import java.util.TreeMap;

/** Przedmiot z rynku albo z ekwipunku, po sparsowaniu. */
public class Lot {
    public int slot;
    public String id = "";
    public String name = "";
    public int count = 1;
    /** cena calego lota z opisu (-1 gdy brak) */
    public double price = -1;
    /** nazwy enchantow bez przestrzeni nazw, np. mending, sharpness */
    public Map<String, Integer> ench = new TreeMap<>();
    /** dodatkowe obrazenia w % z opisu (-1 gdy brak) */
    public int xd = -1;

    public double unit() {
        return count <= 0 ? price : price / count;
    }

    /** Klucz do kosztow zakupu: ten sam przedmiot z tymi samymi enchantami. */
    public String key() {
        return id + "|" + ench + (xd >= 0 ? "|xd" + xd : "");
    }

    public String describe() {
        StringBuilder sb = new StringBuilder(name.isEmpty() ? id : name);
        if (!ench.isEmpty()) sb.append(" [").append(ench.toString().replaceAll("[{}]", "")).append("]");
        if (xd >= 0) sb.append(" (dodatkowe obrazenia ").append(xd).append("%)");
        return sb.toString();
    }
}
