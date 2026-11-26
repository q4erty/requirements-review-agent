package kz.reqvalidator;

/** Проверяет, что цитата модели действительно есть в исходном документе (с нормализацией пробелов и кавычек). */
public final class QuoteVerifier {
    private final String haystack;

    public QuoteVerifier(String documentText) {
        this.haystack = normalize(documentText);
    }

    public boolean verify(String quote) {
        String q = normalize(quote);
        return !q.isEmpty() && haystack.contains(q);
    }

    static String normalize(String s) {
        if (s == null) {
            return "";
        }
        return s.toLowerCase()
                .replaceAll("[«»\"“”„'`*_#|]", "")
                .replaceAll("[\\s\\u00a0]+", " ")
                .strip();
    }
}
