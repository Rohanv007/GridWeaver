package com.gridweaver.ingestion;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.store.GridNodeRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class VirtualThreadTelemetryServer {

    private static final Logger log = LoggerFactory.getLogger(VirtualThreadTelemetryServer.class);

    private final ObjectMapper objectMapper;
    private final GridNodeRegistry nodeRegistry;
    private final MicrogridOrchestratorService orchestrator;
    private final String host;
    private final int port;
    private final int maxLineLength;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final LongAdder totalIngestedMessages = new LongAdder();
    private final AtomicLong activeConnections = new AtomicLong();
    private final Set<Socket> clientSockets = ConcurrentHashMap.newKeySet();
    private final Object lifecycleLock = new Object();
    private volatile boolean running;
    private ServerSocket serverSocket;

    public VirtualThreadTelemetryServer(
            ObjectMapper objectMapper,
            GridNodeRegistry nodeRegistry,
            MicrogridOrchestratorService orchestrator,
            @Value("${gridweaver.ingestion.host:0.0.0.0}") String host,
            @Value("${gridweaver.ingestion.port:9091}") int port,
            @Value("${gridweaver.ingestion.max-line-length:65536}") int maxLineLength) {
        this.objectMapper = objectMapper;
        this.nodeRegistry = nodeRegistry;
        this.orchestrator = orchestrator;
        this.host = host;
        this.port = port;
        if (maxLineLength < 1) {
            throw new IllegalArgumentException("Maximum telemetry line length must be positive");
        }
        this.maxLineLength = maxLineLength;
    }

    @PostConstruct
    public void start() throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.bind(new InetSocketAddress(host, port));
        running = true;
        executor.submit(this::acceptConnections);
        log.info("Telemetry TCP server listening on {}:{}", host, port);
    }

    public long getActiveConnections() {
        return activeConnections.get();
    }

    public long getTotalIngestedMessages() {
        return totalIngestedMessages.sum();
    }

    @PreDestroy
    public void stop() {
        Socket[] sockets;
        synchronized (lifecycleLock) {
            running = false;
            sockets = clientSockets.toArray(Socket[]::new);
        }
        closeQuietly(serverSocket);
        for (Socket socket : sockets) {
            closeTrackedSocket(socket);
        }
        executor.shutdownNow();
    }

    private void acceptConnections() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                boolean accepted;
                synchronized (lifecycleLock) {
                    accepted = running;
                    if (accepted) {
                        clientSockets.add(socket);
                        activeConnections.incrementAndGet();
                    }
                }
                if (!accepted) {
                    closeQuietly(socket);
                    break;
                }
                try {
                    executor.execute(() -> handleConnection(socket));
                } catch (RejectedExecutionException exception) {
                    closeTrackedSocket(socket);
                    if (running) {
                        log.error("Unable to schedule telemetry connection", exception);
                    }
                }
            } catch (IOException exception) {
                if (running) {
                    running = false;
                    log.error("Telemetry TCP accept loop stopped unexpectedly", exception);
                }
            }
        }
    }

    private void handleConnection(Socket socket) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while (running && (line = readLine(reader)) != null) {
                try {
                    GridNodeTelemetry telemetry = objectMapper.readValue(line, GridNodeTelemetry.class);
                    if (telemetry == null) {
                        log.warn("Rejected empty telemetry object from {}", socket.getRemoteSocketAddress());
                        continue;
                    }
                    nodeRegistry.record(telemetry);
                    orchestrator.processTelemetry(telemetry);
                    totalIngestedMessages.increment();
                    log.debug("Received telemetry for node {}", telemetry.nodeId());
                } catch (JsonProcessingException exception) {
                    log.warn("Rejected malformed telemetry from {}: {}",
                            socket.getRemoteSocketAddress(), exception.getOriginalMessage());
                } catch (IllegalArgumentException exception) {
                    log.warn("Rejected invalid telemetry from {}: {}",
                            socket.getRemoteSocketAddress(), exception.getMessage());
                }
            }
        } catch (IOException exception) {
            if (running) {
                log.debug("Telemetry connection {} closed with an I/O error: {}",
                        socket.getRemoteSocketAddress(), exception.getMessage());
            }
        } finally {
            closeTrackedSocket(socket);
        }
    }

    private String readLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int character;
        while ((character = reader.read()) != -1) {
            if (character == '\n') {
                return line.toString();
            }
            if (character != '\r') {
                if (line.length() == maxLineLength) {
                    throw new IOException("Telemetry line exceeds configured maximum length");
                }
                line.append((char) character);
            }
        }
        return line.length() == 0 ? null : line.toString();
    }

    private void closeTrackedSocket(Socket socket) {
        closeQuietly(socket);
        if (clientSockets.remove(socket)) {
            activeConnections.decrementAndGet();
        }
    }

    private void closeQuietly(Socket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException exception) {
                log.debug("Error while closing telemetry socket: {}", exception.getMessage());
            }
        }
    }

    private void closeQuietly(ServerSocket socket) {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException exception) {
                log.debug("Error while closing telemetry server socket: {}", exception.getMessage());
            }
        }
    }
}
