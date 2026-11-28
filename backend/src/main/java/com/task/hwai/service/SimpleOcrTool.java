package com.task.hwai.service;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.List;

/**
 * OCR step of the pipeline: runs Tesseract (via Tess4J) over an uploaded
 * image and returns the recognised text as a single page of tokens.
 *
 * <p>The tessdata location and language are configurable so the same build
 * runs on Windows, macOS, Linux and in CI.
 */
@Service
public class SimpleOcrTool implements OcrTool {

    private static final Logger log = LoggerFactory.getLogger(SimpleOcrTool.class);

    /** Fixed confidence reported for the whole-page token (Tesseract page-level OCR). */
    static final double PAGE_CONFIDENCE = 0.92;

    private final String tessdataPath;
    private final String language;

    public SimpleOcrTool(
            @Value("${ocr.tessdata-path}") String tessdataPath,
            @Value("${ocr.language:eng}") String language) {
        this.tessdataPath = tessdataPath;
        this.language = language;
    }

    @Override
    public List<PageResult> extract(Path path) {
        ITesseract tesseract = new Tesseract();
        tesseract.setDatapath(tessdataPath);
        tesseract.setLanguage(language);

        try {
            String text = tesseract.doOCR(path.toFile());
            // Text may contain personal data from the form, so it is only logged at debug level.
            log.debug("OCR extracted {} characters from {}", text.length(), path.getFileName());

            Token token = new Token(text.trim(), PAGE_CONFIDENCE);
            return List.of(new PageResult(1, List.of(token), List.of()));
        } catch (TesseractException e) {
            throw new IllegalStateException("Tesseract OCR failed: " + e.getMessage(), e);
        }
    }
}
