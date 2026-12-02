package com.yongdrel.fairness_verification_service.adapter.in.web;

import com.yongdrel.fairness_verification_service.function.FairnessFunction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FairnessVerificationHttpControllerTest {
    @Test
    void delegatesEvidenceToFunction() {
        var expected = new FairnessFunction.VerificationResult("VERIFIED", List.of());
        var controller = new FairnessVerificationHttpController(evidence -> expected);
        var evidence = new FairnessFunction.DrawEvidence(
                UUID.randomUUID(), UUID.randomUUID(), "commit", "seed", "rng",
                "snapshot", List.of("ticket"), "version", List.of("ticket"));

        assertEquals(expected, controller.verify(evidence));
    }
}
