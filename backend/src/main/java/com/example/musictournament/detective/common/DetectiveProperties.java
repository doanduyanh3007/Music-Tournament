package com.example.musictournament.detective.common;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "detective")
public class DetectiveProperties {

    private Security security = new Security();
    private Sealed sealed = new Sealed();
    private Seed seed = new Seed();
    private Ai ai = new Ai();

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public Sealed getSealed() {
        return sealed;
    }

    public void setSealed(Sealed sealed) {
        this.sealed = sealed;
    }

    public Seed getSeed() {
        return seed;
    }

    public void setSeed(Seed seed) {
        this.seed = seed;
    }

    public Ai getAi() {
        return ai;
    }

    public void setAi(Ai ai) {
        this.ai = ai;
    }

    public static class Security {
        private String jwtSecret = "ckat-detective-dev-jwt-secret-change-in-prod-32chars";
        private long tokenTtlSeconds = 43200;
        private String internalAiKey = "ckat-internal-ai-dev-key";

        public String getJwtSecret() {
            return jwtSecret;
        }

        public void setJwtSecret(String jwtSecret) {
            this.jwtSecret = jwtSecret;
        }

        public long getTokenTtlSeconds() {
            return tokenTtlSeconds;
        }

        public void setTokenTtlSeconds(long tokenTtlSeconds) {
            this.tokenTtlSeconds = tokenTtlSeconds;
        }

        public String getInternalAiKey() {
            return internalAiKey;
        }

        public void setInternalAiKey(String internalAiKey) {
            this.internalAiKey = internalAiKey;
        }
    }

    public static class Sealed {
        private String masterKey = "ckat-sealed-dev-master-key-32bytes";
        private boolean blindMode = true;
        private String schema = "detective_sealed";

        public String getMasterKey() {
            return masterKey;
        }

        public void setMasterKey(String masterKey) {
            this.masterKey = masterKey;
        }

        public boolean isBlindMode() {
            return blindMode;
        }

        public void setBlindMode(boolean blindMode) {
            this.blindMode = blindMode;
        }

        public String getSchema() {
            return schema;
        }

        public void setSchema(String schema) {
            this.schema = schema;
        }
    }

    public static class Seed {
        private boolean enabled = true;
        private String adminPassword;
        private String reviewerPassword;
        private String custodianPassword;
        private String playerPassword;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getAdminPassword() {
            return adminPassword;
        }

        public void setAdminPassword(String adminPassword) {
            this.adminPassword = adminPassword;
        }

        public String getReviewerPassword() {
            return reviewerPassword;
        }

        public void setReviewerPassword(String reviewerPassword) {
            this.reviewerPassword = reviewerPassword;
        }

        public String getCustodianPassword() {
            return custodianPassword;
        }

        public void setCustodianPassword(String custodianPassword) {
            this.custodianPassword = custodianPassword;
        }

        public String getPlayerPassword() {
            return playerPassword;
        }

        public void setPlayerPassword(String playerPassword) {
            this.playerPassword = playerPassword;
        }
    }

    public static class Ai {
        private String provider = "auto";
        private String baseUrl = "https://api.openai.com/v1";
        private String apiKey = "";
        private String model = "gpt-4o-mini";
        private int timeoutSeconds = 60;
        private int maxRetries = 2;

        public String getProvider() { return provider; }
        public void setProvider(String provider) { this.provider = provider; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
        public int getMaxRetries() { return maxRetries; }
        public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    }
}
