package ch.bbw.trips.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.util.Map;
import java.util.UUID;

public abstract class PhotoStorage {
    public abstract String store(MultipartFile file) throws IOException;
    public abstract Resource load(String filename) throws MalformedURLException;
    public abstract void delete(String filename) throws IOException;

    // Endung wird aus dem geprüften Content-Type abgeleitet, nie aus dem Original-Dateinamen
    private static final Map<String, String> ALLOWED_TYPES = Map.of(
            "image/png", "png",
            "image/jpeg", "jpg",
            "image/webp", "webp");

    protected static String validatedFilename(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new StorageException("Datei ist leer");
        }
        String extension = file.getContentType() == null ? null : ALLOWED_TYPES.get(file.getContentType());
        if (extension == null) {
            throw new StorageException("Nicht unterstützter Dateityp: " + file.getContentType());
        }
        try (InputStream in = file.getInputStream()) {
            if (!hasImageSignature(in.readNBytes(12), extension)) {
                throw new StorageException("Dateiinhalt passt nicht zum Typ " + file.getContentType());
            }
        }

        return UUID.randomUUID() + "." + extension;
    }

    private static boolean hasImageSignature(byte[] header, String extension) {
        return switch (extension) {
            case "png" -> startsWith(header, 0x89, 'P', 'N', 'G');
            case "jpg" -> startsWith(header, 0xFF, 0xD8, 0xFF);
            case "webp" -> startsWith(header, 'R', 'I', 'F', 'F')
                    && header.length >= 12
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
            default -> false;
        };
    }

    private static boolean startsWith(byte[] header, int... signature) {
        if (header.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((header[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
