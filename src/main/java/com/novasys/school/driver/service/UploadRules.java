package com.novasys.school.driver.service;

import com.novasys.school.driver.exception.DriverException;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * What the driver endpoints accept as an uploaded file.
 *
 * The extension is the control that matters, not the declared content type: a
 * caller can claim any content type, but UploadsWebConfig serves these files
 * from disk and the browser decides how to treat them from the stored
 * extension. Allowing .svg would let an uploaded file run script on the
 * backend's origin, since /uploads/** is served without authentication.
 */
final class UploadRules {

    static final long MAX_BYTES = 5L * 1024 * 1024;

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    private static final Set<String> DOCUMENT_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "pdf");
    private static final Set<String> DOCUMENT_TYPES =
            Set.of("image/jpeg", "image/png", "image/webp", "application/pdf");

    private UploadRules() {
    }

    /** Photos: JPG, PNG or WebP only. */
    static void checkPhoto(MultipartFile file, String extension) {
        check(file, extension, IMAGE_EXTENSIONS, IMAGE_TYPES, "a JPG, PNG or WebP image");
    }

    /** Verification documents: the photo formats, plus PDF. */
    static void checkDocument(MultipartFile file, String extension) {
        check(file, extension, DOCUMENT_EXTENSIONS, DOCUMENT_TYPES, "a JPG, PNG, WebP or PDF file");
    }

    private static void check(MultipartFile file, String extension,
                              Set<String> allowedExtensions, Set<String> allowedTypes,
                              String allowedDescription) {
        if (file == null || file.isEmpty()) {
            throw new DriverException("File is required.", HttpStatus.BAD_REQUEST);
        }
        if (file.getSize() > MAX_BYTES) {
            throw new DriverException(
                    "File is too large. The limit is " + (MAX_BYTES / (1024 * 1024)) + " MB.",
                    HttpStatus.BAD_REQUEST);
        }

        String bare = extension.startsWith(".") ? extension.substring(1) : extension;
        if (!allowedExtensions.contains(bare.toLowerCase(Locale.ROOT))) {
            throw new DriverException("Upload " + allowedDescription + ".", HttpStatus.BAD_REQUEST);
        }

        String declared = Optional.ofNullable(file.getContentType()).orElse("")
                .split(";")[0].trim().toLowerCase(Locale.ROOT);
        if (!declared.isEmpty() && !allowedTypes.contains(declared)) {
            throw new DriverException("Upload " + allowedDescription + ".", HttpStatus.BAD_REQUEST);
        }
    }
}
