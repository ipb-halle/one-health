package de.ipb_halle.server.services;

import org.apache.tika.Tika;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Detects the real MIME type of a file from its content (magic bytes),
 * independent of any client-supplied, and therefore spoofable, Content-Type header.
 */
@Component
public class FileContentTypeDetector {

    private final Tika tika = new Tika();

    /**
     * @param path the file to inspect on disk
     * @return the MIME type sniffed from the file's actual content
     * @throws IOException if the file cannot be read
     */
    public String detect(Path path) throws IOException {
        return tika.detect(path);
    }
}
