package com.novasys.school.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration
public class UploadsWebConfig implements WebMvcConfigurer {

    private final String uploadsRoot;

    public UploadsWebConfig(
            @Value("${novasys.uploads.root:uploads}") String uploadsRoot) {
        String uri = Paths.get(uploadsRoot).toAbsolutePath().toUri().toString();
        this.uploadsRoot = uri.endsWith("/") ? uri : uri + "/";
    }

    /**
     * Only the photo folders are public. Parents are meant to see a driver's
     * face and their vehicle, and those URLs are handed out by the API.
     *
     * <p>Verification documents are deliberately NOT served here. They hold
     * NIC, licence and police clearance scans, and this handler sits on the
     * open chain, so anything under it can be opened without signing in.
     * DriverVerificationController serves them instead, behind the driver JWT
     * chain, so only the owning driver can fetch their own file.
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/driver-photos/**")
                .addResourceLocations(uploadsRoot + "driver-photos/");
        registry.addResourceHandler("/uploads/vehicle-photos/**")
                .addResourceLocations(uploadsRoot + "vehicle-photos/");
    }
}
