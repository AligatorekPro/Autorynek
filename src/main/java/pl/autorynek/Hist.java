package pl.autorynek;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

/** Historia zdarzen w pliku autorynek_history.tsv (folder gry). */
public final class Hist {
    private Hist() {}

    public static Path dir;

    public static synchronized void log(String event, String details) {
        append("autorynek_history.tsv", LocalDateTime.now().withNano(0) + "\t" + event + "\t" + details.replace('\n', ' '));
    }

    public static synchronized void append(String file, String line) {
        if (dir == null) return;
        try {
            Files.writeString(dir.resolve(file), line + System.lineSeparator(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {
        }
    }
}
