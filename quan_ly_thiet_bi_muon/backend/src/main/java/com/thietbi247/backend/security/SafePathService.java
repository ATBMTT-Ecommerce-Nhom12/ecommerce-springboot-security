package com.thietbi247.backend.security;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import com.thietbi247.backend.security.SecurityAuditLogger.SecurityEventType;
import com.thietbi247.backend.security.SecurityAuditLogger.Severity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;

/**
 * Enforces canonical path normalization (Path.normalize()), root-directory
 * containment checks, and uploaded file validation to mitigate Path Traversal
 * (CWE-22) and unrestricted file upload (CWE-434).
 */
@Service
public class SafePathService {

    private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024L * 1024L;
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg", "gif", "webp");
    private static final Set<String> ALLOWED_IMAGE_CONTENT_TYPES = Set.of(
            "image/png", "image/jpeg", "image/gif", "image/webp"
    );

    private final Path allowedRootDir;
    private final SecurityAuditLogger securityAuditLogger;

    public SafePathService(
            @Value("${app.storage.base-dir:${java.io.tmpdir}/thietbi247-uploads}") String baseDir,
            SecurityAuditLogger securityAuditLogger) {
        this.allowedRootDir = Paths.get(baseDir).toAbsolutePath().normalize();
        this.securityAuditLogger = securityAuditLogger;
        try {
            Files.createDirectories(this.allowedRootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot initialize allowed storage root directory", e);
        }
    }

    public Path getAllowedRootDir() {
        return allowedRootDir;
    }

    /**
     * Resolves a user-supplied relative path against the allowed root directory,
     * normalizes it using {@link Path#normalize()}, and verifies strict root containment.
     */
    public Path resolveSafePath(String requestedPath) {
        return resolveSafePath(this.allowedRootDir, requestedPath);
    }

    public Path resolveSafePath(Path rootDir, String requestedPath) {
        Path normalizedRoot = rootDir.toAbsolutePath().normalize();

        if (requestedPath == null || requestedPath.isBlank()) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                    Severity.MEDIUM,
                    "Empty or blank file path rejected"
            );
            throw new AppException(ErrorCode.INVALID_FILE_PATH);
        }

        String trimmed = requestedPath.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        if (trimmed.indexOf('\0') >= 0
                || trimmed.contains("\\")
                || trimmed.contains("..")
                || trimmed.startsWith("/")
                || trimmed.contains(":")
                || lower.contains("%2e")
                || lower.contains("%2f")
                || lower.contains("%5c")
                || lower.contains("%00")) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                    Severity.HIGH,
                    "Rejected unsafe path characters or traversal token: " + trimmed
            );
            throw new AppException(ErrorCode.INVALID_FILE_PATH);
        }

        Path candidate;
        try {
            Path relative = Paths.get(trimmed);
            if (relative.isAbsolute()) {
                securityAuditLogger.logCurrentRequest(
                        SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                        Severity.HIGH,
                        "Absolute path rejected: " + trimmed
                );
                throw new AppException(ErrorCode.INVALID_FILE_PATH);
            }
            candidate = normalizedRoot.resolve(relative).normalize();
        } catch (InvalidPathException ex) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                    Severity.HIGH,
                    "Malformed path syntax rejected: " + trimmed
            );
            throw new AppException(ErrorCode.INVALID_FILE_PATH);
        }

        if (!candidate.startsWith(normalizedRoot) || candidate.equals(normalizedRoot)) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                    Severity.HIGH,
                    "Normalized path escaped allowed root directory: " + trimmed
            );
            throw new AppException(ErrorCode.INVALID_FILE_PATH);
        }

        if (Files.exists(candidate)) {
            try {
                Path realRoot = normalizedRoot.toRealPath();
                Path realCandidate = candidate.toRealPath();
                if (!realCandidate.startsWith(realRoot) || realCandidate.equals(realRoot)) {
                    securityAuditLogger.logCurrentRequest(
                            SecurityEventType.PATH_TRAVERSAL_ATTEMPT,
                            Severity.HIGH,
                            "Symlink target escaped allowed root directory: " + trimmed
                    );
                    throw new AppException(ErrorCode.INVALID_FILE_PATH);
                }
            } catch (IOException ex) {
                throw new AppException(ErrorCode.INVALID_FILE_PATH);
            }
        }

        return candidate;
    }

    /**
     * Validates an uploaded image file: path safety, extension whitelist,
     * size limit, MIME content type, and magic-byte header signature.
     */
    public String validateUploadedImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.MALICIOUS_FILE_UPLOAD,
                    Severity.MEDIUM,
                    "Empty file upload rejected"
            );
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }

        if (file.getSize() > MAX_IMAGE_SIZE_BYTES) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.MALICIOUS_FILE_UPLOAD,
                    Severity.MEDIUM,
                    "Oversized file upload rejected: bytes=" + file.getSize()
            );
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }

        String originalName = file.getOriginalFilename();
        Path safePath = resolveSafePath(originalName);
        String cleanFileName = safePath.getFileName().toString();

        String extension = extractExtension(cleanFileName);
        if (!ALLOWED_IMAGE_EXTENSIONS.contains(extension)) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.MALICIOUS_FILE_UPLOAD,
                    Severity.HIGH,
                    "Disallowed file extension rejected: " + cleanFileName
            );
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_IMAGE_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT))) {
            securityAuditLogger.logCurrentRequest(
                    SecurityEventType.MALICIOUS_FILE_UPLOAD,
                    Severity.HIGH,
                    "Disallowed MIME type rejected: " + contentType + " for file=" + cleanFileName
            );
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }

        try {
            byte[] bytes = file.getBytes();
            if (!matchesAllowedImageMagicBytes(bytes)) {
                securityAuditLogger.logCurrentRequest(
                        SecurityEventType.MALICIOUS_FILE_UPLOAD,
                        Severity.HIGH,
                        "File magic bytes do not match allowed image format: " + cleanFileName
                );
                throw new AppException(ErrorCode.INVALID_FILE_TYPE);
            }
        } catch (IOException ex) {
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }

        return cleanFileName;
    }

    private String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }

    private boolean matchesAllowedImageMagicBytes(byte[] bytes) {
        if (bytes == null || bytes.length < 4) {
            return false;
        }
        // PNG: 89 50 4E 47
        boolean isPng = (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50
                && bytes[2] == 0x4E
                && bytes[3] == 0x47;
        // JPEG: FF D8 FF
        boolean isJpeg = (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
        // GIF: 47 49 46 38
        boolean isGif = bytes[0] == 0x47
                && bytes[1] == 0x49
                && bytes[2] == 0x46
                && bytes[3] == 0x38;
        // WEBP: RIFF....WEBP
        boolean isWebp = bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';

        return isPng || isJpeg || isGif || isWebp;
    }
}
