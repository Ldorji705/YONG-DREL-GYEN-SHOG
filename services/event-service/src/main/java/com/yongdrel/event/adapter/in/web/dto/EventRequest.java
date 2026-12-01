package com.yongdrel.event.adapter.in.web.dto;

import com.yongdrel.event.domain.model.EventStatus;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.UUID;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;

public record EventRequest(
        @NotNull UUID tenantId,
        @NotBlank @Size(max = 150) String title,
        @Size(max = 1000) String description,
        @NotNull EventStatus status,
        @NotNull LocalDateTime startDate,
        @NotNull LocalDateTime endDate,
        @NotNull @Min(1) Integer maxTickets,
        @NotNull
        @DecimalMin("0.01")
        @Digits(integer = 13, fraction = 2)
        BigDecimal ticketPrice,

        @NotNull
        @Pattern(regexp = "^[A-Z]{3}$")
        String currency
) {}