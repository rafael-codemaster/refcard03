package ch.bbw.trips.storage;

import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import java.io.IOException;

@Service
@Profile("s3")
public class S3PhotoStorage extends PhotoStorage {
    private final S3Client client = S3Client.create();
    private final String bucket;

    public S3PhotoStorage(@Value("${app.storage.bucket}") String bucket) {
        this.bucket = bucket;
    }

    @Override
    public String store(MultipartFile file) throws IOException {
        String filename = validatedFilename(file);
        try (var stream = file.getInputStream()) {
            client.putObject(r -> r.bucket(bucket).key(key(filename)).contentType(file.getContentType()),
                    RequestBody.fromInputStream(stream, file.getSize()));
        }
        return filename;
    }

    @Override
    public Resource load(String filename) {
        try {
            var data = client.getObjectAsBytes(r -> r.bucket(bucket).key(key(filename)));
            return new ByteArrayResource(data.asByteArray());
        } catch (NoSuchKeyException e) {
            throw new StorageFileNotFoundException(filename);
        }
    }

    @Override
    public void delete(String filename) {
        if (filename != null) {
            client.deleteObject(r -> r.bucket(bucket).key(key(filename)));
        }
    }

    private String key(String filename) {
        if (!filename.matches("[a-zA-Z0-9_-]+\\.(jpg|jpeg|png|webp)")) {
            throw new StorageException("Ungültiger Dateiname");
        }
        return "photos/" + filename;
    }

    @PreDestroy
    void close() {
        client.close();
    }
}
