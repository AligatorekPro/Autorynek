package pl.autorynek;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Wczytywanie/zapis config/autorynek.json i stanu kosztow. */
public final class CfgIO {
    private CfgIO() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().create();

    public static Cfg load(Path file) {
        try {
            if (Files.exists(file)) {
                Cfg c = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Cfg.class);
                if (c != null) {
                    if (c.rules == null) c.rules = new java.util.ArrayList<>();
                    return c;
                }
            }
        } catch (Exception e) {
            System.err.println("[AutoRynek] Blad wczytywania configu: " + e);
        }
        Cfg d = Cfg.defaults();
        save(file, d);
        return d;
    }

    public static void save(Path file, Cfg c) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(c), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[AutoRynek] Blad zapisu configu: " + e);
        }
    }

    static class Snap {
        Map<String, double[]> basis;
        List<Book.Tracked> listings;
        Map<String, Double> speed;
    }

    public static void loadBook(Path file, Book b) {
        try {
            if (Files.exists(file)) {
                Snap sn = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Snap.class);
                if (sn != null) {
                    if (sn.basis != null) b.basis = sn.basis;
                    if (sn.listings != null) b.listings = sn.listings;
                    if (sn.speed != null) b.speed = sn.speed;
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void saveBook(Path file, Book b) {
        try {
            Files.createDirectories(file.getParent());
            Snap sn = new Snap();
            sn.basis = b.basis;
            sn.listings = b.listings;
            sn.speed = b.speed;
            Files.writeString(file, GSON.toJson(sn), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
