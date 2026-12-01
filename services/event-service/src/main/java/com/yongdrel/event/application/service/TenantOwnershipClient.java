package com.yongdrel.event.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
public class TenantOwnershipClient {

    private final RestClient client;

    public TenantOwnershipClient(
            @Value("${app.services.tenant.url}") String tenantUrl) {

        this.client = RestClient.builder()
                .baseUrl(tenantUrl)
                .build();
    }

    public void verifyOwnership(UUID tenantId, String bearerToken) {

        if (tenantId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Tenant ID is required");
        }

        try {
            client.get()
                    .uri("/api/tenants/{tenantId}", tenantId)
                    .headers(headers ->
                            headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .toBodilessEntity();

        } catch (RestClientResponseException ex) {

            if (ex.getStatusCode().value() == 404 ||
                ex.getStatusCode().value() == 403) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Tenant ownership verification failed");
            }

            if (ex.getStatusCode().value() == 401) {
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Tenant authentication failed");
            }

            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Tenant Service returned an error");
        } catch (org.springframework.web.client.ResourceAccessException ex) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Tenant Service unavailable");
        }
    }
}