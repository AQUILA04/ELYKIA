package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiIntent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
public class AiMetricsService {

    private final MeterRegistry meterRegistry;

    public void recordIntent(AiIntent intent) {
        Counter.builder("ai.intent.distribution")
                .tag("intent", intent.name())
                .register(meterRegistry)
                .increment();
    }

    public Timer.Sample startSqlTimer() {
        return Timer.start(meterRegistry);
    }

    public void recordSqlLatency(Timer.Sample sample, boolean success) {
        sample.stop(Timer.builder("ai.sql.latency")
                .tag("success", String.valueOf(success))
                .register(meterRegistry));
    }

    public void recordHelpSourcesHit(int sourcesCount) {
        if (sourcesCount <= 0) {
            return;
        }
        Counter.builder("ai.help.sources_hit")
                .register(meterRegistry)
                .increment(sourcesCount);
    }

    public void recordQueryStatus(String status) {
        Counter.builder("ai.query.status")
                .tag("status", status)
                .register(meterRegistry)
                .increment();
    }

    public void recordTokenUsage(String provider, String model, int promptTokens, int completionTokens) {
        String p = provider != null ? provider : "unknown";
        String m = model != null ? model : "unknown";
        if (promptTokens > 0) {
            Counter.builder("ai.tokens.prompt")
                    .tag("provider", p)
                    .tag("model", m)
                    .register(meterRegistry)
                    .increment(promptTokens);
        }
        if (completionTokens > 0) {
            Counter.builder("ai.tokens.completion")
                    .tag("provider", p)
                    .tag("model", m)
                    .register(meterRegistry)
                    .increment(completionTokens);
        }
    }
}
