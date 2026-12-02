package com.yongdrel.payment_service.messaging.notification;

import com.yongdrel.payment_service.adapter.out.persistence.PaymentEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PaymentNotificationPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);

    private PaymentEntity payment() {
        PaymentEntity payment = mock(PaymentEntity.class);
        when(payment.getId()).thenReturn(UUID.randomUUID());
        when(payment.getOrderId()).thenReturn(UUID.randomUUID());
        when(payment.getUserId()).thenReturn(UUID.randomUUID());
        when(payment.getLotteryEventId()).thenReturn(UUID.randomUUID());
        when(payment.getAmount()).thenReturn(new BigDecimal("150.00"));
        when(payment.getCurrency()).thenReturn("BTN");
        when(payment.getQuantity()).thenReturn(5);
        when(payment.getRejectionReason()).thenReturn("Amount did not arrive");
        return payment;
    }

    @AfterEach
    void clear() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void sendsOnlyAfterTheTransactionCommits() {
        TransactionSynchronizationManager.initSynchronization();
        new PaymentNotificationPublisher(rabbit, true).afterCommit(PaymentNotificationPublisher.Type.REJECTED, payment());
        verifyNoInteractions(rabbit);

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        var message = org.mockito.ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(PaymentNotificationPublisher.EXCHANGE), eq("payment.rejected"), message.capture());
        String body = new String(message.getValue().getBody(), StandardCharsets.UTF_8);
        assertTrue(body.contains("\"type\":\"REJECTED\""));
        assertTrue(body.contains("Amount did not arrive"));
    }

    @Test
    void neverBreaksThePaymentWorkflowWhenRabbitIsDown() {
        doThrow(new AmqpException("down")).when(rabbit).send(anyString(), anyString(), any(Message.class));
        assertDoesNotThrow(() -> new PaymentNotificationPublisher(rabbit, true)
                .afterCommit(PaymentNotificationPublisher.Type.APPROVED, payment()));
    }

    @Test
    void canBeSwitchedOff() {
        new PaymentNotificationPublisher(rabbit, false).afterCommit(PaymentNotificationPublisher.Type.APPROVED, payment());
        verifyNoInteractions(rabbit);
    }
}
