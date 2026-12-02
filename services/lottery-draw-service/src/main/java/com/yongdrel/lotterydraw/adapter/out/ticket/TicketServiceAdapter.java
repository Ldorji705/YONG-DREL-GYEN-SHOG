package com.yongdrel.lotterydraw.adapter.out.ticket;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort;
import com.yongdrel.lotterydraw.application.port.EligibleTicketPort.DrawMetadata;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@Component
public class TicketServiceAdapter implements EligibleTicketPort {
    private final RestClient tickets;
    private final RestClient orders;
    private final String ticketKey;
    private final String orderKey;

    public TicketServiceAdapter(RestClient.Builder builder,
            @Value("${app.services.ticket-url}") String ticketUrl,
            @Value("${app.internal.ticket-api-key}") String ticketKey,
            @Value("${app.services.order-url}") String orderUrl,
            @Value("${app.internal.order-api-key}") String orderKey) {
        tickets = builder.clone().baseUrl(ticketUrl).build();
        orders = builder.clone().baseUrl(orderUrl).build();
        this.ticketKey = ticketKey;
        this.orderKey = orderKey;
    }

    @Override
    public List<EligibleTicket> getEligibleTickets(UUID eventId) {
        if (ticketKey.isBlank() || orderKey.isBlank()) {
            throw unavailable("Ticket or Order credential is unavailable");
        }
        try {
            Candidate[] response = tickets.get().uri(uri -> uri.path("/internal/tickets/draw-candidates")
                    .queryParam("eventId", eventId).build())
                    .header("X-Internal-API-Key", ticketKey).retrieve().body(Candidate[].class);
            if (response == null) {
                throw unavailable("Ticket Service returned no candidate list");
            }
            Map<UUID, Optional<OrderDetails>> verifiedOrders = new HashMap<>();
            Set<UUID> ticketIds = new HashSet<>();
            Set<OrderTicketSlot> slots = new HashSet<>();
            List<EligibleTicket> eligible = new ArrayList<>();
            for (Candidate ticket : response) {
                if (ticket == null || ticket.ticketId() == null || ticket.userId() == null
                        || ticket.orderId() == null || !eventId.equals(ticket.eventId()) || ticket.ticketIndex() < 1
                        || !ticketIds.add(ticket.ticketId())
                        || !slots.add(new OrderTicketSlot(ticket.orderId(), ticket.ticketIndex()))) {
                    throw unavailable("Ticket Service returned an invalid candidate");
                }
                var order = verifiedOrders.computeIfAbsent(ticket.orderId(), this::findOrder);
                if (order.isEmpty() || !"CONFIRMED".equals(order.get().status())) {
                    continue;
                }
                OrderDetails trusted = order.get();
                if (!eventId.equals(trusted.eventId()) || !ticket.userId().equals(trusted.userId())
                        || ticket.ticketIndex() > trusted.quantity()) {
                    throw unavailable("Issued ticket conflicts with its confirmed order");
                }
                eligible.add(new EligibleTicket(ticket.ticketId(), ticket.userId()));
            }
            return List.copyOf(eligible);
        } catch (RestClientException ex) {
            throw unavailable("Ticket or Order Service request failed");
        }
    }

    @Override
    public List<UUID> getUserEventIds(UUID userId) {
        requireTicketKey();
        try {
            UUID[] eventIds = tickets.get()
                    .uri(uri -> uri.path("/internal/tickets/user-events")
                            .queryParam("userId", userId).build())
                    .header("X-Internal-API-Key", ticketKey).retrieve().body(UUID[].class);
            return eventIds == null ? List.of() : List.of(eventIds);
        } catch (RestClientException ex) {
            throw unavailable("Ticket Service request failed");
        }
    }

    @Override
    public Map<UUID, String> getTicketNumbers(Collection<UUID> ticketIds) {
        if (ticketIds.isEmpty() || ticketKey.isBlank()) return Map.of();
        try {
            TicketNumber[] numbers = tickets.get()
                    .uri(uri -> uri.path("/internal/tickets/numbers").queryParam("ids", ticketIds.toArray()).build())
                    .header("X-Internal-API-Key", ticketKey).retrieve().body(TicketNumber[].class);
            Map<UUID, String> result = new HashMap<>();
            if (numbers != null) {
                for (TicketNumber number : numbers) {
                    if (number != null && number.ticketId() != null && number.ticketNumber() != null) {
                        result.put(number.ticketId(), number.ticketNumber());
                    }
                }
            }
            return result;
        } catch (RestClientException ex) {
            return Map.of();
        }
    }

    @Override
    public void updateDrawMetadata(DrawMetadata metadata) {
        requireTicketKey();
        try {
            tickets.put().uri("/internal/tickets/draw-metadata")
                    .header("X-Internal-API-Key", ticketKey).body(metadata).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw unavailable("Ticket Service could not update draw metadata");
        }
    }

    private void requireTicketKey() {
        if (ticketKey.isBlank()) throw unavailable("Ticket credential is unavailable");
    }

    private Optional<OrderDetails> findOrder(UUID id) {
        try {
            OrderDetails result = orders.get().uri("/internal/orders/{id}/payment-details", id)
                    .header("X-Internal-API-Key", orderKey).retrieve().body(OrderDetails.class);
            if (result == null || !id.equals(result.orderId()) || result.status() == null) {
                throw unavailable("Order Service returned invalid details");
            }
            return Optional.of(result);
        } catch (HttpClientErrorException.NotFound ex) {
            return Optional.empty();
        }
    }

    private static ResponseStatusException unavailable(String message) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }

    private record Candidate(UUID ticketId, UUID orderId, UUID eventId, UUID userId, int ticketIndex) {}
    private record OrderTicketSlot(UUID orderId, int index) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TicketNumber(UUID ticketId, String ticketNumber) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record OrderDetails(UUID orderId, UUID eventId, UUID userId, String status, int quantity) {}
}
