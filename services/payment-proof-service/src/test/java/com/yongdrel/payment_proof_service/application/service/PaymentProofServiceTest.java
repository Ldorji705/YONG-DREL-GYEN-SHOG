package com.yongdrel.payment_proof_service.application.service;

import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofEntity;
import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofRepository;
import com.yongdrel.payment_proof_service.adapter.out.tenant.TenantOwnershipClient;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort.OrderDetails;
import com.yongdrel.payment_proof_service.storage.PrivateProofStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentProofServiceTest {
    @Mock PaymentProofRepository proofs;
    @Mock OrderOwnershipPort orders;
    @Mock TenantOwnershipClient tenantOwnership;
    @Mock PrivateProofStorage storage;
    @Mock PlatformTransactionManager transactions;

    private final UUID order = UUID.randomUUID();
    private final UUID buyer = UUID.randomUUID();
    private final UUID tenant = UUID.randomUUID();
    private PaymentProofService service;

    @BeforeEach
    void setUp() {
        service = new PaymentProofService(proofs, orders, tenantOwnership, storage, transactions, 1024);
    }

    @Test
    void rejectsUnauthenticatedOrderDataAndCrossBuyerBeforeStorage() {
        when(orders.find(order)).thenReturn(null,
                new OrderDetails(order, UUID.randomUUID(), tenant, "AWAITING_PAYMENT"),
                new OrderDetails(UUID.randomUUID(), buyer, tenant, "AWAITING_PAYMENT"));

        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> service.submit(order, buyer, "key", pdf("a")));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.submit(order, buyer, "key", pdf("a")));
        assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> service.submit(order, buyer, "key", pdf("a")));
        verifyNoInteractions(proofs, storage);
    }

    @Test
    void rejectsIneligibleOrdersAndInvalidSignature() {
        when(orders.find(order)).thenReturn(
                new OrderDetails(order, buyer, tenant, "FAILED"),
                new OrderDetails(order, buyer, tenant, "CONFIRMED"),
                new OrderDetails(order, buyer, tenant, "AWAITING_PAYMENT"));

        assertStatus(HttpStatus.CONFLICT, () -> service.submit(order, buyer, "key", pdf("x")));
        assertStatus(HttpStatus.CONFLICT, () -> service.submit(order, buyer, "key", pdf("x")));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.submit(order, buyer, "key", new MockMultipartFile(
                "file", "x.png", "image/png", new byte[]{1})));
        verifyNoInteractions(proofs, storage);
    }

    @Test
    void replayRequiresMatchingContentAndOrder() throws Exception {
        MockMultipartFile original = pdf("original");
        String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(original.getBytes()));
        var existing = new PaymentProofEntity(order, buyer, tenant, "key", "original.pdf",
                "original.pdf", "application/pdf", checksum);
        when(orders.find(order)).thenReturn(new OrderDetails(order, buyer, tenant, "AWAITING_VERIFICATION"));
        when(proofs.findByTenantIdAndUserIdAndIdempotencyKey(tenant, buyer, "key"))
                .thenReturn(Optional.of(existing));

        assertSame(existing, service.submit(order, buyer, "key", original));
        assertStatus(HttpStatus.CONFLICT, () -> service.submit(order, buyer, "key", pdf("changed")));
        UUID different = UUID.randomUUID();
        when(orders.find(different)).thenReturn(new OrderDetails(different, buyer, tenant, "AWAITING_PAYMENT"));
        assertStatus(HttpStatus.CONFLICT, () -> service.submit(different, buyer, "key", original));
        assertStatus(HttpStatus.CONFLICT, () -> service.submit(order, buyer, "fresh-key", original));
        verifyNoInteractions(storage, transactions);
    }

    @Test
    void downloadDeniesWrongBuyerAndMismatchedTrustedTenantBeforeReading() {
        var existing = new PaymentProofEntity(order, buyer, tenant, "key", "original.pdf",
                "original.pdf", "application/pdf", "checksum");
        when(proofs.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(orders.find(order)).thenReturn(new OrderDetails(order, buyer, UUID.randomUUID(), "CONFIRMED"));

        assertStatus(HttpStatus.NOT_FOUND, () -> service.read(existing.getId(), UUID.randomUUID(), false, ""));
        assertStatus(HttpStatus.FORBIDDEN, () -> service.read(existing.getId(), buyer, false, ""));
        verifyNoInteractions(storage, tenantOwnership);
    }

    static MockMultipartFile pdf(String suffix) {
        return new MockMultipartFile("file", "proof.pdf", "application/pdf",
                ("%PDF-1.4\n" + suffix).getBytes(StandardCharsets.UTF_8));
    }

    private static void assertStatus(HttpStatus status, Runnable action) {
        assertEquals(status, assertThrows(ResponseStatusException.class, action::run).getStatusCode());
    }
}
