package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.exception.BadRequestException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@Profile("aws")
public class S3ProofStorageService implements ProofStorageService {

    private final AwsClientConfig aws;
    private final String bucketName;

    public S3ProofStorageService(
            AwsClientConfig aws,
            @Value("${app.aws.s3-bucket}") String bucketName
    ) {
        this.aws = aws;
        this.bucketName = bucketName;
    }

    @PostConstruct
    public void ensureBucket() {
        HttpResponse<byte[]> head = aws.signedRequest("s3", "HEAD", "/" + bucketName, Map.of(), null);
        if (head.statusCode() == 404) {
            HttpResponse<byte[]> created = aws.signedRequest("s3", "PUT", "/" + bucketName, Map.of(), null);
            if (created.statusCode() < 200 || created.statusCode() >= 300) {
                throw new IllegalStateException("Failed creating S3 bucket '" + bucketName + "': HTTP " + created.statusCode());
            }
        } else if (head.statusCode() < 200 || head.statusCode() >= 300) {
            throw new IllegalStateException("Failed accessing S3 bucket '" + bucketName + "': HTTP " + head.statusCode());
        }
    }

    @Override
    public String backendName() {
        return "Amazon S3 (" + bucketName + ")";
    }

    @Override
    public String storeProof(String claimId, String filename, String contentType, byte[] data) {
        String safeName = ProofStorageService.validateProof(filename, contentType, data);
        String key = claimId + "-" + UUID.randomUUID().toString().substring(0, 6) + "-" + safeName;

        HttpResponse<byte[]> resp = aws.signedRequest(
                "s3",
                "PUT",
                "/" + bucketName + "/" + key,
                Map.of("Content-Type", contentType),
                data
        );
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Amazon S3 PutObject failed with HTTP " + resp.statusCode());
        }
        return key;
    }

    @Override
    public Optional<StoredProof> loadProof(String key) {
        if (key == null || key.isBlank() || key.contains("..") || key.contains("/") || key.contains("\\")) {
            throw new BadRequestException("Invalid proof key.");
        }
        HttpResponse<byte[]> resp = aws.signedRequest("s3", "GET", "/" + bucketName + "/" + key, Map.of(), null);
        if (resp.statusCode() == 404) {
            return Optional.empty();
        }
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Amazon S3 GetObject failed with HTTP " + resp.statusCode());
        }
        String ct = resp.headers().firstValue("Content-Type").orElse("application/octet-stream");
        return Optional.of(new StoredProof(key, ct, resp.body()));
    }
}
