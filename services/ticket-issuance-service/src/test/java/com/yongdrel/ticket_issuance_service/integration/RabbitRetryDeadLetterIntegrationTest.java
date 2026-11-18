
package com.yongdrel.ticket_issuance_service.integration;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.amqp.rabbit.listener.api.ChannelAwareMessageListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "app.payment.listener.enabled=false",
        "app.outbox.dispatcher.enabled=false"
})
class RabbitRetryDeadLetterIntegrationTest {

    @Autowired
    private AmqpAdmin admin;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    @Qualifier("rabbitListenerContainerFactory")
    private SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory;

    // Read the effective Spring Boot configuration.
    @Autowired
    private Environment environment;

    @Test
    void shouldRetryThreeTimesAndDeadLetterFailedMessage() {

        String suffix = UUID.randomUUID().toString();

        String sourceExchange = "test.retry.exchange." + suffix;
        String sourceQueue = "test.retry.queue." + suffix;
        String deadExchange = "test.retry.dlx." + suffix;
        String deadQueue = "test.retry.dlq." + suffix;

        String routingKey = "payment.confirmed";
        String deadRoutingKey = "payment.confirmed.failed";

        AtomicInteger attempts = new AtomicInteger();
        SimpleMessageListenerContainer container = null;

        try {
            // 1. Create temporary exchanges.
            DirectExchange exchange =
                    new DirectExchange(sourceExchange, false, true);

            DirectExchange dlx =
                    new DirectExchange(deadExchange, false, true);

            admin.declareExchange(exchange);
            admin.declareExchange(dlx);

            // 2. Create temporary queues.
            Queue queue = QueueBuilder.nonDurable(sourceQueue)
                    .withArgument("x-dead-letter-exchange", deadExchange)
                    .withArgument(
                            "x-dead-letter-routing-key",
                            deadRoutingKey
                    )
                    .build();

            Queue dlq = QueueBuilder.nonDurable(deadQueue).build();

            admin.declareQueue(queue);
            admin.declareQueue(dlq);

            // 3. Bind source queue.
            admin.declareBinding(
                    BindingBuilder.bind(queue)
                            .to(exchange)
                            .with(routingKey)
            );

            // 4. Bind dead-letter queue.
            admin.declareBinding(
                    BindingBuilder.bind(dlq)
                            .to(dlx)
                            .with(deadRoutingKey)
            );

            // 5. Print the effective Spring Boot retry configuration.
            String maxAttempts = environment.getProperty(
                    "spring.rabbitmq.listener.simple.retry.max-attempts"
            );

            String retryEnabled = environment.getProperty(
                    "spring.rabbitmq.listener.simple.retry.enabled"
            );

            String requeueRejected = environment.getProperty(
                    "spring.rabbitmq.listener.simple.default-requeue-rejected"
            );

            System.out.println(
                    "============================================"
            );
            System.out.println(
                    "RETRY CONFIGURATION:"
            );
            System.out.println(
                    "Retry enabled: " + retryEnabled
            );
            System.out.println(
                    "Max attempts: " + maxAttempts
            );
            System.out.println(
                    "Default requeue rejected: " + requeueRejected
            );
            System.out.println(
                    "============================================"
            );

            // 6. Use Spring Boot's configured listener factory.
            container = rabbitListenerContainerFactory
                    .createListenerContainer();

            container.setQueueNames(sourceQueue);

            // 7. Simulate a listener that always fails.
            container.setMessageListener(
                    (ChannelAwareMessageListener) (message, channel) -> {

                        int attempt = attempts.incrementAndGet();

                        System.out.println(
                                "RETRY TEST: attempt=" + attempt
                                + ", redelivered="
                                + message.getMessageProperties().isRedelivered()
                        );

                        throw new IllegalStateException(
                                "Simulated processing failure"
                        );
                    }
            );

            container.start();

            // 8. Publish a message to the temporary exchange.
            String payload = "test-payment-" + suffix;

            rabbitTemplate.convertAndSend(
                    sourceExchange,
                    routingKey,
                    payload
            );

            // 9. Wait for the failed message to reach the DLQ.
            Message deadLetter = null;

            long deadline = System.currentTimeMillis() + 15000;

            while (System.currentTimeMillis() < deadline) {

                deadLetter = rabbitTemplate.receive(deadQueue, 500);

                if (deadLetter != null) {
                    break;
                }
            }

            // 10. Verify dead-letter delivery.
            assertNotNull(
                    deadLetter,
                    "Failed message should reach the dead-letter queue"
            );

            // 11. Verify original message content.
            assertEquals(
                    payload,
                    rabbitTemplate.getMessageConverter()
                            .fromMessage(deadLetter)
            );

            // 12. Print the actual number of attempts.
            System.out.println(
                    "ACTUAL LISTENER ATTEMPTS: " + attempts.get()
            );

            // 13. Verify expected retry attempts.
            assertEquals(
                    3,
                    attempts.get(),
                    "Listener should execute exactly three times"
            );

            System.out.println(
                    "SUCCESS: Three attempts and dead-letter delivery verified"
            );

        } finally {

            // 14. Stop temporary listener.
            if (container != null) {
                container.stop();
            }

            // 15. Delete only temporary test resources.
            admin.deleteQueue(sourceQueue);
            admin.deleteQueue(deadQueue);

            admin.deleteExchange(sourceExchange);
            admin.deleteExchange(deadExchange);
        }
    }
}
