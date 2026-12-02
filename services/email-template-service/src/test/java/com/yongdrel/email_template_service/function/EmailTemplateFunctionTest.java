package com.yongdrel.email_template_service.function;
import org.junit.jupiter.api.*;import java.util.*;import static org.junit.jupiter.api.Assertions.*;
class EmailTemplateFunctionTest{private final EmailTemplateFunction f=new EmailTemplateFunction();
 @Test void rendersEveryTemplate(){Map<String,Map<String,String>> all=Map.of("REGISTRATION_WELCOME",Map.of(),"ORGANIZER_APPROVED",Map.of("organizationName","CST Club"),"PAYMENT_PROOF_RECEIVED",Map.of("orderId","O1"),"PAYMENT_APPROVED",Map.of("orderId","O1"),"PAYMENT_REJECTED",Map.of("orderId","O1","reason","No match"),"PAYMENT_REVIEW_REQUESTED",Map.of("orderId","O1","eventName","Draw","amount","BTN 150.00","reviewUrl","http://x/r"),"TICKET_CONFIRMATION",Map.of("orderId","O1","eventName","Draw"),"LOTTERY_DRAW_ANNOUNCEMENT",Map.of("eventName","Draw"),"WINNER_NOTIFICATION",Map.of("eventName","Draw","prize","Gold"),"ORDER_EXPIRATION",Map.of("orderId","O1"));for(var e:all.entrySet()){var r=f.renderEmailTemplate().apply(new EmailTemplateFunction.EmailRequest(e.getKey(),"Name","en",e.getValue()));assertFalse(r.subject().isBlank());assertFalse(r.htmlBody().isBlank());assertFalse(r.plainTextBody().isBlank());}}
 @Test void escapesHtml(){var r=f.render(new EmailTemplateFunction.EmailRequest("REGISTRATION_WELCOME","<img>","en",Map.of()));assertTrue(r.htmlBody().contains("&lt;img&gt;"));assertFalse(r.htmlBody().contains("<img>"));}
 @Test void rejectsMissingVariable(){assertThrows(IllegalArgumentException.class,()->f.render(new EmailTemplateFunction.EmailRequest("PAYMENT_APPROVED","N","en",Map.of())));}
 @Test void rejectsSensitiveVariable(){assertThrows(IllegalArgumentException.class,()->f.render(new EmailTemplateFunction.EmailRequest("REGISTRATION_WELCOME","N","en",Map.of("jwt","x"))));} @Test void paymentEmailsExplainTheDecisionInPlainWords(){
  var review=f.render(new EmailTemplateFunction.EmailRequest("PAYMENT_REVIEW_REQUESTED","Organizer","en",Map.of("orderId","O1","eventName","National Day","amount","BTN 150.00","reviewUrl","http://localhost:3000/organizer/payments/O1")));
  assertTrue(review.plainTextBody().contains("http://localhost:3000/organizer/payments/O1"));
  assertTrue(review.plainTextBody().contains("National Day"));
  var rejected=f.render(new EmailTemplateFunction.EmailRequest("PAYMENT_REJECTED","Student","en",Map.of("orderId","O1","reason","Amount did not arrive","eventName","National Day")));
  assertTrue(rejected.plainTextBody().contains("Reason given: Amount did not arrive"));
  assertTrue(rejected.plainTextBody().contains("released"));
  var approved=f.render(new EmailTemplateFunction.EmailRequest("PAYMENT_APPROVED","Student","en",Map.of("orderId","O1")));
  assertTrue(approved.plainTextBody().contains("approved"));
  assertTrue(approved.htmlBody().contains("&lt;")==false);
 }
}
