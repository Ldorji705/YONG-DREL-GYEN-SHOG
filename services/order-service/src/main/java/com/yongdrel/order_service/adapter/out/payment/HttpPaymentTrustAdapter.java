package com.yongdrel.order_service.adapter.out.payment;
import com.yongdrel.order_service.application.port.PaymentTrustPort;
import org.springframework.beans.factory.annotation.Value; import org.springframework.stereotype.Component; import org.springframework.web.client.*;
import java.util.UUID;
@Component public class HttpPaymentTrustAdapter implements PaymentTrustPort{
 private final RestClient client; private final RestClient proofClient; private final String key;
 public HttpPaymentTrustAdapter(RestClient.Builder b,@Value("${app.services.payment-url}")String url,@Value("${app.services.payment-proof-url}")String proofUrl,@Value("${app.internal.payment-api-key}")String key){if(key==null||key.isBlank())throw new IllegalStateException("Payment trust key required");client=b.baseUrl(url).build();proofClient=b.baseUrl(proofUrl).build();this.key=key;}
 public boolean verifyProof(UUID order,UUID tenant,String ref){try{return Boolean.TRUE.equals(proofClient.get().uri(u->u.path("/internal/payment-proofs/verify-reference").queryParam("orderId",order).queryParam("tenantId",tenant).queryParam("reference",ref).build()).header("X-Internal-API-Key",key).retrieve().body(Boolean.class));}catch(RestClientException e){return false;}}
 public boolean approved(UUID order,UUID tenant){try{return Boolean.TRUE.equals(client.get().uri(u->u.path("/internal/payments/orders/{id}/approval").queryParam("tenantId",tenant).build(order)).header("X-Internal-API-Key",key).retrieve().body(Boolean.class));}catch(RestClientException e){return false;}}
 private record Proof(UUID orderId,UUID tenantId,String proofReference){}
}
