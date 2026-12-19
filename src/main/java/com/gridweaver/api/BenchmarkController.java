package com.gridweaver.api;

import com.gridweaver.benchmark.ConcurrencyBenchmarkResult;
import com.gridweaver.benchmark.ConcurrencyBenchmarkResult.Mode;
import com.gridweaver.benchmark.ConcurrencyBenchmarkService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/benchmark")
@CrossOrigin(origins = "*")
public class BenchmarkController {

    private final ConcurrencyBenchmarkService benchmarkService;

    public BenchmarkController(ConcurrencyBenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @PostMapping("/run")
    public ResponseEntity<?> runBenchmark(@RequestParam(defaultValue = "50000") int tasks) {
        if (tasks < 1 || tasks > benchmarkService.getMaxTasks()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new BenchmarkError(
                            "tasks must be between 1 and " + benchmarkService.getMaxTasks()));
        }

        List<ConcurrencyBenchmarkResult> results = benchmarkService.runBenchmark(tasks);
        ConcurrencyBenchmarkResult virtual = resultFor(results, Mode.VIRTUAL_THREADS);
        ConcurrencyBenchmarkResult platform = resultFor(results, Mode.PLATFORM_THREAD_POOL);
        double speedupRatio = virtual.durationMs() == 0
                ? 0
                : (double) platform.durationMs() / virtual.durationMs();
        double memorySavingsMb = platform.heapDeltaMb() - virtual.heapDeltaMb();

        return ResponseEntity.ok(new BenchmarkResponse(
                results,
                new ComparisonSummary(speedupRatio, memorySavingsMb)));
    }

    private ConcurrencyBenchmarkResult resultFor(
            List<ConcurrencyBenchmarkResult> results, Mode mode) {
        return results.stream()
                .filter(result -> result.mode() == mode)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing benchmark result for " + mode));
    }

    public record BenchmarkResponse(
            List<ConcurrencyBenchmarkResult> results,
            ComparisonSummary summary) {
    }

    public record ComparisonSummary(double speedupRatio, double memorySavingsMb) {
    }

    public record BenchmarkError(String error) {
    }
}
