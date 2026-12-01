package com.yongdrel.payment_proof_service.adapter.out.tenant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Component
public class TenantOwnershipClient {
    private final RestClient client;

    public TenantOwnershipClient(RestClient.Builder builder,
            @Value("${app.services.tenant-url:${TENANT_SERVICE_URL:http://tenant-service:8083}}") String url) {
        client = builder.clone().baseUrl(url).build();
    }

    public void requireOwnership(UUID tenantId, UUID organizerId, String bearerToken) {
        try {
            TenantDetails tenant = client.get().uri("/api/tenants/{id}", tenantId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve().body(TenantDetails.class);
            if (tenant == null || !tenantId.equals(tenant.tenantId()) || tenant.ownerUserId() == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tenant ownership unavailable");
            }
            if (!organizerId.equals(tenant.ownerUserId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant ownership required");
            }
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tenant ownership required");
        } catch (RestClientException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Tenant ownership unavailable");
        }
    }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    private record TenantDetails(UUID tenantId, UUID ownerUserId) {}
}
