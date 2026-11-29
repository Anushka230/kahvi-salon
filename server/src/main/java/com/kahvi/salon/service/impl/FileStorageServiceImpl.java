package com.kahvi.salon.service.impl;

import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.service.FileStorageService;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Service
public class FileStorageServiceImpl implements FileStorageService {

    private final Path root;
    private final long maxBytes;
    private final String baseUrl;

    public FileStorageServiceImpl(AppProperties.Upload props) {
        this.root = Path.of(props.dir()).toAbsolutePath().normalize();
        this.maxBytes = props.maxBytes() > 0 ? props.maxBytes() : 5L * 1024 * 1024;
        String b = props.publicBaseUrl() == null ? "" : props.publicBaseUrl();
        this.baseUrl = b.endsWith("/") ? b.substring(0, b.length() - 1) : b;
    }

    @Override
    public String storeImage(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BusinessRuleException("No file was uploaded");
        if (file.getSize() > maxBytes) throw new BusinessRuleException("Image must be smaller than " + (maxBytes / 1024 / 1024) + " MB");
        try {
            byte[] head = new byte[12];
            int n;
            try (InputStream in = file.getInputStream()) { n = in.readNBytes(head, 0, head.length); }
            String ext = detectExtension(head, n);   // content sniffing, not the client-supplied name/type
            if (ext == null) throw new BusinessRuleException("Only JPEG, PNG or WebP images are allowed");
            Files.createDirectories(root);
            String name = UUID.randomUUID() + "." + ext;
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, root.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
            return baseUrl + "/uploads/" + name;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String detectExtension(byte[] h, int n) {
        if (n >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return "jpg";
        if (n >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G') return "png";
        if (n >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F' && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return "webp";
        return null;
    }
}
