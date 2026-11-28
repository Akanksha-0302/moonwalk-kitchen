package com.moonwalk.strategy;

import com.moonwalk.exception.OrderValidationException;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public class StrategyRegistry {

    private final Map<String, PrepTimeStrategy> strategies = new LinkedHashMap<>();

    public StrategyRegistry() {
        register(new ParallelStationStrategy());
        register(new FifoStrategy());
        register(new ShortestJobFirstStrategy());
    }

    public void register(PrepTimeStrategy strategy) {
        strategies.put(strategy.name().toUpperCase(), strategy);
    }

    public PrepTimeStrategy getOrThrow(String name) {
        if (name == null || name.isBlank()) {
            throw new OrderValidationException("Strategy name cannot be empty");
        }
        PrepTimeStrategy strategy = strategies.get(name.trim().toUpperCase());
        if (strategy == null) {
            throw new OrderValidationException("Unknown strategy: " + name + ". Available: " + strategies.keySet());
        }
        return strategy;
    }

    public Collection<PrepTimeStrategy> getAll() {
        return Collections.unmodifiableCollection(strategies.values());
    }
}
