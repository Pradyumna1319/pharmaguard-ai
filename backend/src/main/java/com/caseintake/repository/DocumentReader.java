package com.caseintake.repository;

import com.caseintake.model.document.SourceDocument;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

@Component
public class DocumentReader {

    private static final String EXTENSION = ".txt";
    private static final String PDF = ".pdf";

    /**
     * The documents directly inside the folder, ordered by id. A PDF with no text file beside it is
     * returned with empty text: there is nothing the pipeline can quote from it.
     */
    public List<SourceDocument> readAll(Path folder) {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> isTextFile(file) || isPdfWithoutText(file))
                    .sorted()
                    .map(file -> isTextFile(file) ? read(file) : readImageOnlyDocument(file))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list documents in " + folder, e);
        }
    }

    /** Every folder that exists, in the order given. */
    public List<SourceDocument> readAll(Path folder, Path optionalFolder) {
        List<SourceDocument> documents = new ArrayList<>(readAll(folder));
        if (optionalFolder != null && Files.isDirectory(optionalFolder)) {
            documents.addAll(readAll(optionalFolder));
        }
        return documents;
    }

    private static boolean isTextFile(Path file) {
        return file.getFileName().toString().endsWith(EXTENSION);
    }

    private static boolean isPdfWithoutText(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(PDF) && !Files.exists(file.resolveSibling(name.replace(PDF, EXTENSION)));
    }

    private SourceDocument readImageOnlyDocument(Path file) {
        String name = file.getFileName().toString();
        try {
            return new SourceDocument(name.substring(0, name.length() - PDF.length()), "",
                    sha256(Files.readAllBytes(file)));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read document " + file, e);
        }
    }

    public SourceDocument read(Path file) {
        String name = file.getFileName().toString();
        String id = name.substring(0, name.length() - EXTENSION.length());
        try {
            byte[] bytes = Files.readAllBytes(file);
            // the decoder fails on bytes that are not valid UTF-8 instead of replacing them
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            return new SourceDocument(id, text, sha256(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read document " + file, e);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the Java platform", e);
        }
    }
}
