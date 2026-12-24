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

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadsRoot);
    }
}
