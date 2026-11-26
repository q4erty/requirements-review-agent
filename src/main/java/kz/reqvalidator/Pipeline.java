package kz.reqvalidator;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import kz.reqvalidator.Models.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Четыре шага: нарезка, проверка каждого требования, проверка набора, сборка данных для отчёта. */
public final class Pipeline {
    private static final int BATCH_SIZE = 8;

    private final GeminiClient client;
    private final String docText;
    private final QuoteVerifier verifier;

    public Pipeline(GeminiClient client, String docText) {
        this.client = client;
        this.docText = docText;
        this.verifier = new QuoteVerifier(docText);
    }

    public ReportWriter.Data run(String docName, String model, String agentVersion)
            throws IOException, InterruptedException {

        // 1. Нарезка
        System.out.println("[1/3] Выделяю требования...");
        ExtractionResult extraction = Json.parse(
                client.generateJson(Prompts.EXTRACT, "Документ:\n\n" + docText), ExtractionResult.class);
        List<Requirement> reqs = new ArrayList<>();
        int n = 1;
        for (ExtractedReq e : Models.nz(extraction.requirements())) {
            String id = String.format("REQ-%03d", n++);
            reqs.add(new Requirement(id, e.docId() == null ? "" : e.docId(), e.text(), e.quote(),
                    verifier.verify(e.quote())));
        }
        System.out.println("      найдено требований: " + reqs.size());
        if (reqs.isEmpty()) {
            throw new IllegalStateException("Модель не выделила ни одного требования. Проверьте документ и модель.");
        }

        // 2. Проверка каждого требования (пачками)
        System.out.println("[2/3] Проверяю требования по критериям качества...");
        Map<String, List<Violation>> reviews = new LinkedHashMap<>();
        int dropped = 0;
        for (int from = 0; from < reqs.size(); from += BATCH_SIZE) {
            List<Requirement> batch = reqs.subList(from, Math.min(from + BATCH_SIZE, reqs.size()));
            System.out.printf("      пачка %d-%d из %d%n", from + 1, from + batch.size(), reqs.size());
            ReviewBatchResult result = Json.parse(
                    client.generateJson(Prompts.REVIEW, buildUserMessage(batch)), ReviewBatchResult.class);
            for (RequirementReview review : Models.nz(result.reviews())) {
                if (review.reqId() == null) {
                    continue;
                }
                List<Violation> kept = reviews.computeIfAbsent(review.reqId(), k -> new ArrayList<>());
                for (Violation v : Models.nz(review.violations())) {
                    if (verifier.verify(v.quote())) {
                        kept.add(v);
                    } else {
                        dropped++;
                    }
                }
            }
        }
        List<String> unreviewed = new ArrayList<>();
        for (Requirement r : reqs) {
            if (!reviews.containsKey(r.id())) {
                unreviewed.add(r.id());
            }
        }

        // 3. Проверка набора
        System.out.println("[3/3] Проверяю набор требований целиком...");
        SetResult setResult = Json.parse(
                client.generateJson(Prompts.SET, buildUserMessage(reqs)), SetResult.class);
        List<SetFinding> setFindings = new ArrayList<>();
        for (SetFinding f : Models.nz(setResult.findings())) {
            boolean gapWithoutQuote = "gap".equals(f.type()) && (f.quote() == null || f.quote().isBlank());
            if (gapWithoutQuote || verifier.verify(f.quote())) {
                setFindings.add(f);
            } else {
                dropped++;
            }
        }

        return new ReportWriter.Data(docName, model, agentVersion, reqs, reviews, setFindings, dropped, unreviewed);
    }

    private String buildUserMessage(List<Requirement> reqs) throws IOException {
        ArrayNode arr = Json.MAPPER.createArrayNode();
        for (Requirement r : reqs) {
            ObjectNode o = arr.addObject();
            o.put("id", r.id());
            o.put("docId", r.docId());
            o.put("text", r.text());
            o.put("quote", r.quote());
        }
        return "Документ целиком:\n\n" + docText
                + "\n\n=====\nТребования (JSON):\n" + Json.MAPPER.writeValueAsString(arr);
    }
}
