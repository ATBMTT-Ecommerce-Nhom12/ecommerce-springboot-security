package com.thietbi247.backend.service;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Single place that validates an uploaded file before it reaches storage or an AI provider.
 *
 * <p>Nothing here trusts the client: the declared content type must be in an allow list, the
 * first bytes must match that type, the size is bounded, and the client supplied file name is
 * never used to build a path. Only a sanitized name is kept for logging.</p>
 */
@Component
public class FileSafety {

    /** 5 MB, mirrored by spring.servlet.multipart.max-file-size. */
    public static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    public static final Set<String> ALLOWED_IMAGE_TYPES =
            Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private static final Pattern CONTROL_AND_ZERO_WIDTH =
            Pattern.compile("[\\u200B-\\u200D\\uFEFF\\p{Cntrl}]");
    private static final Pattern PATH_SEPARATORS = Pattern.compile("[\\\\/]");

    /**
     * @return the sanitized file name, i.e. the last segment with control characters removed
     * @throws AppException with a 4xx code when the file must not be processed
     */
    public String requireImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.FILE_MISSING);
        }

        String name = safeName(file.getOriginalFilename());

        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new AppException(ErrorCode.FILE_TOO_LARGE);
        }

        String declared = file.getContentType() == null
                ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_IMAGE_TYPES.contains(declared)) {
            throw new AppException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        if (!contentMatches(declared, file)) {
            // The extension and the declared type claim one format while the bytes are another.
            throw new AppException(ErrorCode.FILE_TYPE_NOT_ALLOWED);
        }
        return name;
    }

    /** Keeps only the last path segment and strips control characters, so no "../" survives. */
    public String safeName(String original) {
        if (original == null || original.isBlank()) {
            throw new AppException(ErrorCode.FILE_NAME_INVALID);
        }
        if (PATH_SEPARATORS.matcher(original).find()) {
            // A browser never sends a separator in a file name. Reject instead of silently rewriting.
            throw new AppException(ErrorCode.FILE_NAME_INVALID);
        }
        String cleaned = CONTROL_AND_ZERO_WIDTH.matcher(original).replaceAll("").trim();
        if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..")
                || cleaned.length() > 200) {
            throw new AppException(ErrorCode.FILE_NAME_INVALID);
        }
        return cleaned;
    }

    private boolean contentMatches(String declared, MultipartFile file) {
        byte[] head;
        try (InputStream in = file.getInputStream()) {
            head = in.readNBytes(12);
        } catch (IOException e) {
            throw new AppException(ErrorCode.FILE_UNREADABLE);
        }
        return switch (declared) {
            case "image/png" -> startsWith(head, new int[]{0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case "image/jpeg" -> startsWith(head, new int[]{0xFF, 0xD8, 0xFF});
            case "image/gif" -> startsWith(head, new int[]{'G', 'I', 'F', '8'});
            case "image/webp" -> startsWith(head, new int[]{'R', 'I', 'F', 'F'})
                    && head.length >= 12 && new String(head, 8, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("WEBP");
            default -> false;
        };
    }

    private static boolean startsWith(byte[] head, int[] signature) {
        if (head.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((head[i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
