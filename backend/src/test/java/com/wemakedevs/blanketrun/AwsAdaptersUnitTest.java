package com.wemakedevs.blanketrun;

import com.wemakedevs.blanketrun.aws.AwsClientConfig;
import com.wemakedevs.blanketrun.aws.ProofStorageService;
import com.wemakedevs.blanketrun.aws.S3ProofStorageService;
import com.wemakedevs.blanketrun.aws.SnsNotificationService;
import com.wemakedevs.blanketrun.exception.BadRequestException;
import com.wemakedevs.blanketrun.model.AlertEvent;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.net.http.HttpHeaders;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Mocked AWS adapter unit tests (clearly separated from live AWS/LocalStack integration tests).
 */
class AwsAdaptersUnitTest {

    @Test
    void awsClientRejectsMissingCredentialsInRealCloudMode() {
        AwsClientConfig config = new AwsClientConfig("ap-south-1", "", "", "", "");
        assertThat(config.hasCredentials()).isFalse();
        assertThatThrownBy(() -> config.signedRequest("dynamodb", "POST", "/", Map.of(), new byte[0]))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AWS credentials not configured");
    }

    @Test
    void proofValidationRejectsUnsupportedMimeTypesAndEmptyFiles() {
        assertThatThrownBy(() -> ProofStorageService.validateProof("bad.txt", "text/plain", "hi".getBytes()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported proof file type");

        assertThatThrownBy(() -> ProofStorageService.validateProof("empty.png", "image/png", new byte[0]))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("empty");
    }

    @Test
    @SuppressWarnings("unchecked")
    void s3ProofStorageThrowsInsteadOfFakingSuccessWhenPutReturns500() {
        AwsClientConfig mockAws = Mockito.mock(AwsClientConfig.class);
        HttpResponse<byte[]> headOk = Mockito.mock(HttpResponse.class);
        when(headOk.statusCode()).thenReturn(200);
        HttpResponse<byte[]> putFail = Mockito.mock(HttpResponse.class);
        when(putFail.statusCode()).thenReturn(500);

        when(mockAws.signedRequest(anyString(), Mockito.eq("HEAD"), anyString(), anyMap(), any())).thenReturn(headOk);
        when(mockAws.signedRequest(anyString(), Mockito.eq("PUT"), anyString(), anyMap(), any())).thenReturn(putFail);

        S3ProofStorageService s3 = new S3ProofStorageService(mockAws, "test-bucket");
        s3.ensureBucket();

        assertThatThrownBy(() -> s3.storeProof("clm-1", "proof.png", "image/png", new byte[]{1, 2, 3}))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("HTTP 500");
    }

    @Test
    @SuppressWarnings("unchecked")
    void snsNotificationMarksDeliveredFalseWhenPublishFails() {
        AwsClientConfig mockAws = Mockito.mock(AwsClientConfig.class);
        HttpResponse<byte[]> createOk = Mockito.mock(HttpResponse.class);
        when(createOk.statusCode()).thenReturn(200);
        when(createOk.body()).thenReturn("<TopicArn>arn:aws:sns:ap-south-1:123:blanket-run-alerts</TopicArn>"
                .getBytes(StandardCharsets.UTF_8));
        when(createOk.headers()).thenReturn(HttpHeaders.of(Map.of(), (a, b) -> true));

        HttpResponse<byte[]> pubFail = Mockito.mock(HttpResponse.class);
        when(pubFail.statusCode()).thenReturn(403);

        when(mockAws.signedRequest(Mockito.eq("sns"), Mockito.eq("POST"), anyString(), anyMap(), any()))
                .thenReturn(createOk, pubFail);

        SnsNotificationService sns = new SnsNotificationService(mockAws, "blanket-run-alerts");
        sns.ensureTopic();
        sns.publishAlert("TEST_EVENT", "hello", Map.of("k", "v"));

        List<AlertEvent> events = sns.recentAlerts();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).delivered()).isFalse();
        assertThat(events.get(0).transport()).isEqualTo("AMAZON_SNS_FAILED");
    }
}
