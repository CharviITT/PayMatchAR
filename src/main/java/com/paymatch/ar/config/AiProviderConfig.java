package com.paymatch.ar.config;

import com.paymatch.ar.service.ai.GeminiAdapter;
import com.paymatch.ar.service.ai.GroqAdapter;
import com.paymatch.ar.service.ai.IAIService;
import com.paymatch.ar.service.ai.RuleBasedFallbackAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Selects the active {@link IAIService} adapter based on configuration.
 */
@Configuration
public class AiProviderConfig {

    @Bean
    @Primary
    public IAIService activeAiService(
            @Value("${paymatch.ai.provider:gemini}") String provider,
            GeminiAdapter geminiAdapter,
            GroqAdapter groqAdapter,
            RuleBasedFallbackAdapter fallbackAdapter) {
        return switch (provider.trim().toLowerCase()) {
            case "groq" -> groqAdapter;
            case "fallback" -> fallbackAdapter;
            default -> geminiAdapter;
        };
    }
}
