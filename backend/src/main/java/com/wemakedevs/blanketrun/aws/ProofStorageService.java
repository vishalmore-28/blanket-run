package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.exception.BadRequestException;

import java.util.Optional;
import java.util.Set;

public interface ProofStorageService {
    long MAX_PROOF_BYTES = 5L * 1024L * 1024L;
    Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg",
            "image/jpg",
            "image/png",
            "image/webp",
            "application/pdf"
    );

    record StoredProof(String key, String contentType, byte[] data) {}

    String backendName();
    String storeProof(String claimId, String filename, String contentType, byte[] data);
    Optional<StoredProof> loadProof(String key);

    static String validateProof(String filename, String contentType, byte[] data) {
        if (data == null || data.length == 0) {
            throw new BadRequestException("Delivery proof file is required and cannot be empty.");
        }
        if (data.length > MAX_PROOF_BYTES) {
            throw new BadRequestException("Delivery proof file exceeds 5 MB limit.");
        }
        String normalizedType = contentType == null ? "" : contentType.toLowerCase().trim();
        if (!ALLOWED_TYPES.contains(normalizedType)) {
            throw new BadRequestException("Unsupported proof file type '" + normalizedType
                    + "'. Allowed types: JPG, PNG, WEBP, or PDF.");
        }
        String baseName = filename == null || filename.isBlank() ? "proof.jpg" : filename;
        return baseName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
