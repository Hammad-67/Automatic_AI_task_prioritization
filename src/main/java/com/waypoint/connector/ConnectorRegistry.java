package com.waypoint.connector;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ConnectorRegistry {
    private final Map<String, PmoConnector> connectors;

    public ConnectorRegistry(List<PmoConnector> connectorBeans) {
        this.connectors = connectorBeans.stream()
                .collect(Collectors.toMap(PmoConnector::systemKey, Function.identity()));
    }

    public PmoConnector get(String systemKey) {
        return connectors.get(systemKey);
    }
}
