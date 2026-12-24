package com.medconnect.common.pdf;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.ByteArrayOutputStream;
import java.util.Locale;
import java.util.Map;

/** Thymeleaf template to PDF. Templates must be well-formed XHTML. */
@Component
@RequiredArgsConstructor
public class PdfRenderer {
    private final TemplateEngine templates;

    public byte[] render(String template, Map<String, Object> model) {
        String html = templates.process(template, new Context(Locale.ENGLISH, model))
                .replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "");   // not allowed in XML; can arrive by copy-paste
        var out = new ByteArrayOutputStream();
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(html);
        renderer.layout();
        renderer.createPDF(out);
        return out.toByteArray();
    }
}
