package com.wemakedevs.blanketrun.aws;

import com.wemakedevs.blanketrun.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;

@Service
@Profile("!aws")
public class LocalProofStorageService implements ProofStorageService {

    private final Path proofRoot;

    public LocalProofStorageService(@Value("${app.proof-dir:./data/proofs}") String proofDir) throws IOException {
        this.proofRoot = Path.of(proofDir).toAbsolutePath().normalize();
        Files.createDirectories(this.proofRoot);
    }

    @Override
    public String backendName() {
        return "Local Disk Proof Store (" + proofRoot.getFileName() + ")";
    }

    @Override
    public String storeProof(String claimId, String filename, String contentType, byte[] data) {
        String safeName = ProofStorageService.validateProof(filename, contentType, data);
        String key = claimId + "-" + UUID.randomUUID().toString().substring(0, 6) + "-" + safeName;
        Path target = safeResolve(key);
        Path metaTarget = safeResolve(key + ".meta");
        try {
            Files.write(target, data);
            Files.writeString(metaTarget, contentType);
        } catch (IOException e) {
            throw new IllegalStateException("Failed saving delivery proof locally", e);
        }
        return key;
    }

    @Override
    public Optional<StoredProof> loadProof(String key) {
        if (key == null || key.isBlank() || key.contains("..") || key.contains("/") || key.contains("\\")) {
            throw new BadRequestException("Invalid proof key.");
        }
        Path target = safeResolve(key);
        if (!Files.exists(target)) {
            return Optional.empty();
        }
        try {
            byte[] bytes = Files.readAllBytes(target);
            Path metaTarget = safeResolve(key + ".meta");
            String ct = Files.exists(metaTarget) ? Files.readString(metaTarget).trim() : "application/octet-stream";
            return Optional.of(new StoredProof(key, ct, bytes));
        } catch (IOException e) {
            throw new IllegalStateException("Failed reading delivery proof", e);
        }
    }

    private Path safeResolve(String key) {
        Path resolved = proofRoot.resolve(key).normalize();
        if (!resolved.startsWith(proofRoot)) {
            throw new BadRequestException("Invalid proof path.");
        }
        return resolved;
    }
}
