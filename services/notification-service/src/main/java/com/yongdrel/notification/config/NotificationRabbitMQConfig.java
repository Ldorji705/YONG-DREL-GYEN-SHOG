package com.yongdrel.notification.config;

import org.springframework.amqp.core.TopicExchange;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationRabbitMQConfig {

    public static final String TICKET_EXCHANGE =
            "yongdrel.ticket.exchange";

    public static final String TICKET_ISSUED_ROUTING_KEY =
            "ticket.issued";

    public static final String NOTIFICATION_QUEUE =
            "yongdrel.notification.ticket-issued.queue";

    public static final String DEAD_LETTER_EXCHANGE =
            "yongdrel.notification.dlx";

    public static final String DEAD_LETTER_QUEUE =
            "yongdrel.notification.ticket-issued.dlq";

    public static final String DEAD_LETTER_ROUTING_KEY =
            "notification.ticket-issued.dead";

    public static final String PAYMENT_NOTIFICATION_EXCHANGE =
            "yongdrel.notification.exchange";
    public static final String PAYMENT_QUEUE =
            "yongdrel.notification.payment.queue";
    public static final String PAYMENT_DLQ =
            "yongdrel.notification.payment.dlq";
    public static final String PAYMENT_DLQ_ROUTING_KEY =
            "notification.payment.dead";
    public static final String DRAW_QUEUE =
            "yongdrel.notification.draw.queue";
    public static final String DRAW_DLQ =
            "yongdrel.notification.draw.dlq";
    public static final String DRAW_DLQ_ROUTING_KEY =
            "notification.draw.dead";
    public static final String ORGANIZER_EXCHANGE =
            "yongdrel.organizer.exchange";
    public static final String ORGANIZER_APPROVED_ROUTING_KEY =
            "organizer.approved";
    public static final String ORGANIZER_APPROVED_QUEUE =
            "yongdrel.notification.organizer-approved.queue";
    public static final String ORGANIZER_APPROVED_DLQ =
            "yongdrel.notification.organizer-approved.dlq";
    public static final String ORGANIZER_APPROVED_DLQ_ROUTING_KEY =
            "notification.organizer-approved.dead";

    @Bean
    public DirectExchange notificationTicketExchange() {
        return new DirectExchange(TICKET_EXCHANGE, true, false);
    }

    @Bean
    public Queue notificationTicketIssuedQueue() {
        return QueueBuilder.durable(NOTIFICATION_QUEUE)
                .withArgument(
                        "x-dead-letter-exchange",
                        DEAD_LETTER_EXCHANGE
                )
                .withArgument(
                        "x-dead-letter-routing-key",
                        DEAD_LETTER_ROUTING_KEY
                )
                .build();
    }

    @Bean
    public Binding notificationTicketIssuedBinding() {
        return BindingBuilder
                .bind(notificationTicketIssuedQueue())
                .to(notificationTicketExchange())
                .with(TICKET_ISSUED_ROUTING_KEY);
    }

    @Bean
    public DirectExchange notificationDeadLetterExchange() {
        return new DirectExchange(
                DEAD_LETTER_EXCHANGE,
                true,
                false
        );
    }

    @Bean
    public Queue notificationDeadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding notificationDeadLetterBinding() {
        return BindingBuilder
                .bind(notificationDeadLetterQueue())
                .to(notificationDeadLetterExchange())
                .with(DEAD_LETTER_ROUTING_KEY);
    }

    @Bean
    public DirectExchange organizerApprovalExchange() {
        return new DirectExchange(ORGANIZER_EXCHANGE, true, false);
    }

    @Bean
    public Queue organizerApprovedQueue() {
        return QueueBuilder.durable(ORGANIZER_APPROVED_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", ORGANIZER_APPROVED_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding organizerApprovedBinding() {
        return BindingBuilder.bind(organizerApprovedQueue())
                .to(organizerApprovalExchange())
                .with(ORGANIZER_APPROVED_ROUTING_KEY);
    }

    @Bean
    public Queue organizerApprovedDeadLetterQueue() {
        return QueueBuilder.durable(ORGANIZER_APPROVED_DLQ).build();
    }

    @Bean
    public Binding organizerApprovedDeadLetterBinding() {
        return BindingBuilder.bind(organizerApprovedDeadLetterQueue())
                .to(notificationDeadLetterExchange())
                .with(ORGANIZER_APPROVED_DLQ_ROUTING_KEY);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory organizerApprovedListenerContainerFactory(
            ConnectionFactory connectionFactory
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(new JacksonJsonMessageConverter());
        return factory;
    }

    @Bean
    public TopicExchange paymentNotificationExchange() {
        return new TopicExchange(PAYMENT_NOTIFICATION_EXCHANGE, true, false);
    }

    @Bean
    public Queue paymentNotificationQueue() {
        return QueueBuilder.durable(PAYMENT_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", PAYMENT_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding paymentNotificationBinding() {
        return BindingBuilder.bind(paymentNotificationQueue()).to(paymentNotificationExchange()).with("payment.*");
    }

    @Bean
    public Queue paymentNotificationDeadLetterQueue() {
        return QueueBuilder.durable(PAYMENT_DLQ).build();
    }

    @Bean
    public Binding paymentNotificationDeadLetterBinding() {
        return BindingBuilder.bind(paymentNotificationDeadLetterQueue())
                .to(notificationDeadLetterExchange()).with(PAYMENT_DLQ_ROUTING_KEY);
    }

    @Bean
    public Queue drawNotificationQueue() {
        return QueueBuilder.durable(DRAW_QUEUE)
                .withArgument("x-dead-letter-exchange", DEAD_LETTER_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", DRAW_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Binding drawNotificationBinding() {
        return BindingBuilder.bind(drawNotificationQueue()).to(paymentNotificationExchange()).with("draw.*");
    }

    @Bean
    public Queue drawNotificationDeadLetterQueue() {
        return QueueBuilder.durable(DRAW_DLQ).build();
    }

    @Bean
    public Binding drawNotificationDeadLetterBinding() {
        return BindingBuilder.bind(drawNotificationDeadLetterQueue())
                .to(notificationDeadLetterExchange()).with(DRAW_DLQ_ROUTING_KEY);
    }

}
