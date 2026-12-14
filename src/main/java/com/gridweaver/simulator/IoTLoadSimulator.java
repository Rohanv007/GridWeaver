package com.gridweaver.simulator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gridweaver.model.GridNodeTelemetry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class IoTLoadSimulator {

    private static final Logger log = LoggerFactory.getLogger(IoTLoadSimulator.class);
    private static final int MAX_NODES = 10_000;

    private final ObjectMapper objectMapper;
    private final String host;
    private final int port;
    private final Duration telemetryInterval;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean stormActive = new AtomicBoolean();
    private final AtomicInteger activeClients = new AtomicInteger();

    public IoTLoadSimulator(
            ObjectMapper objectMapper,
            @Value("${gridweaver.simulation.host:127.0.0.1}") String host,
            @Value("${gridweaver.ingestion.port:9091}") int port,
            @Value("${gridweaver.simulation.telemetry-interval:1s}") Duration telemetryInterval) {
        this.objectMapper = objectMapper;
        this.host = host;
        this.port = port;
        if (telemetryInterval.isZero() || telemetryInterval.isNegative()) {
            throw new IllegalArgumentException("Telemetry interval must be positive");
        }
        this.telemetryInterval = telemetryInterval;
    }

    public synchronized boolean start(int nodeCount) {
        if (nodeCount < 1 || nodeCount > MAX_NODES) {
            throw new IllegalArgumentException("Node count must be between 1 and " + MAX_NODES);
        }
        if (!running.compareAndSet(false, true)) {
            return false;
        }

        int solarNodes = (nodeCount + 1) / 2;
        int batteryNodes = nodeCount / 2;
        for (int index = 0; index < solarNodes; index++) {
            submitClient(GridNodeTelemetry.NodeType.SOLAR_PANEL, index);
        }
        for (int index = 0; index < batteryNodes; index++) {
            submitClient(GridNodeTelemetry.NodeType.HOME_BATTERY, index);
        }
        log.info("Started IoT simulation with {} nodes ({} solar, {} battery)",
                nodeCount, solarNodes, batteryNodes);
        return true;
    }

    public void triggerStorm() {
        stormActive.set(true);
    }

    public boolean isStormActive() {
        return stormActive.get();
    }

    public int getActiveClients() {
        return activeClients.get();
    }

    @PreDestroy
    public void stop() {
        running.set(false);
        executor.shutdownNow();
    }

    private void submitClient(GridNodeTelemetry.NodeType nodeType, int index) {
        String nodeId = (nodeType == GridNodeTelemetry.NodeType.SOLAR_PANEL ? "solar-" : "battery-")
                + String.format("%05d", index + 1);
        executor.execute(() -> runClient(nodeId, nodeType));
    }

    private void runClient(String nodeId, GridNodeTelemetry.NodeType nodeType) {
        activeClients.incrementAndGet();
        try {
            while (running.get() && !Thread.currentThread().isInterrupted()) {
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(host, port), 2_000);
                    socket.setKeepAlive(true);
                    socket.setTcpNoDelay(true);
                    try (BufferedWriter writer = new BufferedWriter(
                            new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
                        streamTelemetry(writer, nodeId, nodeType);
                    }
                } catch (IOException exception) {
                    if (running.get()) {
                        log.debug("IoT node {} could not connect to telemetry server: {}",
                                nodeId, exception.getMessage());
                        sleepBeforeRetry();
                    }
                }
            }
        } finally {
            activeClients.decrementAndGet();
        }
    }

    private void streamTelemetry(BufferedWriter writer, String nodeId, GridNodeTelemetry.NodeType nodeType)
            throws IOException {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double latitude = random.nextDouble(24.0, 49.0);
        double longitude = random.nextDouble(-125.0, -66.0);
        String zoneId = "zone-" + random.nextInt(1, 21);

        while (running.get() && !Thread.currentThread().isInterrupted()) {
            boolean storm = stormActive.get();
            double outputKw = nodeType == GridNodeTelemetry.NodeType.SOLAR_PANEL
                    ? random.nextDouble(storm ? 0.0 : 4.0, storm ? 0.6 : 10.0)
                    : random.nextDouble(0.2, 3.0);
            double batterySoC = nodeType == GridNodeTelemetry.NodeType.HOME_BATTERY
                    ? random.nextDouble(20.0, 100.0)
                    : 0.0;
            double gridLoadPercent = storm
                    ? random.nextDouble(85.0, 96.0)
                    : random.nextDouble(35.0, 70.0);
            GridNodeTelemetry telemetry = new GridNodeTelemetry(
                    nodeId, nodeType, zoneId, latitude, longitude, outputKw, batterySoC,
                    gridLoadPercent, Instant.now());

            writer.write(objectMapper.writeValueAsString(telemetry));
            writer.newLine();
            writer.flush();
            try {
                Thread.sleep(telemetryInterval.toMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void sleepBeforeRetry() {
        try {
            Thread.sleep(Math.min(telemetryInterval.toMillis(), 1_000));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
