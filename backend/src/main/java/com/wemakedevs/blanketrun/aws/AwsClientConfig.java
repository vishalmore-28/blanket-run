package com.wemakedevs.blanketrun.aws;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

/**
 * Lightweight AWS SigV4 HTTP client (DynamoDB, S3, SNS) compatible with LocalStack and AWS Cloud.
 */
@Component
@Profile("aws")
public class AwsClientConfig {

    private static final DateTimeFormatter AMZ_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final String region;
    private final String endpoint;
    private final String accessKey;
    private final String secretKey;
    private final String sessionToken;

    public AwsClientConfig(
            @Value("${app.aws.region:ap-south-1}") String region,
            @Value("${app.aws.endpoint:}") String endpoint,
            @Value("${AWS_ACCESS_KEY_ID:}") String accessKey,
            @Value("${AWS_SECRET_ACCESS_KEY:}") String secretKey,
            @Value("${AWS_SESSION_TOKEN:}") String sessionToken
    ) {
        this.region = region;
        this.endpoint = endpoint;
        boolean hasCustom = endpoint != null && !endpoint.isBlank();
        this.accessKey = (accessKey == null || accessKey.isBlank()) && hasCustom ? "test" : accessKey;
        this.secretKey = (secretKey == null || secretKey.isBlank()) && hasCustom ? "test" : secretKey;
        this.sessionToken = sessionToken;
    }

    public boolean hasCredentials() {
        return accessKey != null && !accessKey.isBlank()
                && secretKey != null && !secretKey.isBlank();
    }

    public String getEndpoint() {
        return endpoint;
    }

    public HttpResponse<byte[]> signedRequest(
            String service,
            String method,
            String path,
            Map<String, String> extraHeaders,
            byte[] body
    ) {
        if (!hasCredentials()) {
            throw new IllegalStateException(
                    "AWS credentials not configured. Set AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY (or AWS_ENDPOINT for LocalStack)."
            );
        }
        try {
            URI base = resolveEndpoint(service);
            String fullUrl = base.toString().replaceAll("/$", "") + path;
            URI uri = URI.create(fullUrl);
            byte[] payload = body != null ? body : new byte[0];

            Instant now = Instant.now();
            String amzDate = AMZ_DATE.format(now);
            String dateStamp = DATE_STAMP.format(now);
            String payloadHash = sha256Hex(payload);

            TreeMap<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            headers.put("host", uri.getAuthority());
            headers.put("x-amz-date", amzDate);
            headers.put("x-amz-content-sha256", payloadHash);
            if (sessionToken != null && !sessionToken.isBlank()) {
                headers.put("x-amz-security-token", sessionToken);
            }
            if (extraHeaders != null) {
                extraHeaders.forEach((k, v) -> headers.put(k.toLowerCase(), v));
            }

            StringBuilder canonicalHeaders = new StringBuilder();
            StringBuilder signedHeaders = new StringBuilder();
            for (var entry : headers.entrySet()) {
                canonicalHeaders.append(entry.getKey()).append(':').append(entry.getValue().trim()).append('\n');
                if (!signedHeaders.isEmpty()) signedHeaders.append(';');
                signedHeaders.append(entry.getKey());
            }

            String rawPath = uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
            String rawQuery = uri.getRawQuery() == null ? "" : uri.getRawQuery();
            String canonicalRequest = method + "\n" + rawPath + "\n" + rawQuery + "\n"
                    + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;

            String scope = dateStamp + "/" + region + "/" + service + "/aws4_request";
            String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n"
                    + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

            byte[] kDate = hmacSha256(("AWS4" + secretKey).getBytes(StandardCharsets.UTF_8), dateStamp);
            byte[] kRegion = hmacSha256(kDate, region);
            byte[] kService = hmacSha256(kRegion, service);
            byte[] kSigning = hmacSha256(kService, "aws4_request");
            String signature = bytesToHex(hmacSha256(kSigning, stringToSign));

            String authorization = "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + scope
                    + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

            HttpRequest.Builder req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .method(method, HttpRequest.BodyPublishers.ofByteArray(payload))
                    .header("Authorization", authorization)
                    .header("x-amz-date", amzDate)
                    .header("x-amz-content-sha256", payloadHash);
            if (sessionToken != null && !sessionToken.isBlank()) {
                req.header("x-amz-security-token", sessionToken);
            }
            if (extraHeaders != null) {
                extraHeaders.forEach(req::header);
            }
            return httpClient.send(req.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("AWS signed request failed for " + service + " " + path, e);
        }
    }

    private URI resolveEndpoint(String service) {
        if (endpoint != null && !endpoint.isBlank()) {
            return URI.create(endpoint);
        }
        return URI.create("https://" + service + "." + region + ".amazonaws.com");
    }

    private static byte[] hmacSha256(byte[] key, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return bytesToHex(md.digest(data));
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
