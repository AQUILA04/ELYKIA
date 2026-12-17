package com.optimize.elykia.ai.infrastructure.llm;

/**
 * Cumule les tokens de tous les appels LLM d'une même demande (classification, SQL, réponse),
 * sur le thread qui la traite.
 */
public final class AiUsageTracker {

    private static final ThreadLocal<int[]> TOTALS = new ThreadLocal<>();

    private AiUsageTracker() {
    }

    public static void start() {
        TOTALS.set(new int[2]);
    }

    public static void add(Integer promptTokens, Integer completionTokens) {
        int[] totals = TOTALS.get();
        if (totals != null) {
            totals[0] += promptTokens != null ? promptTokens : 0;
            totals[1] += completionTokens != null ? completionTokens : 0;
        }
    }

    public static int promptTokens() {
        int[] totals = TOTALS.get();
        return totals != null ? totals[0] : 0;
    }

    public static int completionTokens() {
        int[] totals = TOTALS.get();
        return totals != null ? totals[1] : 0;
    }

    public static void clear() {
        TOTALS.remove();
    }
}
