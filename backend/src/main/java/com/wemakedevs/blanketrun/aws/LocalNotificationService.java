package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.model.AlertEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;

@Service
@Profile("!aws")
public class LocalNotificationService implements NotificationService {

    private static final int MAX_EVENTS = 50;
    private final Deque<AlertEvent> events = new ConcurrentLinkedDeque<>();

    @Override
    public String backendName() {
        return "Local Event Log (SNS disabled in local profile)";
    }

    @Override
    public void publishAlert(String eventType, String message, Map<String, String> metadata) {
        events.addFirst(new AlertEvent(
                "evt-" + UUID.randomUUID().toString().substring(0, 8),
                eventType,
                message,
                metadata,
                Instant.now(),
                "LOCAL_LOG",
                true
        ));
        while (events.size() > MAX_EVENTS) {
            events.removeLast();
        }
    }

    @Override
    public List<AlertEvent> recentAlerts() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }
}
