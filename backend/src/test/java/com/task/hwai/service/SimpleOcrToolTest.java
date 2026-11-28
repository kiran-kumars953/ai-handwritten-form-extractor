package com.task.hwai.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Integration test against a real Tesseract install. Skipped automatically when
 * eng.traineddata is not found (set TESSDATA_PREFIX to point at it).
 */
class SimpleOcrToolTest {

    @TempDir
    Path tmp;

    @Test
    void extract_readsPrintedTextFromImage() throws Exception {
        String tessdata = System.getenv().getOrDefault("TESSDATA_PREFIX", "/usr/share/tesseract-ocr/5/tessdata");
        assumeTrue(Files.exists(Path.of(tessdata, "eng.traineddata")), "Tesseract data not installed");

        Path image = tmp.resolve("form.png");
        ImageIO.write(render("PATIENT NAME JOHN SMITH"), "png", image.toFile());

        var pages = new SimpleOcrTool(tessdata, "eng").extract(image);

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).tokens().get(0).text()).containsIgnoringCase("JOHN SMITH");
    }

    private static BufferedImage render(String text) {
        BufferedImage img = new BufferedImage(900, 160, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(Color.BLACK);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 48));
        g.drawString(text, 30, 100);
        g.dispose();
        return img;
    }
}
