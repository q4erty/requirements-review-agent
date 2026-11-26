package kz.reqvalidator;

import java.util.List;

public final class Models {
    private Models() {
    }

    // ---- ответ модели: нарезка ----
    public record ExtractedReq(String docId, String text, String quote) {
    }

    public record ExtractionResult(List<ExtractedReq> requirements) {
    }

    // ---- требование в отчёте ----
    public record Requirement(String id, String docId, String text, String quote, boolean quoteVerified) {
    }

    // ---- ответ модели: проверка требований ----
    public record Violation(String criterion, String severity, String quote, String explanation, String suggestion) {
    }

    public record RequirementReview(String reqId, List<Violation> violations) {
    }

    public record ReviewBatchResult(List<RequirementReview> reviews) {
    }

    // ---- ответ модели: проверка набора ----
    public record SetFinding(String type, String severity, List<String> reqIds, String quote, String explanation,
                             String suggestion) {
    }

    public record SetResult(List<SetFinding> findings) {
    }

    public static <T> List<T> nz(List<T> list) {
        return list == null ? List.of() : list;
    }
}
