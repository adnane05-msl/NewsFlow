package com.newsflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Cors cors = new Cors();
    private final Jwt jwt = new Jwt();
    private final Comments comments = new Comments();
    private final RateLimit rateLimit = new RateLimit();
    private final Cache cache = new Cache();

    public Cors getCors() {
        return cors;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public Comments getComments() {
        return comments;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Cache getCache() {
        return cache;
    }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173"));

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Jwt {
        private String secret;
        private long expirationMs = 86_400_000L;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public long getExpirationMs() {
            return expirationMs;
        }

        public void setExpirationMs(long expirationMs) {
            this.expirationMs = expirationMs;
        }
    }

    public static class Comments {
        private boolean requireApproval = true;

        public boolean isRequireApproval() {
            return requireApproval;
        }

        public void setRequireApproval(boolean requireApproval) {
            this.requireApproval = requireApproval;
        }
    }

    public static class RateLimit {
        private int loginMaxRequests = 10;
        private int commentMaxRequests = 10;
        private int windowSeconds = 60;

        public int getLoginMaxRequests() {
            return loginMaxRequests;
        }

        public void setLoginMaxRequests(int loginMaxRequests) {
            this.loginMaxRequests = loginMaxRequests;
        }

        public int getCommentMaxRequests() {
            return commentMaxRequests;
        }

        public void setCommentMaxRequests(int commentMaxRequests) {
            this.commentMaxRequests = commentMaxRequests;
        }

        public int getWindowSeconds() {
            return windowSeconds;
        }

        public void setWindowSeconds(int windowSeconds) {
            this.windowSeconds = windowSeconds;
        }
    }

    public static class Cache {
        private boolean readEnabled = true;
        private long ttlArticle = 600;
        private long ttlHomepage = 60;
        private long ttlCategory = 120;
        private long ttlRelated = 300;

        public boolean isReadEnabled() {
            return readEnabled;
        }

        public void setReadEnabled(boolean readEnabled) {
            this.readEnabled = readEnabled;
        }

        public long getTtlArticle() {
            return ttlArticle;
        }

        public void setTtlArticle(long ttlArticle) {
            this.ttlArticle = ttlArticle;
        }

        public long getTtlHomepage() {
            return ttlHomepage;
        }

        public void setTtlHomepage(long ttlHomepage) {
            this.ttlHomepage = ttlHomepage;
        }

        public long getTtlCategory() {
            return ttlCategory;
        }

        public void setTtlCategory(long ttlCategory) {
            this.ttlCategory = ttlCategory;
        }

        public long getTtlRelated() {
            return ttlRelated;
        }

        public void setTtlRelated(long ttlRelated) {
            this.ttlRelated = ttlRelated;
        }
    }
}
