package com.yongdrel.lotterydraw.adapter.out.user;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Resolves winner display names from the Auth Service. Names are best effort: failures return no names. */
@Component
public class UserDirectoryClient {
    private static final Logger log = LoggerFactory.getLogger(UserDirectoryClient.class);
    private final RestClient auth;
    private final String key;

    public UserDirectoryClient(RestClient.Builder builder,
            @Value("${app.services.auth-url}") String authUrl,
            @Value("${app.internal.user-contact-api-key:}") String key) {
        this.auth = builder.clone().baseUrl(authUrl).build();
        this.key = key;
    }

    public Map<UUID, UserName> names(Collection<UUID> ids) {
        if (ids.isEmpty() || key.isBlank()) return Map.of();
        try {
            List<UserName> found = auth.get()
                    .uri(uri -> uri.path("/internal/users/names").queryParam("ids", ids.toArray()).build())
                    .header("X-Internal-API-Key", key)
                    .retrieve().body(new ParameterizedTypeReference<>() {});
            return found == null ? Map.of()
                    : found.stream().collect(Collectors.toMap(UserName::id, Function.identity(), (a, b) -> a));
        } catch (RestClientException ex) {
            log.warn("Winner names unavailable: {}", ex.getMessage());
            return Map.of();
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserName(UUID id, String fullName, String email) {}
}
