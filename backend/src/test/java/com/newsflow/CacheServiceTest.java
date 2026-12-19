package com.newsflow;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newsflow.cache.*;
import com.newsflow.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CacheServiceTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final MetricsService metrics = new MetricsService();
    private final CacheService cache = new CacheService(redis, new ObjectMapper(), metrics, new AppProperties(), "test:");
    private final TypeReference<String> type = new TypeReference<>() {};

    @Test
    void unavailableRedisFallsBackWithoutMaskingSourceErrors() {
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("offline"));
        assertEquals("mongo", cache.read("homepage", 60, type, () -> "mongo"));
        assertEquals(1L, metrics.snapshot().get("cacheMisses"));
        assertThrows(IllegalStateException.class, () -> cache.read("homepage", 60, type,
                () -> { throw new IllegalStateException(); }));
    }

    @Test
    void disabledCacheBypassesRedisAndCounters() {
        cache.setEnabled(false);
        assertEquals("mongo", cache.read("homepage", 60, type, () -> "mongo"));
        verifyNoInteractions(redis);
        assertEquals(0L, metrics.snapshot().get("cacheMisses"));
    }
}
