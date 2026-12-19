package com.newsflow;

import com.newsflow.cache.ViewCounterService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ViewCounterTest {
    @Test
    void utcBoundaryAndUnavailableRedis() {
        var redis = mock(StringRedisTemplate.class);
        var views = new ViewCounterService(redis, null, "test:");
        Instant end = Instant.parse("2026-12-31T23:59:59Z");
        assertEquals("test:trending:2026123123", views.hourlyKey(end));
        assertEquals("test:trending:2027010100", views.hourlyKey(end.plusSeconds(1)));
        when(redis.opsForZSet()).thenThrow(new IllegalStateException("offline"));
        assertTrue(views.scores(end, 0).isEmpty());
    }
}
