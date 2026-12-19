package com.gridweaver.benchmark;

import com.gridweaver.benchmark.ConcurrencyBenchmarkResult.Mode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class ConcurrencyBenchmarkService {

    private static final int HARD_MAX_TASKS = 50_000;
    private static final int PLATFORM_POOL_SIZE = 200;
    private static final long SIMULATED_IO_WAIT_MILLIS = 10;
    private static final double BYTES_PER_MEGABYTE = 1024.0 * 1024.0;

    private final int maxTasks;

    public ConcurrencyBenchmarkService(
            @Value("${gridweaver.benchmark.max-tasks:50000}") int maxTasks) {
        if (maxTasks < 1 || maxTasks > HARD_MAX_TASKS) {
            throw new IllegalArgumentException(
                    "gridweaver.benchmark.max-tasks must be between 1 and " + HARD_MAX_TASKS);
        }
        this.maxTasks = maxTasks;
    }

    public int getMaxTasks() {
        return maxTasks;
    }

    public synchronized List<ConcurrencyBenchmarkResult> runBenchmark(int tasks) {
        if (tasks < 1 || tasks > maxTasks) {
            throw new IllegalArgumentException("tasks must be between 1 and " + maxTasks);
        }

        return List.of(
                runMode(Mode.VIRTUAL_THREADS, tasks, Executors.newVirtualThreadPerTaskExecutor()),
                runMode(Mode.PLATFORM_THREAD_POOL, tasks, Executors.newFixedThreadPool(PLATFORM_POOL_SIZE)));
    }

    private ConcurrencyBenchmarkResult runMode(Mode mode, int tasks, ExecutorService executor) {
        Runtime runtime = Runtime.getRuntime();
        double heapBefore = usedHeapMb(runtime);
        AtomicInteger activeThreads = new AtomicInteger();
        AtomicInteger peakActiveThreads = new AtomicInteger();
        CountDownLatch completed = new CountDownLatch(tasks);
        long startedAt = System.nanoTime();

        try (executor) {
            for (int i = 0; i < tasks; i++) {
                executor.execute(() -> {
                    int active = activeThreads.incrementAndGet();
                    peakActiveThreads.accumulateAndGet(active, Math::max);
                    try {
                        Thread.sleep(SIMULATED_IO_WAIT_MILLIS);
                    } catch (InterruptedException exception) {
                        Thread.currentThread().interrupt();
                    } finally {
                        activeThreads.decrementAndGet();
                        completed.countDown();
                    }
                });
            }

            if (!completed.await(10, TimeUnit.MINUTES)) {
                throw new IllegalStateException("Benchmark timed out while running " + mode);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Benchmark interrupted while running " + mode, exception);
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        double heapAfter = usedHeapMb(runtime);
        return new ConcurrencyBenchmarkResult(
                mode,
                tasks,
                durationMs,
                heapBefore,
                heapAfter,
                heapAfter - heapBefore,
                peakActiveThreads.get());
    }

    private double usedHeapMb(Runtime runtime) {
        return (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MEGABYTE;
    }
}
