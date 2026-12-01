package com.yongdrel.order_service.adapter.out.inventory;
import com.yongdrel.order_service.application.port.TicketInventoryPort;
import org.springframework.beans.factory.annotation.Value; import org.springframework.stereotype.Component; import org.springframework.web.client.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
@Component public class HttpTicketInventoryAdapter implements TicketInventoryPort{
 private final RestClient client; private final String key;
 public HttpTicketInventoryAdapter(RestClient.Builder b,@Value("${app.services.inventory-url}")String url,@Value("${app.internal.inventory-api-key}")String key){if(key==null||key.isBlank())throw new IllegalStateException("Inventory trust key required");client=b.clone().baseUrl(url).build();this.key=key;}
 @Override
 public Reservation reservationForBuyer(UUID id, UUID buyerId) {
     try {
         return client.get().uri("/internal/ticket-inventory/reservations/{id}/buyer-lookup", id)
                 .header("X-Internal-API-Key", key)
                 .header("X-User-Id", buyerId.toString())
                 .retrieve().body(Reservation.class);
     } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.NotFound ex) {
         throw new ResponseStatusException(
                 HttpStatus.NOT_FOUND, "Reservation not found");
     } catch (RestClientException ex) {
         throw new ResponseStatusException(
                 HttpStatus.SERVICE_UNAVAILABLE, "Trusted reservation unavailable");
     }
 }
 public void release(UUID id,UUID tenant){client.post().uri("/internal/ticket-inventory/reservations/{id}/release",id).header("X-Internal-API-Key",key).header("X-Tenant-Id",tenant.toString()).retrieve().toBodilessEntity();}
}
