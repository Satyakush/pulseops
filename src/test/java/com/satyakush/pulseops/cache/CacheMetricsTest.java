package com.satyakush.pulseops.cache;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CacheMetricsTest {
    @Test
    void recordsInvalidations() {
        CacheMetrics metrics = new CacheMetrics();

        metrics.recordInvalidation();
        metrics.recordInvalidation();

        assertEquals(2, metrics.invalidations());
    }

    @Test void invalidationCountIncreasesByOnePerCall() { CacheMetrics metrics = new CacheMetrics(); metrics.recordInvalidation(); assertEquals(1, metrics.invalidations()); metrics.recordInvalidation(); assertEquals(2, metrics.invalidations()); }
    @Test
    void countsConcurrentInvalidationsWithoutLosingUpdates() throws Exception {
        CacheMetrics metrics = new CacheMetrics();
        var executor = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            var tasks = java.util.stream.IntStream.range(0, 1_000)
                    .<java.util.concurrent.Callable<Void>>mapToObj(index -> () -> {
                        metrics.recordInvalidation();
                        return null;
                    }).toList();
            for (var future : executor.invokeAll(tasks)) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1_000, metrics.invalidations());
    }

}
