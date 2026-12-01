
package com.yongdrel.ticket_inventory_service.adapter.in.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EventRabbitConfig {

    public static final String EXCHANGE = "yongdrel.events";
    public static final String QUEUE = "yongdrel.inventory.event-created";
    public static final String ROUTING_KEY = "event.created";

    public static final String DLX = "yongdrel.events.dlx";
    public static final String DLQ = "yongdrel.inventory.event-created.dlq";
    public static final String DLQ_ROUTING_KEY = "event.created.failed";

    @Bean
    public DirectExchange eventExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange eventDeadLetterExchange() {
        return new DirectExchange(DLX, true, false);
    }

    @Bean
    public Queue eventCreatedQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DLX)
                .deadLetterRoutingKey(DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue eventCreatedDeadLetterQueue() {
        return QueueBuilder.durable(DLQ).build();
    }

    @Bean
    public Binding eventCreatedBinding(
            Queue eventCreatedQueue,
            DirectExchange eventExchange
    ) {
        return BindingBuilder.bind(eventCreatedQueue)
                .to(eventExchange)
                .with(ROUTING_KEY);
    }

    @Bean
    public Binding eventCreatedDeadLetterBinding(
            Queue eventCreatedDeadLetterQueue,
            DirectExchange eventDeadLetterExchange
    ) {
        return BindingBuilder.bind(eventCreatedDeadLetterQueue)
                .to(eventDeadLetterExchange)
                .with(DLQ_ROUTING_KEY);
    }
}
