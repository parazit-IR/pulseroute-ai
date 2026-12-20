package com.pulseroute.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "pulseroute")
public class PulseRouteProperties {

    private String profile = "DEMO";
    private boolean allowExternalNetwork = false;
    private List<String> outboundAllowlist = new ArrayList<>(
            List.of("127.0.0.1", "localhost", "postgres", "redis", "ai-service", "backend", "ollama")
    );
    private String aiServiceUrl = "http://127.0.0.1:8000";
    private Simulation simulation = new Simulation();
    private Providers providers = new Providers();
    private Security security = new Security();
    private PolicyProperties policy = new PolicyProperties();

    public String getProfile() {
        return profile;
    }

    public void setProfile(String profile) {
        this.profile = profile;
    }

    public boolean isAllowExternalNetwork() {
        return allowExternalNetwork;
    }

    public void setAllowExternalNetwork(boolean allowExternalNetwork) {
        this.allowExternalNetwork = allowExternalNetwork;
    }

    public List<String> getOutboundAllowlist() {
        return outboundAllowlist;
    }

    public void setOutboundAllowlist(List<String> outboundAllowlist) {
        this.outboundAllowlist = outboundAllowlist;
    }

    public String getAiServiceUrl() {
        return aiServiceUrl;
    }

    public void setAiServiceUrl(String aiServiceUrl) {
        this.aiServiceUrl = aiServiceUrl;
    }

    public Simulation getSimulation() {
        return simulation;
    }

    public void setSimulation(Simulation simulation) {
        this.simulation = simulation;
    }

    public Providers getProviders() {
        return providers;
    }

    public void setProviders(Providers providers) {
        this.providers = providers;
    }

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public PolicyProperties getPolicy() {
        return policy;
    }

    public void setPolicy(PolicyProperties policy) {
        this.policy = policy;
    }

    public static class PolicyProperties {
        private boolean demoEmbargoActive = true;
        private boolean failClosed = true;

        public boolean isDemoEmbargoActive() {
            return demoEmbargoActive;
        }

        public void setDemoEmbargoActive(boolean demoEmbargoActive) {
            this.demoEmbargoActive = demoEmbargoActive;
        }

        public boolean isFailClosed() {
            return failClosed;
        }

        public void setFailClosed(boolean failClosed) {
            this.failClosed = failClosed;
        }
    }

    public static class Simulation {
        private int seed = 42;
        private String demoProfile = "default";

        public int getSeed() {
            return seed;
        }

        public void setSeed(int seed) {
            this.seed = seed;
        }

        public String getDemoProfile() {
            return demoProfile;
        }

        public void setDemoProfile(String demoProfile) {
            this.demoProfile = demoProfile;
        }
    }

    public static class Providers {
        private String data = "synthetic";
        private String forecast = "lightgbm";
        private String anomaly = "isolation-forest";
        private String optimization = "ortools";
        private String llm = "mock";
        private String llmModel = "qwen2.5:7b";
        private String embedding = "local";
        private String vectorStore = "pgvector";
        private String event = "in-memory";
        private String notification = "in-app";
        private String map = "offline";
        private String routing = "synthetic";
        private String clock = "simulated";

        public String getData() {
            return data;
        }

        public void setData(String data) {
            this.data = data;
        }

        public String getForecast() {
            return forecast;
        }

        public void setForecast(String forecast) {
            this.forecast = forecast;
        }

        public String getAnomaly() {
            return anomaly;
        }

        public void setAnomaly(String anomaly) {
            this.anomaly = anomaly;
        }

        public String getOptimization() {
            return optimization;
        }

        public void setOptimization(String optimization) {
            this.optimization = optimization;
        }

        public String getLlm() {
            return llm;
        }

        public void setLlm(String llm) {
            this.llm = llm;
        }

        public String getLlmModel() {
            return llmModel;
        }

        public void setLlmModel(String llmModel) {
            this.llmModel = llmModel;
        }

        public String getEmbedding() {
            return embedding;
        }

        public void setEmbedding(String embedding) {
            this.embedding = embedding;
        }

        public String getVectorStore() {
            return vectorStore;
        }

        public void setVectorStore(String vectorStore) {
            this.vectorStore = vectorStore;
        }

        public String getEvent() {
            return event;
        }

        public void setEvent(String event) {
            this.event = event;
        }

        public String getNotification() {
            return notification;
        }

        public void setNotification(String notification) {
            this.notification = notification;
        }

        public String getMap() {
            return map;
        }

        public void setMap(String map) {
            this.map = map;
        }

        public String getRouting() {
            return routing;
        }

        public void setRouting(String routing) {
            this.routing = routing;
        }

        public String getClock() {
            return clock;
        }

        public void setClock(String clock) {
            this.clock = clock;
        }
    }

    public static class Security {
        private String jwtSecret = "pulseroute-local-sovereign-demo-jwt-signing-key-2026-min-256-bits";
        private long jwtExpirationSeconds = 28800L;
        private List<String> corsAllowedOrigins = new ArrayList<>(
                List.of("http://localhost:3000", "http://127.0.0.1:3000", "http://localhost:5173", "http://127.0.0.1:5173")
        );
        private int rateLimitPerMinute = 1500;

        public String getJwtSecret() {
            return jwtSecret;
        }

        public void setJwtSecret(String jwtSecret) {
            this.jwtSecret = jwtSecret;
        }

        public long getJwtExpirationSeconds() {
            return jwtExpirationSeconds;
        }

        public void setJwtExpirationSeconds(long jwtExpirationSeconds) {
            this.jwtExpirationSeconds = jwtExpirationSeconds;
        }

        public List<String> getCorsAllowedOrigins() {
            return corsAllowedOrigins;
        }

        public void setCorsAllowedOrigins(List<String> corsAllowedOrigins) {
            this.corsAllowedOrigins = corsAllowedOrigins;
        }

        public int getRateLimitPerMinute() {
            return rateLimitPerMinute;
        }

        public void setRateLimitPerMinute(int rateLimitPerMinute) {
            this.rateLimitPerMinute = rateLimitPerMinute;
        }
    }
}
