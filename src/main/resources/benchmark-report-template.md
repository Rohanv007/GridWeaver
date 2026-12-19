# Mid-Project Review: Concurrency Benchmark

Run `POST /api/benchmark/run?tasks=50000` in the target environment and record the response below.
Use the same JVM options, host, and task count when comparing runs.
The request is capped by `gridweaver.benchmark.max-tasks` (at most 50,000).

## Results

| Mode | Tasks | Duration (ms) | Heap before (MB) | Heap after (MB) | Heap delta (MB) | Peak active threads |
|---|---:|---:|---:|---:|---:|---:|
| Virtual threads |  |  |  |  |  |  |
| Platform pool (200) |  |  |  |  |  |  |

## Review summary

- Speedup ratio (platform duration / virtual duration): ___
- Heap savings (platform heap delta - virtual heap delta, MB): ___
- Environment / JVM flags: ___
- Audit conclusion and follow-up actions: ___

The measurements are workload-specific indicators, not a substitute for production load testing.
