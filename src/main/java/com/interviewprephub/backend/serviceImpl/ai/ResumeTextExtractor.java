package com.interviewprephub.backend.serviceImpl.ai;

import com.interviewprephub.backend.exception.InvalidFileException;
import org.apache.pdfbox.io.MemoryUsageSetting;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Extracts plain text from PDF, DOCX and TXT resumes without extra heavy dependencies.
 * Verifies file signatures (not just extensions) and guards against decompression bombs,
 * encrypted PDFs, excessive page counts and XML external entities.
 */
@Component
public class ResumeTextExtractor {

    public enum Format { PDF, DOCX, TXT }

    private static final int MAX_PDF_PAGES = 30;
    private static final long MAX_PDF_MEMORY = 64L * 1024 * 1024;
    private static final long MAX_DOCX_XML_BYTES = 10L * 1024 * 1024;
    private static final int MAX_ZIP_ENTRIES = 2000;

    public Format detect(String filename, byte[] bytes) {
        String ext = extension(filename);
        Format format = switch (ext) {
            case "pdf" -> Format.PDF;
            case "docx" -> Format.DOCX;
            case "txt" -> Format.TXT;
            default -> throw new InvalidFileException("Unsupported file type. Upload a PDF, DOCX or TXT resume.", true);
        };
        boolean signatureOk = switch (format) {
            case PDF -> startsWith(bytes, new byte[]{'%', 'P', 'D', 'F', '-'});
            case DOCX -> startsWith(bytes, new byte[]{'P', 'K', 3, 4});
            case TXT -> isUtf8Text(bytes);
        };
        if (!signatureOk) {
            throw new InvalidFileException("The file content does not match its ." + ext + " extension.", true);
        }
        return format;
    }

    public String extract(Format format, byte[] bytes) {
        String text = switch (format) {
            case PDF -> pdf(bytes);
            case DOCX -> docx(bytes);
            case TXT -> new String(bytes, StandardCharsets.UTF_8);
        };
        return normalise(text);
    }

    private String pdf(byte[] bytes) {
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(bytes), MemoryUsageSetting.setupMainMemoryOnly(MAX_PDF_MEMORY))) {
            if (document.isEncrypted()) {
                throw new InvalidFileException("Encrypted PDFs are not supported.", false);
            }
            if (document.getNumberOfPages() > MAX_PDF_PAGES) {
                throw new InvalidFileException("The PDF has too many pages (max " + MAX_PDF_PAGES + ").", false);
            }
            return new PDFTextStripper().getText(document);
        } catch (InvalidPasswordException e) {
            throw new InvalidFileException("Password-protected PDFs are not supported.", false);
        } catch (IOException e) {
            throw new InvalidFileException("The PDF could not be read. Is it a valid, unprotected PDF?", false);
        }
    }

    private String docx(byte[] bytes) {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            int entries = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_ZIP_ENTRIES) {
                    throw new InvalidFileException("The DOCX file is malformed.", false);
                }
                if ("word/document.xml".equals(entry.getName())) {
                    return parseDocumentXml(readLimited(zip, MAX_DOCX_XML_BYTES));
                }
            }
            throw new InvalidFileException("The DOCX file does not contain a document body.", false);
        } catch (IOException e) {
            throw new InvalidFileException("The DOCX file could not be read.", false);
        }
    }

    private static byte[] readLimited(InputStream in, long limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > limit) {
                throw new InvalidFileException("The DOCX file is too large once decompressed.", false);
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static String parseDocumentXml(byte[] xml) {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        StringBuilder text = new StringBuilder();
        try {
            XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(xml));
            boolean inText = false;
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String name = reader.getLocalName();
                    if ("t".equals(name)) {
                        inText = true;
                    } else if ("tab".equals(name)) {
                        text.append('\t');
                    } else if ("br".equals(name)) {
                        text.append('\n');
                    }
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String name = reader.getLocalName();
                    if ("t".equals(name)) {
                        inText = false;
                    } else if ("p".equals(name)) {
                        text.append('\n');
                    }
                } else if (event == XMLStreamConstants.CHARACTERS && inText) {
                    text.append(reader.getText());
                }
            }
            reader.close();
        } catch (XMLStreamException e) {
            throw new InvalidFileException("The DOCX document body is malformed.", false);
        }
        return text.toString();
    }

    static String normalise(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\r\n", "\n").replace('\r', '\n')
                .replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "")
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll(" *\\n *", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private static boolean isUtf8Text(byte[] bytes) {
        for (byte b : bytes) {
            if (b == 0) {
                return false;
            }
        }
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    static String extension(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
