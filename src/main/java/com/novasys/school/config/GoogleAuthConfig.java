package com.novasys.school.config;

import com.google.api.client.googleapis.auth.oauth2.GooglePublicKeysManager;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Google's public signing keys, used to check the signature of Google ID tokens.
 *
 * Nothing is downloaded at startup: the keys are fetched from Google the first time a token is
 * checked, then cached for as long as Google says (usually several hours). Tests replace this bean
 * with test keys, so tests never call Google.
 */
@Configuration
public class GoogleAuthConfig {

    @Bean
    public GooglePublicKeysManager googlePublicKeysManager() {
        return new GooglePublicKeysManager(new NetHttpTransport(), GsonFactory.getDefaultInstance());
    }
}
