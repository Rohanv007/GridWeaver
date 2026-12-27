package com.gridweaver.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gridweaver.kafka.KafkaPipelineMetrics;
import com.gridweaver.model.GridNodeTelemetry;
import com.gridweaver.statemachine.BatteryState;
import com.gridweaver.statemachine.MicrogridOrchestratorService;
import com.gridweaver.statemachine.StateTransitionEvent;
import com.gridweaver.store.GridNodeRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GridTelemetryWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(GridTelemetryWebSocketHandler.class);
    private static final int MAX_NODE_SLICE = 1_000;
    private static final int TRANSITION_LIMIT = 50;

    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();
    private final ObjectMapper objectMapper;
    private final GridNodeRegistry nodeRegistry;
    private final ObjectProvider<MicrogridOrchestratorService> orchestratorProvider;
    private final KafkaPipelineMetrics pipelineMetrics;

    public GridTelemetryWebSocketHandler(
            ObjectMapper objectMapper,
            GridNodeRegistry nodeRegistry,
            ObjectProvider<MicrogridOrchestratorService> orchestratorProvider,
            KafkaPipelineMetrics pipelineMetrics) {
        this.objectMapper = objectMapper;
        this.nodeRegistry = nodeRegistry;
        this.orchestratorProvider = orchestratorProvider;
        this.pipelineMetrics = pipelineMetrics;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Scheduled(fixedRate = 1_000)
    public void broadcastSnapshot() {
        if (sessions.isEmpty()) {
            return;
        }

        MicrogridOrchestratorService orchestrator = orchestratorProvider.getObject();
        GridSnapshot snapshot = createSnapshot(orchestrator);
        final String payload;
        try {
            payload = objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException exception) {
            log.error("Unable to serialize grid telemetry snapshot", exception);
            return;
        }

        TextMessage message = new TextMessage(payload);
        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                sessions.remove(session);
                continue;
            }
            try {
                synchronized (session) {
                    if (session.isOpen()) {
                        session.sendMessage(message);
                    }
                }
            } catch (IOException exception) {
                sessions.remove(session);
                log.warn("Removing dashboard WebSocket session {} after send failure",
                        session.getId(), exception);
            }
        }
    }

    private GridSnapshot createSnapshot(MicrogridOrchestratorService orchestrator) {
        Map<String, GridNodeTelemetry> latestTelemetry = nodeRegistry.getLatestTelemetry();
        List<GridNodeTelemetry> orderedNodes = latestTelemetry.values().stream()
                .sorted(Comparator.comparing(GridNodeTelemetry::nodeId))
                .toList();
        List<NodeSnapshot> nodes = selectNodeSlice(orderedNodes).stream()
                .map(telemetry -> toNodeSnapshot(telemetry, orchestrator))
                .toList();
        double solarGeneration = orderedNodes.stream()
                .filter(node -> node.nodeType() == GridNodeTelemetry.NodeType.SOLAR_PANEL)
                .mapToDouble(GridNodeTelemetry::outputKw)
                .sum();
        GridNodeRegistry.JvmMetrics jvmMetrics = nodeRegistry.getJvmMetrics();
        Metrics metrics = new Metrics(
                orderedNodes.size(),
                solarGeneration,
                nodeRegistry.getAverageGridLoadPercent(),
                jvmMetrics.activeThreadCount(),
                jvmMetrics.usedHeapBytes() / (1024.0 * 1024.0),
                orchestrator.getBatteryStateCounts());
        List<StateTransitionEvent> transitions = orchestrator.getRecentTransitions(TRANSITION_LIMIT);
        return new GridSnapshot(metrics, transitions, nodes, Instant.now(), pipelineMetrics.snapshot());
    }

    private List<GridNodeTelemetry> selectNodeSlice(List<GridNodeTelemetry> orderedNodes) {
        if (orderedNodes.size() <= MAX_NODE_SLICE) {
            return orderedNodes;
        }
        List<GridNodeTelemetry> sample = new ArrayList<>(MAX_NODE_SLICE);
        for (int index = 0; index < MAX_NODE_SLICE; index++) {
            int sourceIndex = (int) ((long) index * (orderedNodes.size() - 1)
                    / (MAX_NODE_SLICE - 1));
            sample.add(orderedNodes.get(sourceIndex));
        }
        return sample;
    }

    private NodeSnapshot toNodeSnapshot(
            GridNodeTelemetry telemetry,
            MicrogridOrchestratorService orchestrator) {
        String status = telemetry.nodeType() == GridNodeTelemetry.NodeType.HOME_BATTERY
                ? orchestrator.getBatteryState(telemetry.nodeId()).name()
                : telemetry.outputKw() < 0.5 ? BatteryState.FAULT.name() : BatteryState.IDLE.name();
        return new NodeSnapshot(
                telemetry.nodeId(),
                telemetry.nodeType(),
                telemetry.zoneId(),
                telemetry.latitude(),
                telemetry.longitude(),
                telemetry.outputKw(),
                telemetry.batterySoC(),
                telemetry.gridLoadPercent(),
                telemetry.timestamp(),
                status);
    }

    public record GridSnapshot(
            Metrics metrics,
            List<StateTransitionEvent> transitions,
            List<NodeSnapshot> nodes,
            Instant capturedAt,
            KafkaPipelineMetrics.Snapshot kafkaStatus) {
    }

    public record Metrics(
            int registeredNodes,
            double totalSolarGenerationKw,
            double averageGridLoadPercent,
            int activeJvmThreads,
            double heapMemoryUsageMb,
            Map<BatteryState, Long> batteryStateCounts) {
    }

    public record NodeSnapshot(
            String nodeId,
            GridNodeTelemetry.NodeType nodeType,
            String zoneId,
            double latitude,
            double longitude,
            double outputKw,
            double batterySoC,
            double gridLoadPercent,
            Instant timestamp,
            String status) {
    }
}
