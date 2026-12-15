package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.exception.InvalidFileException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResumeTextExtractorTest {

    private final ResumeTextExtractor extractor = new ResumeTextExtractor();

    @Test
    void extractsPdfText() throws Exception {
        byte[] pdf;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Senior Java Developer - Spring Boot, Kafka");
                cs.endText();
            }
            doc.save(out);
            pdf = out.toByteArray();
        }
        ResumeTextExtractor.Format format = extractor.detect("cv.PDF", pdf);
        assertThat(format).isEqualTo(ResumeTextExtractor.Format.PDF);
        assertThat(extractor.extract(format, pdf)).contains("Senior Java Developer - Spring Boot, Kafka");
    }

    @Test
    void extractsDocxParagraphsAndIgnoresExternalEntities() throws Exception {
        String xml = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                + "<w:p><w:r><w:t>Jane Doe</w:t></w:r></w:p><w:p><w:r><w:t>Kafka</w:t><w:tab/><w:t>Redis</w:t></w:r></w:p>"
                + "</w:body></w:document>";
        byte[] docx = zip("word/document.xml", xml.getBytes(StandardCharsets.UTF_8));
        ResumeTextExtractor.Format format = extractor.detect("cv.docx", docx);
        String text = extractor.extract(format, docx);
        assertThat(text).isEqualTo("Jane Doe\nKafka Redis");
        assertThat(text).doesNotContain("root:");
    }

    @Test
    void rejectsMismatchedSignaturesAndUnsupportedTypes() {
        assertThatThrownBy(() -> extractor.detect("cv.pdf", "MZ not a pdf".getBytes()))
                .isInstanceOfSatisfying(InvalidFileException.class, e -> assertThat(e.isUnsupportedType()).isTrue());
        assertThatThrownBy(() -> extractor.detect("cv.docx", "%PDF-1.7".getBytes()))
                .isInstanceOf(InvalidFileException.class);
        assertThatThrownBy(() -> extractor.detect("cv.txt", new byte[]{'a', 0, 'b'}))
                .isInstanceOf(InvalidFileException.class);
        assertThatThrownBy(() -> extractor.detect("cv.exe", "%PDF-".getBytes()))
                .isInstanceOfSatisfying(InvalidFileException.class, e -> assertThat(e.isUnsupportedType()).isTrue());
        assertThatThrownBy(() -> extractor.detect("noextension", "text".getBytes()))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void rejectsDecompressionBombs() throws Exception {
        byte[] bomb = zip("word/document.xml", new byte[11 * 1024 * 1024]);
        assertThatThrownBy(() -> extractor.extract(ResumeTextExtractor.Format.DOCX, bomb))
                .isInstanceOf(InvalidFileException.class).hasMessageContaining("too large");
    }

    @Test
    void normalisesWhitespace() {
        assertThat(ResumeTextExtractor.normalise("a \t b\r\n\r\n\r\n\r\nc  ")).isEqualTo("a b\n\nc");
    }

    private static byte[] zip(String name, byte[] content) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(content);
            zip.closeEntry();
        }
        return out.toByteArray();
    }
}
