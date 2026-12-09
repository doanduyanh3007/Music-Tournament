package com.example.musictournament.detective.ai;

import com.example.musictournament.detective.common.DetectiveProperties;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

@Service
@Primary
public class RoutingLlmClient implements LlmClient {

    private final DetectiveProperties properties;
    private final OpenAiCompatibleLlmClient openAiClient;
    private final TemplateBlueprintLlmClient blueprintClient;

    public RoutingLlmClient(
            DetectiveProperties properties,
            OpenAiCompatibleLlmClient openAiClient,
            TemplateBlueprintLlmClient blueprintClient
    ) {
        this.properties = properties;
        this.openAiClient = openAiClient;
        this.blueprintClient = blueprintClient;
    }

    @Override
    public String generateStructuredJson(String stageName, String systemPrompt, String userPrompt, String contextJson) {
        String provider = properties.getAi().getProvider() != null
                ? properties.getAi().getProvider().trim().toLowerCase()
                : "auto";
        boolean hasKey = isExternalConfigured();

        if ("openai".equals(provider) || ("auto".equals(provider) && hasKey)) {
            return openAiClient.callChatCompletion(systemPrompt, userPrompt);
        }
        return blueprintClient.synthesizeStageJson(stageName, contextJson);
    }

    @Override
    public String getProviderMode() {
        String provider = properties.getAi().getProvider() != null
                ? properties.getAi().getProvider().trim().toLowerCase()
                : "auto";
        if ("openai".equals(provider) || ("auto".equals(provider) && isExternalConfigured())) {
            return "OPENAI_COMPATIBLE";
        }
        return "LOCAL_BLUEPRINT";
    }

    @Override
    public String getModelName() {
        return isExternalConfigured() ? properties.getAi().getModel() : "template-blueprint-v1";
    }

    @Override
    public boolean isExternalConfigured() {
        String key = properties.getAi().getApiKey();
        return key != null && !key.isBlank();
    }
}
