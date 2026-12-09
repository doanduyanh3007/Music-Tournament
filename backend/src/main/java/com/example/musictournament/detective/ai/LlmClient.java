package com.example.musictournament.detective.ai;

public interface LlmClient {
    String generateStructuredJson(String stageName, String systemPrompt, String userPrompt, String contextJson);
    String getProviderMode();
    String getModelName();
    boolean isExternalConfigured();
}
