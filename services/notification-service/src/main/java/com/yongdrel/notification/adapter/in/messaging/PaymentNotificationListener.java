package com.yongdrel.notification.adapter.in.messaging;

import com.yongdrel.notification.adapter.in.messaging.event.PaymentNotificationEvent;
import com.yongdrel.notification.adapter.out.directory.PlatformDirectory;
import com.yongdrel.notification.application.service.NotificationApplicationService;
import com.yongdrel.notification.config.NotificationRabbitMQConfig;
import com.yongdrel.notification.domain.model.NotificationChannel;
import com.yongdrel.notification.domain.model.NotificationTemplate;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Proof submitted -> email the event's organizer. Approved / rejected -> email the student who paid.
 */
@Component
public class PaymentNotificationListener {
    private final NotificationApplicationService notifications;
    private final PlatformDirectory directory;
    private final String publicUrl;

    public PaymentNotificationListener(NotificationApplicationService notifications, PlatformDirectory directory,
            @Value("${app.public-url:http://localhost:3000}") String publicUrl) {
        this.notifications = notifications;
        this.directory = directory;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    @RabbitListener(queues = NotificationRabbitMQConfig.PAYMENT_QUEUE)
    public void handle(PaymentNotificationEvent event) {
        Objects.requireNonNull(event, "Payment notification is required");
        Objects.requireNonNull(event.notificationId(), "Notification ID is required");
        Objects.requireNonNull(event.orderId(), "Order ID is required");
        Objects.requireNonNull(event.lotteryEventId(), "Lottery event ID is required");

        var lottery = directory.event(event.lotteryEventId());
        Map<String, String> variables = new HashMap<>();
        variables.put("orderId", event.orderId().toString());
        variables.put("eventName", lottery.title() == null || lottery.title().isBlank() ? "your lottery" : lottery.title());
        if (event.amount() != null) {
            variables.put("amount", (event.currency() == null ? "" : event.currency() + " ") + event.amount().setScale(2));
        }

        UUID recipient;
        NotificationTemplate template;
        switch (event.type()) {
            case "PROOF_SUBMITTED" -> {
                recipient = UUID.fromString(lottery.organizerId());
                template = NotificationTemplate.PAYMENT_REVIEW_REQUESTED;
                variables.put("recipientName", "Organizer");
                variables.putIfAbsent("amount", "see the review page");
                variables.put("reviewUrl", publicUrl + "/organizer/payments/" + event.orderId());
            }
            case "APPROVED" -> {
                recipient = Objects.requireNonNull(event.buyerId(), "Buyer ID is required");
                template = NotificationTemplate.PAYMENT_APPROVED;
                variables.put("recipientName", "Student");
                variables.put("ticketsUrl", publicUrl + "/student/tickets");
            }
            case "REJECTED" -> {
                recipient = Objects.requireNonNull(event.buyerId(), "Buyer ID is required");
                template = NotificationTemplate.PAYMENT_REJECTED;
                variables.put("recipientName", "Student");
                variables.put("reason", event.reason() == null || event.reason().isBlank() ? "No reason was given." : event.reason());
                variables.put("lotteriesUrl", publicUrl + "/student/lotteries");
            }
            default -> throw new IllegalArgumentException("Unknown payment notification type " + event.type());
        }
        notifications.processNotification(recipient, template, event.notificationId(), NotificationChannel.EMAIL, variables);
    }
}
