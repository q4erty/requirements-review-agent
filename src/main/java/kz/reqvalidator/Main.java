package kz.reqvalidator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        if (args.length != 2) {
            System.err.println("Использование: java -jar req-validator.jar <требования.pdf|md|txt> <отчёт.md>");
            System.exit(2);
        }
        try {
            Config config = Config.load();
            Path in = Path.of(args[0]);
            Path out = Path.of(args[1]);

            String text = DocumentReader.read(in);
            if (text.isBlank()) {
                throw new IllegalStateException("Документ пуст или текст не извлёкся (скан без текстового слоя?).");
            }
            System.out.printf("Документ: %s (%d символов), модель: %s%n",
                    in.getFileName(), text.length(), config.model());

            Pipeline pipeline = new Pipeline(new GeminiClient(config), text);
            ReportWriter.Data data = pipeline.run(in.getFileName().toString(), config.model(), agentVersion());

            if (out.getParent() != null) {
                Files.createDirectories(out.getParent());
            }
            Files.writeString(out, ReportWriter.render(data), StandardCharsets.UTF_8);
            System.out.println("Готово. Отчёт: " + out.toAbsolutePath());
        } catch (Exception e) {
            System.err.println("Ошибка: " + e.getMessage());
            System.exit(1);
        }
    }

    /** Короткий хэш коммита для паспорта прогона; если git недоступен, "unknown". */
    private static String agentVersion() {
        try {
            Process p = new ProcessBuilder("git", "rev-parse", "--short", "HEAD")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() != 0 || out.isEmpty()) {
                return "unknown";
            }
            return out;
        } catch (IOException | InterruptedException e) {
            return "unknown";
        }
    }
}
