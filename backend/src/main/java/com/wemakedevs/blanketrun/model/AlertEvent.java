package com.wemakedevs.blanketrun.model;

import java.time.Instant;
import java.util.Map;

public record AlertEvent(
        String id,
        String eventType,
        String message,
        Map<String, String> metadata,
        Instant timestamp,
        String transport,
        boolean delivered
) {}
