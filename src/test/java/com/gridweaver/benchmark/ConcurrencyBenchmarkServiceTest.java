package com.gridweaver.benchmark;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyBenchmarkServiceTest {

    @Test
    void runsBothModesForRequestedTaskCount() {
        ConcurrencyBenchmarkService service = new ConcurrencyBenchmarkService(20);

        List<ConcurrencyBenchmarkResult> results = service.runBenchmark(4);

        assertEquals(2, results.size());
        assertEquals(ConcurrencyBenchmarkResult.Mode.VIRTUAL_THREADS, results.get(0).mode());
        assertEquals(ConcurrencyBenchmarkResult.Mode.PLATFORM_THREAD_POOL, results.get(1).mode());
        assertTrue(results.stream().allMatch(result -> result.concurrentTasks() == 4));
        assertTrue(results.stream().allMatch(result -> result.peakActiveThreads() > 0));
    }

    @Test
    void rejectsTaskCountsAboveConfiguredSafeCap() {
        ConcurrencyBenchmarkService service = new ConcurrencyBenchmarkService(20);

        assertThrows(IllegalArgumentException.class, () -> service.runBenchmark(21));
    }

    @Test
    void rejectsConfiguredCapAboveHardLimit() {
        assertThrows(IllegalArgumentException.class, () -> new ConcurrencyBenchmarkService(50_001));
    }
}
