package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.model.AlertEvent;

import java.util.List;
import java.util.Map;

public interface NotificationService {
    String backendName();
    void publishAlert(String eventType, String message, Map<String, String> metadata);
    List<AlertEvent> recentAlerts();
}
