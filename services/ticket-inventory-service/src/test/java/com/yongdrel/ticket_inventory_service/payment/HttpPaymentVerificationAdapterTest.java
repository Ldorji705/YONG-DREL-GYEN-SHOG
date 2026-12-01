package com.yongdrel.ticket_inventory_service.payment;

import com.yongdrel.ticket_inventory_service.adapter.out.payment.HttpPaymentVerificationAdapter;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.*;

class HttpPaymentVerificationAdapterTest {
    @Test
    void paymentVerificationFailsClosedWhenServerDoesNotRespond() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        CountDownLatch requestReceived = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        server.createContext("/", exchange -> {
            requestReceived.countDown();
            try {
                releaseHandler.await();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });

        server.start();
        try {
            var adapter = new HttpPaymentVerificationAdapter(RestClient.builder(),
                    "http://127.0.0.1:" + server.getAddress().getPort(), "isolated-test");
            assertTimeoutPreemptively(Duration.ofSeconds(7),
                    () -> assertFalse(adapter.verify(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())));
            assertEquals(0, requestReceived.getCount(), "The server should have received the verification request");
        } finally {
            releaseHandler.countDown();
            server.stop(0);
        }
    }
}
