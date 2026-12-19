package com.gridweaver.benchmark;

public record ConcurrencyBenchmarkResult(
        Mode mode,
        int concurrentTasks,
        long durationMs,
        double heapUsedMbBefore,
        double heapUsedMbAfter,
        double heapDeltaMb,
        int peakActiveThreads) {

    public enum Mode {
        VIRTUAL_THREADS,
        PLATFORM_THREAD_POOL
    }
}
