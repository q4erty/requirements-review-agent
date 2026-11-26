package kz.reqvalidator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Настройки из переменных окружения; если есть файл .env в текущей папке, он дополняет окружение. */
public record Config(String apiKey, String model) {

    public static Config load() throws IOException {
        Map<String, String> env = new HashMap<>(System.getenv());
        Path dotenv = Path.of(".env");
        if (Files.exists(dotenv)) {
            for (String line : Files.readAllLines(dotenv)) {
                String l = line.strip();
                if (l.isEmpty() || l.startsWith("#") || !l.contains("=")) {
                    continue;
                }
                int i = l.indexOf('=');
                String k = l.substring(0, i).strip();
                String v = l.substring(i + 1).strip();
                if (v.length() >= 2
                        && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
                    v = v.substring(1, v.length() - 1);
                }
                if (!v.isEmpty()) {
                    env.putIfAbsent(k, v);
                }
            }
        }
        String key = env.get("GEMINI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalStateException(
                    "Не задан GEMINI_API_KEY. Скопируйте .env.example в .env и впишите ключ.");
        }
        return new Config(key, env.getOrDefault("GEMINI_MODEL", "gemini-3.8-flash"));
    }
}
