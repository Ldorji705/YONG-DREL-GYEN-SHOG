package com.yongdrel.payment_proof_service.application.service;

import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofEntity;
import com.yongdrel.payment_proof_service.adapter.out.persistence.PaymentProofRepository;
import com.yongdrel.payment_proof_service.adapter.out.tenant.TenantOwnershipClient;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort;
import com.yongdrel.payment_proof_service.application.port.OrderOwnershipPort.OrderDetails;
import com.yongdrel.payment_proof_service.domain.model.ProofStatus;
import com.yongdrel.payment_proof_service.storage.PrivateProofStorage;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class PaymentProofService {
    private final PaymentProofRepository proofs;
    private final OrderOwnershipPort orders;
    private final TenantOwnershipClient tenantOwnership;
    private final PrivateProofStorage storage;
    private final TransactionTemplate uploadTransaction;
    private final long maxBytes;

    public PaymentProofService(PaymentProofRepository proofs, OrderOwnershipPort orders,
            TenantOwnershipClient tenantOwnership, PrivateProofStorage storage,
            PlatformTransactionManager transactionManager,
            @Value("${app.upload.max-bytes:5242880}") long maxBytes) {
        this.proofs = proofs;
        this.orders = orders;
        this.tenantOwnership = tenantOwnership;
        this.storage = storage;
        this.maxBytes = maxBytes;
        uploadTransaction = new TransactionTemplate(transactionManager);
        uploadTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public PaymentProofEntity submit(UUID orderId, UUID buyerId, String key, MultipartFile file) {
        if (key == null || key.isBlank() || key.length() > 128 || file == null || file.isEmpty()
                || file.getSize() > maxBytes) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid proof upload");
        }
        OrderDetails order = trustedOrder(orderId);
        if (!buyerId.equals(order.userId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found");
        }
        if (!"AWAITING_PAYMENT".equals(order.status()) && !"AWAITING_VERIFICATION".equals(order.status())) {
            throw orderIneligible();
        }
        String mime = signature(file);
        String checksum = checksum(file);
        var existing = proofs.findByTenantIdAndUserIdAndIdempotencyKey(order.tenantId(), buyerId, key);
        if (existing.isPresent()) {
            return replay(existing.get(), order, checksum);
        }
        if (!"AWAITING_PAYMENT".equals(order.status())) {
            throw orderIneligible();
        }

        String extension = switch (mime) {
            case "application/pdf" -> ".pdf";
            case "image/png" -> ".png";
            default -> ".jpg";
        };
        try {
            return uploadTransaction.execute(transaction -> {
                PrivateProofStorage.StoredFile saved = storage.save(file, extension);
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status == STATUS_ROLLED_BACK) {
                            storage.discardNewUpload(saved);
                        }
                    }
                });
                return proofs.saveAndFlush(new PaymentProofEntity(orderId, buyerId, order.tenantId(),
                        key, saved.key(), safeName(file.getOriginalFilename()), mime, checksum));
            });
        } catch (DataIntegrityViolationException ex) {
            if (!(ex.getCause() instanceof ConstraintViolationException violation)
                    || violation.getConstraintName() == null
                    || !(violation.getConstraintName().equals("uk_proof_idempotency")
                    || violation.getConstraintName().endsWith(".uk_proof_idempotency"))) {
                throw ex;
            }
            var winner = proofs.findByTenantIdAndUserIdAndIdempotencyKey(order.tenantId(), buyerId, key)
                    .orElseThrow(() -> ex);
            return replay(winner, order, checksum);
        }
    }

    @Transactional
    public PaymentProofEntity verify(UUID id, UUID organizerId, String token, boolean accept) {
        PaymentProofEntity proof = proofs.findForUpdate(id).orElseThrow(PaymentProofService::proofNotFound);
        authorize(proof, organizerId, true, token);
        ProofStatus decision = accept ? ProofStatus.ACCEPTED : ProofStatus.REJECTED;
        if (proof.getStatus() == decision) {
            return proof;
        }
        if (proof.getStatus() != ProofStatus.SUBMITTED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Proof was already reviewed");
        }
        if (accept) {
            proof.accept();
        } else {
            proof.reject();
        }
        return proof;
    }

    public PaymentProofEntity verifyMetadata(UUID id) {
        return proofs.findById(id).orElseThrow(PaymentProofService::proofNotFound);
    }

    public boolean verifyReference(UUID order, UUID tenant, String reference) {
        return proofs.findByOrderIdAndTenantIdAndIdempotencyKey(order, tenant, reference)
                .map(proof -> proof.getStatus() != ProofStatus.REJECTED).orElse(false);
    }

    public byte[] read(UUID id, UUID callerId, boolean organizer, String token) {
        PaymentProofEntity proof = verifyMetadata(id);
        authorize(proof, callerId, organizer, token);
        return storage.read(proof.getStorageKey());
    }

    private void authorize(PaymentProofEntity proof, UUID callerId, boolean organizer, String token) {
        if (!organizer && !callerId.equals(proof.getUserId())) {
            throw proofNotFound();
        }
        OrderDetails order = trustedOrder(proof.getOrderId());
        if (!proof.getTenantId().equals(order.tenantId()) || !proof.getUserId().equals(order.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Proof access denied");
        }
        if (organizer) {
            tenantOwnership.requireOwnership(order.tenantId(), callerId, token);
        }
    }

    private OrderDetails trustedOrder(UUID orderId) {
        OrderDetails order = orders.find(orderId);
        if (order == null || !orderId.equals(order.orderId()) || order.userId() == null
                || order.tenantId() == null || order.status() == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Trusted order unavailable");
        }
        return order;
    }

    private static PaymentProofEntity replay(PaymentProofEntity proof, OrderDetails order, String checksum) {
        if (!order.orderId().equals(proof.getOrderId()) || !order.tenantId().equals(proof.getTenantId())
                || !order.userId().equals(proof.getUserId()) || !checksum.equals(proof.getChecksum())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Proof idempotency key already used");
        }
        return proof;
    }

    private static ResponseStatusException orderIneligible() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "Order cannot accept a payment proof");
    }

    private static ResponseStatusException proofNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Proof not found");
    }

    private static String signature(MultipartFile file) {
        try (InputStream input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(8);
            if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50
                    && bytes[2] == 0x4e && bytes[3] == 0x47) {
                return "image/png";
            }
            if (bytes.length >= 3 && bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff) {
                return "image/jpeg";
            }
            if ("%PDF".equals(new String(bytes, 0, Math.min(4, bytes.length), StandardCharsets.US_ASCII))) {
                return "application/pdf";
            }
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unreadable proof");
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported file signature");
    }

    private static String checksum(MultipartFile file) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file.getBytes()));
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Proof checksum failed");
        }
    }

    private static String safeName(String name) {
        if (name == null || name.isBlank()) {
            return "proof";
        }
        String filename = Paths.get(name).getFileName().toString();
        return filename.length() > 255 ? filename.substring(0, 255) : filename;
    }
}
