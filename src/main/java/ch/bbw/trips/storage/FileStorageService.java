package ch.bbw.trips.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Legt Mitarbeiterfotos im Dateisystem unter {@code app.storage.location} ab.
 * Vorstufe zu S3 (RefCard 05): store() liefert eine Referenz, load() eine Resource.
 */
@Service
@org.springframework.context.annotation.Profile("!s3")
public class FileStorageService extends PhotoStorage {

    private final Path root;

    public FileStorageService(@Value("${app.storage.location}") String location) throws IOException {
        this.root = Paths.get(location).toAbsolutePath().normalize();
        Files.createDirectories(root);
    }

    public String store(MultipartFile file) throws IOException {
        String filename = validatedFilename(file);
        Path target = resolveInsideRoot(filename);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
        return filename;
    }

    public Resource load(String filename) throws MalformedURLException {
        Path file = resolveInsideRoot(filename);
        Resource resource = new UrlResource(file.toUri());
        if (!resource.exists() || !resource.isReadable()) {
            throw new StorageFileNotFoundException(filename);
        }
        return resource;
    }

    public void delete(String filename) throws IOException {
        if (filename == null) {
            return;
        }
        Files.deleteIfExists(resolveInsideRoot(filename));
    }

    private Path resolveInsideRoot(String filename) {
        Path target = root.resolve(filename).normalize();
        if (!root.equals(target.getParent())) {
            throw new StorageException("Ungültiger Dateipfad");
        }
        return target;
    }

}
