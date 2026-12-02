package com.yongdrel.fairness_verification_service.adapter.in.web;

import com.yongdrel.fairness_verification_service.function.FairnessFunction;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.function.Function;

@RestController
@RequestMapping("/api/functions/fairness")
public class FairnessVerificationHttpController {
    private final Function<FairnessFunction.DrawEvidence,
            FairnessFunction.VerificationResult> function;

    public FairnessVerificationHttpController(
            @Qualifier("verifyLotteryDraw")
            Function<FairnessFunction.DrawEvidence,
                    FairnessFunction.VerificationResult> function) {
        this.function = function;
    }

    @PostMapping(value = "/verify", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public FairnessFunction.VerificationResult verify(
            @RequestBody FairnessFunction.DrawEvidence evidence) {
        return function.apply(evidence);
    }
}
