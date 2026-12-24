package com.novasys.school.driver.service;

import com.novasys.school.driver.exception.DriverException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadRulesTests {

    private static MultipartFile file(String name, String contentType, int sizeBytes) {
        return new MockMultipartFile("file", name, contentType, new byte[sizeBytes]);
    }

    private static MultipartFile image(String name, String contentType) {
        return file(name, contentType, 1024);
    }

    @Test
    void acceptsTheOrdinaryPhotoFormats() {
        assertThatCode(() -> UploadRules.checkPhoto(image("a.jpg", "image/jpeg"), ".jpg"))
                .doesNotThrowAnyException();
        assertThatCode(() -> UploadRules.checkPhoto(image("a.png", "image/png"), ".png"))
                .doesNotThrowAnyException();
        assertThatCode(() -> UploadRules.checkPhoto(image("a.webp", "image/webp"), ".webp"))
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsAPdfAsADocumentButNotAsAPhoto() {
        MultipartFile pdf = image("licence.pdf", "application/pdf");

        assertThatCode(() -> UploadRules.checkDocument(pdf, ".pdf")).doesNotThrowAnyException();
        assertThatThrownBy(() -> UploadRules.checkPhoto(pdf, ".pdf"))
                .isInstanceOf(DriverException.class);
    }

    /**
     * The one that matters: /uploads/** is served without authentication, so an
     * SVG stored there could run script on the backend's own origin.
     */
    @Test
    void refusesSvgForBothPhotosAndDocuments() {
        MultipartFile svg = image("logo.svg", "image/svg+xml");

        assertThatThrownBy(() -> UploadRules.checkPhoto(svg, ".svg"))
                .isInstanceOf(DriverException.class);
        assertThatThrownBy(() -> UploadRules.checkDocument(svg, ".svg"))
                .isInstanceOf(DriverException.class);
    }

    @Test
    void refusesAnSvgThatClaimsToBeAPngButKeepsItsExtension() {
        assertThatThrownBy(() -> UploadRules.checkPhoto(image("sneaky.svg", "image/png"), ".svg"))
                .isInstanceOf(DriverException.class);
    }

    @Test
    void refusesExecutableAndScriptExtensions() {
        for (String name : new String[] {"run.exe", "run.sh", "page.html", "shell.jsp"}) {
            String extension = name.substring(name.lastIndexOf('.'));
            assertThatThrownBy(() -> UploadRules.checkPhoto(image(name, "image/png"), extension))
                    .as("extension %s", extension)
                    .isInstanceOf(DriverException.class);
        }
    }

    @Test
    void refusesAFileWithNoExtension() {
        assertThatThrownBy(() -> UploadRules.checkPhoto(image("noextension", "image/png"), ""))
                .isInstanceOf(DriverException.class);
    }

    @Test
    void refusesAFileOverTheSizeLimit() {
        MultipartFile tooBig = file("big.png", "image/png", (int) UploadRules.MAX_BYTES + 1);

        assertThatThrownBy(() -> UploadRules.checkPhoto(tooBig, ".png"))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("too large");
    }

    @Test
    void refusesAnEmptyFile() {
        assertThatThrownBy(() -> UploadRules.checkPhoto(file("empty.png", "image/png", 0), ".png"))
                .isInstanceOf(DriverException.class)
                .hasMessageContaining("required");
    }

    @Test
    void everyRefusalIsABadRequestSoTheAppCanShowTheMessage() {
        DriverException thrown = org.junit.jupiter.api.Assertions.assertThrows(
                DriverException.class,
                () -> UploadRules.checkPhoto(image("logo.svg", "image/svg+xml"), ".svg"));

        assertThat(thrown.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
