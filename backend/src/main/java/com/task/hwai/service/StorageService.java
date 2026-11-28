package com.task.hwai.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Stores uploaded files on local disk under {@code app.storage.localDir}.
 * Each file is prefixed with its generated file ID so names never collide.
 */
@Service
public class StorageService {

    private final Path baseDir;

    public StorageService(@Value("${app.storage.localDir}") String dir) {
        this.baseDir = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(baseDir);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage directory " + baseDir, e);
        }
    }

    public Path save(MultipartFile file, String fileId) throws IOException {
        Path target = baseDir.resolve(fileId + "_" + safeName(file.getOriginalFilename())).normalize();
        if (!target.startsWith(baseDir)) {
            throw new IllegalArgumentException("Invalid file name");
        }
        try (var in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    /** Strips any directory parts and unusual characters from a client-supplied file name. */
    static String safeName(String original) {
        if (original == null || original.isBlank()) return "upload";
        String normalized = original.replace('\\', '/');
        String name = normalized.substring(normalized.lastIndexOf('/') + 1);
        String cleaned = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return cleaned.isBlank() || cleaned.equals("..") ? "upload" : cleaned;
    }
}
