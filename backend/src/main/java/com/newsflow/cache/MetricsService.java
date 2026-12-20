package com.newsflow.cache;

import com.mongodb.event.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class MetricsService extends OncePerRequestFilter implements MongoClientSettingsBuilderCustomizer {
    final AtomicLong hits = new AtomicLong(), misses = new AtomicLong();
    private final AtomicLong queries = new AtomicLong();
    private final Deque<Double> samples = new ArrayDeque<>();

    // Les opérations MongoTemplate synchrones utilisent le fil de la requête.
    private final ThreadLocal<AtomicLong> demoReads = new ThreadLocal<>();

    public long countReads(Runnable work) {
        AtomicLong count = new AtomicLong();
        demoReads.set(count);
        try {
            work.run();
            return count.get();
        } finally {
            demoReads.remove();
        }
    }

    @Override
    public void customize(com.mongodb.MongoClientSettings.Builder builder) {
        builder.addCommandListener(new CommandListener() {
            @Override
            public void commandStarted(CommandStartedEvent event) {
                switch (event.getCommandName()) {
                    case "find", "aggregate", "count", "distinct", "getMore" -> {
                        queries.incrementAndGet();
                        AtomicLong current = demoReads.get();
                        if (current != null) current.incrementAndGet();
                    }
                }
            }
        });
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            chain.doFilter(req, res);
        } finally {
            if (req.getRequestURI().startsWith("/api/") && !req.getRequestURI().startsWith("/api/admin/")) {
                record(elapsed(start));
            }
        }
    }

    public static double elapsed(long start) {
        return (System.nanoTime() - start) / 1e6;
    }

    private synchronized void record(double ms) {
        if (samples.size() == 1000) samples.removeFirst();
        samples.addLast(ms);
    }

    public synchronized void reset() {
        hits.set(0);
        misses.set(0);
        queries.set(0);
        samples.clear();
    }

    public synchronized Map<String,Object> snapshot() {
        long h = hits.get(), m = misses.get();
        Map<String,Object> out = new LinkedHashMap<>();
        out.put("cacheHits", h);
        out.put("cacheMisses", m);
        out.put("cacheHitRatio", h+m == 0 ? 0 : 100.0*h/(h+m));
        out.put("mongoQueries", queries.get());
        double[] sorted = samples.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        out.put("avg", Arrays.stream(sorted).average().orElse(0));
        for (int p : new int[]{50,95,99}) {
            out.put("p"+p, sorted.length == 0 ? 0 : sorted[(int)Math.ceil(sorted.length*p/100.0)-1]);
        }
        return out;
    }
}
