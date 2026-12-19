package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.model.AlertEvent;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Profile("aws")
public class SnsNotificationService implements NotificationService {

    private static final Logger log = LoggerFactory.getLogger(SnsNotificationService.class);
    private static final Pattern TOPIC_ARN_PATTERN = Pattern.compile("<TopicArn>([^<]+)</TopicArn>");

    private final AwsClientConfig aws;
    private final String topicName;
    private volatile String topicArn;
    private final Deque<AlertEvent> events = new ConcurrentLinkedDeque<>();

    public SnsNotificationService(
            AwsClientConfig aws,
            @Value("${app.aws.sns-topic-name}") String topicName
    ) {
        this.aws = aws;
        this.topicName = topicName;
    }

    @PostConstruct
    public void ensureTopic() {
        String form = "Action=CreateTopic&Name=" + enc(topicName) + "&Version=2010-03-31";
        HttpResponse<byte[]> resp = aws.signedRequest(
                "sns",
                "POST",
                "/",
                Map.of("Content-Type", "application/x-www-form-urlencoded"),
                form.getBytes(StandardCharsets.UTF_8)
        );
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("Amazon SNS CreateTopic failed with HTTP " + resp.statusCode());
        }
        Matcher m = TOPIC_ARN_PATTERN.matcher(new String(resp.body(), StandardCharsets.UTF_8));
        if (!m.find()) {
            throw new IllegalStateException("Amazon SNS CreateTopic response did not include TopicArn.");
        }
        this.topicArn = m.group(1);
    }

    @Override
    public String backendName() {
        return topicArn != null
                ? "Amazon SNS (" + topicName + ")"
                : "Amazon SNS (Not Connected)";
    }

    @Override
    public void publishAlert(String eventType, String message, Map<String, String> metadata) {
        boolean delivered = false;
        String transport = "AMAZON_SNS_FAILED";

        if (topicArn != null) {
            try {
                String form = "Action=Publish&TopicArn=" + enc(topicArn)
                        + "&Subject=" + enc("[BlanketRun] " + eventType)
                        + "&Message=" + enc(message + " | " + metadata)
                        + "&Version=2010-03-31";
                HttpResponse<byte[]> resp = aws.signedRequest(
                        "sns",
                        "POST",
                        "/",
                        Map.of("Content-Type", "application/x-www-form-urlencoded"),
                        form.getBytes(StandardCharsets.UTF_8)
                );
                if (resp.statusCode() == 200) {
                    delivered = true;
                    transport = "AMAZON_SNS";
                } else {
                    log.warn("SNS Publish returned HTTP {} for event {}", resp.statusCode(), eventType);
                }
            } catch (Exception ex) {
                log.warn("SNS Publish failed for event {}: {}", eventType, ex.getMessage());
            }
        } else {
            log.warn("SNS TopicArn is null; notification '{}' was not published to SNS", eventType);
        }

        events.addFirst(new AlertEvent(
                "sns-" + UUID.randomUUID().toString().substring(0, 8),
                eventType,
                delivered ? message : "[SNS UNDELIVERED] " + message,
                metadata,
                Instant.now(),
                transport,
                delivered
        ));
        while (events.size() > 50) {
            events.removeLast();
        }
    }

    @Override
    public List<AlertEvent> recentAlerts() {
        return Collections.unmodifiableList(new ArrayList<>(events));
    }

    private static String enc(String val) {
        return URLEncoder.encode(val == null ? "" : val, StandardCharsets.UTF_8);
    }
}
