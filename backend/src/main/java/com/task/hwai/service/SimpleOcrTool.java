package com.task.hwai.service;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.file.Path;
import java.util.List;

@Service
public class SimpleOcrTool implements OcrTool {

    @Override
    public List<PageResult> extract(Path path) {

        ITesseract tesseract = new Tesseract();
        tesseract.setDatapath("C:/Program Files/Tesseract-OCR/tessdata");
        tesseract.setLanguage("eng");

        try {
            String text = tesseract.doOCR(new File(path.toString()));
            System.out.println("✔ OCR Extracted:\n" + text);

            Token token = new Token(text.trim(), 0.92f);

            PageResult page = new PageResult(
                    1,
                    List.of(token),
                    List.of()
            );

            return List.of(page);

        } catch (TesseractException e) {
            throw new RuntimeException("Tesseract OCR failed: " + e.getMessage(), e);
        }
    }
}