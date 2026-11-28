package com.task.hwai.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class StorageServiceTest {

    @TempDir
    Path tmp;

    @Test
    void save_writesFileWithIdPrefixInsideStorageDir() throws Exception {
        var storage = new StorageService(tmp.toString());
        var file = new MockMultipartFile("file", "form 1.png", "image/png", new byte[]{1, 2, 3});

        Path saved = storage.save(file, "abc");

        assertThat(saved.getParent()).isEqualTo(tmp.toAbsolutePath().normalize());
        assertThat(saved.getFileName().toString()).isEqualTo("abc_form_1.png");
        assertThat(Files.readAllBytes(saved)).containsExactly(1, 2, 3);
    }

    @Test
    void safeName_removesPathTraversalAndOddCharacters() {
        assertThat(StorageService.safeName("../../etc/passwd")).isEqualTo("passwd");
        assertThat(StorageService.safeName("C:\\Users\\me\\scan.jpg")).isEqualTo("scan.jpg");
        assertThat(StorageService.safeName("..")).isEqualTo("upload");
        assertThat(StorageService.safeName(null)).isEqualTo("upload");
        assertThat(StorageService.safeName("/")).isEqualTo("upload");
    }
}
