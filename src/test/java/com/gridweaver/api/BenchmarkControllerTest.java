package com.gridweaver.api;

import com.gridweaver.benchmark.ConcurrencyBenchmarkService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class BenchmarkControllerTest {

    @Test
    void returnsBothModesAndComparisonSummary() {
        BenchmarkController controller = new BenchmarkController(new ConcurrencyBenchmarkService(2));

        var response = controller.runBenchmark(2);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        BenchmarkController.BenchmarkResponse body =
                (BenchmarkController.BenchmarkResponse) response.getBody();
        assertEquals(2, body.results().size());
        assertNotNull(body.summary());
    }

    @Test
    void rejectsTaskCountsAboveConfiguredSafeCap() {
        BenchmarkController controller = new BenchmarkController(new ConcurrencyBenchmarkService(2));

        var response = controller.runBenchmark(3);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }
}
