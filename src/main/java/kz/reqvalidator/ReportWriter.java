package kz.reqvalidator;

import kz.reqvalidator.Models.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ReportWriter {
    private ReportWriter() {
    }

    public record Data(String docName, String model, String agentVersion,
                       List<Requirement> reqs, Map<String, List<Violation>> reviews,
                       List<SetFinding> setFindings, int dropped, List<String> unreviewed) {
    }

    public static String render(Data d) {
        StringBuilder sb = new StringBuilder();

        sb.append("# Отчёт о проверке требований\n\n");

        sb.append("## 1. Паспорт прогона\n\n");
        sb.append("| Параметр | Значение |\n|---|---|\n");
        sb.append("| Документ | ").append(cell(d.docName())).append(" |\n");
        sb.append("| Дата | ").append(LocalDate.now()).append(" |\n");
        sb.append("| Модель | ").append(cell(d.model())).append(" |\n");
        sb.append("| Версия агента | ").append(cell(d.agentVersion())).append(" |\n\n");

        sb.append("## 2. Как агент нарезал требования\n\n");
        sb.append("| ID в отчёте | ID в документе | Краткая формулировка | Цитата |\n|---|---|---|---|\n");
        for (Requirement r : d.reqs()) {
            sb.append("| ").append(r.id())
                    .append(" | ").append(r.docId().isBlank() ? "—" : cell(r.docId()))
                    .append(" | ").append(cell(r.text()))
                    .append(" | ").append(cell(r.quote()))
                    .append(r.quoteVerified() ? "" : " ⚠ цитата не найдена в документе")
                    .append(" |\n");
        }
        sb.append('\n');

        sb.append("## 3. Проверка каждого требования\n\n");
        int violationCount = 0;
        int criticalCount = 0;
        List<String> critical = new ArrayList<>();
        for (Requirement r : d.reqs()) {
            sb.append("### ").append(r.id());
            if (!r.docId().isBlank()) {
                sb.append(" (").append(r.docId()).append(')');
            }
            sb.append("\n\n> ").append(oneLine(r.quote())).append("\n\n");
            List<Violation> vs = d.reviews().get(r.id());
            if (vs == null) {
                sb.append("Модель не вернула результат проверки для этого требования.\n\n");
                continue;
            }
            if (vs.isEmpty()) {
                sb.append("Нарушений не найдено.\n\n");
                continue;
            }
            for (Violation v : vs) {
                violationCount++;
                if ("critical".equals(v.severity())) {
                    criticalCount++;
                    critical.add(r.id() + ": " + v.criterion() + ". " + oneLine(v.explanation()));
                }
                sb.append("- **").append(sev(v.severity())).append(" / ").append(nz(v.criterion())).append("**\n");
                sb.append("  - Место в документе: «").append(oneLine(v.quote())).append("»\n");
                sb.append("  - Проблема: ").append(oneLine(v.explanation())).append('\n');
                sb.append("  - Как исправить: ").append(oneLine(v.suggestion())).append('\n');
            }
            sb.append('\n');
        }

        sb.append("## 4. Проверка всего набора требований\n\n");
        if (d.setFindings().isEmpty()) {
            sb.append("Системных дефектов набора не найдено.\n\n");
        }
        int idx = 1;
        for (SetFinding f : d.setFindings()) {
            violationCount++;
            if ("critical".equals(f.severity())) {
                criticalCount++;
                critical.add("Набор / " + typeLabel(f.type()) + ". " + oneLine(f.explanation()));
            }
            sb.append(idx++).append(". **").append(sev(f.severity())).append(" / ").append(typeLabel(f.type()))
                    .append("**");
            if (!Models.nz(f.reqIds()).isEmpty()) {
                sb.append(" (").append(String.join(", ", f.reqIds())).append(')');
            }
            sb.append('\n');
            if (f.quote() != null && !f.quote().isBlank()) {
                sb.append("   - Место в документе: «").append(oneLine(f.quote())).append("»\n");
            }
            sb.append("   - Проблема: ").append(oneLine(f.explanation())).append('\n');
            sb.append("   - Как исправить: ").append(oneLine(f.suggestion())).append("\n\n");
        }

        sb.append("## 5. Сводка\n\n");
        sb.append("- Требований выделено: ").append(d.reqs().size()).append('\n');
        sb.append("- Нарушений найдено: ").append(violationCount).append('\n');
        sb.append("- Из них критичных: ").append(criticalCount).append('\n');
        sb.append("- Отброшено замечаний с непроверяемой цитатой: ").append(d.dropped()).append('\n');
        if (!d.unreviewed().isEmpty()) {
            sb.append("- Не проверено моделью: ").append(String.join(", ", d.unreviewed())).append('\n');
        }
        sb.append("\nКритичные дефекты:\n\n");
        if (critical.isEmpty()) {
            sb.append("- нет\n");
        }
        for (String c : critical) {
            sb.append("- ").append(c).append('\n');
        }
        sb.append('\n');

        sb.append("## 6. Итог\n\n");
        if (criticalCount == 0) {
            sb.append("Критичных дефектов нет: по документу можно начинать разработку и тестирование. ")
                    .append("Исправления major и minor стоит внести в первую очередь параллельно с началом работ.\n");
        } else {
            sb.append("Начинать разработку и тестирование по документу в текущем виде не рекомендуется: ")
                    .append("найдено критичных дефектов: ").append(criticalCount)
                    .append(". В первую очередь исправить:\n\n");
            int limit = Math.min(5, critical.size());
            for (int i = 0; i < limit; i++) {
                sb.append(i + 1).append(". ").append(critical.get(i)).append('\n');
            }
        }
        return sb.toString();
    }

    private static String sev(String s) {
        if (s == null) {
            return "Не указано";
        }
        return switch (s) {
            case "critical" -> "Критично";
            case "major" -> "Существенно";
            case "minor" -> "Незначительно";
            default -> s;
        };
    }

    private static String typeLabel(String t) {
        if (t == null) {
            return "Прочее";
        }
        return switch (t) {
            case "contradiction" -> "Противоречие";
            case "gap" -> "Пропуск";
            case "duplicate" -> "Дублирование";
            case "terminology" -> "Терминология";
            default -> "Прочее";
        };
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String oneLine(String s) {
        return nz(s).replaceAll("\\s+", " ").strip();
    }

    private static String cell(String s) {
        return oneLine(s).replace("|", "\\|");
    }
}
