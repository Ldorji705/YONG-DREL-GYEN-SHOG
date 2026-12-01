-- MySQL dump 10.13  Distrib 8.4.11, for Linux (aarch64)
--
-- Host: 127.0.0.1    Database: yongdrel_payments_test
-- ------------------------------------------------------
-- Server version	8.4.11

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Current Database: `yongdrel_payments_test`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `yongdrel_payments_test` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `yongdrel_payments_test`;

--
-- Table structure for table `payment_outbox`
--

DROP TABLE IF EXISTS `payment_outbox`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payment_outbox` (
  `published` bit(1) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `published_at` datetime(6) DEFAULT NULL,
  `id` binary(16) NOT NULL,
  `payment_id` binary(16) NOT NULL,
  `event_type` varchar(255) NOT NULL,
  `payload` longtext NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK507ybsq5126ngafa43rypw0cn` (`payment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `payment_outbox`
--

LOCK TABLES `payment_outbox` WRITE;
/*!40000 ALTER TABLE `payment_outbox` DISABLE KEYS */;
INSERT INTO `payment_outbox` VALUES (_binary '','2026-11-18 13:00:53.144596','2026-11-18 19:02:24.510491',_binary 'U\0°π]3A££EñøÆ\Ë|',_binary 'ò°E\‡f\‰Gô¥ﬁé\ƒ\√f\Ã','payment.confirmed','{\"eventId\":\"84d0df83-ec9d-4e62-a7d0-a0ed47b74753\",\"paymentId\":\"98a145e0-66e4-4799-b4de-8e1cc4c366cc\",\"orderId\":\"f146b9fe-bf7f-4e89-a80d-fb8131921e4c\",\"lotteryEventId\":\"8c6f4578-4dc0-4907-b8cf-96ec6e1c1f91\",\"userId\":\"984994a5-215f-48cf-ac98-50fbd30dc2e5\",\"quantity\":3,\"confirmedAt\":\"2026-11-18T12:47:22.865165Z\"}');
/*!40000 ALTER TABLE `payment_outbox` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `payments`
--

DROP TABLE IF EXISTS `payments`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payments` (
  `amount` decimal(15,2) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `quantity` int NOT NULL,
  `confirmed_at` datetime(6) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `verified_at` datetime(6) DEFAULT NULL,
  `id` binary(16) NOT NULL,
  `lottery_event_id` binary(16) NOT NULL,
  `order_id` binary(16) NOT NULL,
  `payment_proof_id` binary(16) DEFAULT NULL,
  `tenant_id` binary(16) DEFAULT NULL,
  `user_id` binary(16) NOT NULL,
  `verified_by` binary(16) DEFAULT NULL,
  `rejection_reason` varchar(500) DEFAULT NULL,
  `provider_reference` varchar(255) DEFAULT NULL,
  `status` enum('CANCELLED','CONFIRMED','FAILED','PENDING','PENDING_VERIFICATION','PROCESSING','REFUNDED','REJECTED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_payment_order` (`order_id`),
  UNIQUE KEY `UKlm0qv9mwvvr5j03bht0fx0pii` (`provider_reference`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `payments`
--

LOCK TABLES `payments` WRITE;
/*!40000 ALTER TABLE `payments` DISABLE KEYS */;
/*!40000 ALTER TABLE `payments` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Current Database: `yongdrel_tickets_test`
--

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `yongdrel_tickets_test` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `yongdrel_tickets_test`;

--
-- Table structure for table `outbox_events`
--

DROP TABLE IF EXISTS `outbox_events`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `outbox_events` (
  `id` binary(16) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `event_type` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `payload` text COLLATE utf8mb4_unicode_ci NOT NULL,
  `published` bit(1) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `outbox_events`
--

LOCK TABLES `outbox_events` WRITE;
/*!40000 ALTER TABLE `outbox_events` DISABLE KEYS */;
INSERT INTO `outbox_events` VALUES (_binary 'pàJ\0\ÍC\Ú§[jπw¥GÜ','2026-11-18 12:36:44.301481','TICKET_ISSUED','{\"eventId\":\"e9b0ee2d-fe60-48de-80d2-48389198236b\",\"orderId\":\"46e9e8f6-dd60-4429-8a0b-e21308045570\",\"userId\":\"0590c862-bf14-4ab4-8a81-5579373f5587\",\"lotteryEventId\":\"6ecd1b63-3dc0-45f9-81fe-c0ff3e278d5f\",\"ticketIds\":[\"0c78d4f2-9064-404d-ab59-ad33a4ab36d6\",\"f0631780-2901-419f-bc42-b39dca69859f\",\"c08bf197-1845-4e51-b095-0ac97cc41dca\"],\"issuedAt\":\"2026-11-18T12:36:44.257509Z\"}',_binary '\0'),(_binary '>\ıÿÉ9O≥]ü0{∂\0c','2026-11-18 13:02:24.542990','TICKET_ISSUED','{\"eventId\":\"4f437076-ee5c-4bdb-befe-cfe0917ebe24\",\"orderId\":\"f146b9fe-bf7f-4e89-a80d-fb8131921e4c\",\"userId\":\"984994a5-215f-48cf-ac98-50fbd30dc2e5\",\"lotteryEventId\":\"8c6f4578-4dc0-4907-b8cf-96ec6e1c1f91\",\"ticketIds\":[\"262cb2b9-d991-420a-a0ba-18ffe24ae60d\",\"37ec0fb3-ecac-4d32-a502-5805eb071aad\",\"940b15fa-113f-4079-8069-d4686ab79735\"],\"issuedAt\":\"2026-11-18T13:02:24.528415Z\"}',_binary '\0');
/*!40000 ALTER TABLE `outbox_events` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `tickets`
--

DROP TABLE IF EXISTS `tickets`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `tickets` (
  `id` binary(16) NOT NULL,
  `event_id` binary(16) NOT NULL,
  `issued_at` datetime(6) NOT NULL,
  `order_id` binary(16) NOT NULL,
  `status` enum('CANCELLED','ISSUED') COLLATE utf8mb4_unicode_ci NOT NULL,
  `ticket_index` int NOT NULL,
  `ticket_number` varchar(255) COLLATE utf8mb4_unicode_ci NOT NULL,
  `user_id` binary(16) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_number` (`ticket_number`),
  UNIQUE KEY `uk_order_ticket_index` (`order_id`,`ticket_index`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `tickets`
--

LOCK TABLES `tickets` WRITE;
/*!40000 ALTER TABLE `tickets` DISABLE KEYS */;
INSERT INTO `tickets` VALUES (_binary 'x\‘\Úêd@M´Y≠3§´6\÷',_binary 'n\Õc=¿E˘Å˛¿ˇ>\'ç_','2026-11-18 12:36:44.257509',_binary 'F\È\Ë\ˆ\›`D)ä\‚Up','ISSUED',1,'YG-003C4426A11345E69F7630EDBF8ADFE2',_binary 'ê\»bøJ¥äÅUy7?Uá'),(_binary '&,≤πŸëB\n†∫ˇ\‚J\Ê\r',_binary 'åoExM¿I∏œñ\Ïnë','2026-11-18 13:02:24.528415',_binary '\ÒFπ˛øNâ®\r˚Å1íL','ISSUED',1,'YG-BB819D66F53B4B2691B1BA969395C97E',_binary 'òIî•!_Hœ¨òP˚\”\r\¬\Â'),(_binary '7\Ï≥\Ï¨M2•X\Î\Z≠',_binary 'åoExM¿I∏œñ\Ïnë','2026-11-18 13:02:24.528415',_binary '\ÒFπ˛øNâ®\r˚Å1íL','ISSUED',2,'YG-AC1115DBE5D144BB882D6EABD97A01D3',_binary 'òIî•!_Hœ¨òP˚\”\r\¬\Â'),(_binary 'î˙?@yÄi\‘hj∑ó5',_binary 'åoExM¿I∏œñ\Ïnë','2026-11-18 13:02:24.528415',_binary '\ÒFπ˛øNâ®\r˚Å1íL','ISSUED',3,'YG-3405322302C64519B8BBDB2B441AFCFC',_binary 'òIî•!_Hœ¨òP˚\”\r\¬\Â'),(_binary '¿ã\ÒóENQ∞ï\n\…|\ƒ\ ',_binary 'n\Õc=¿E˘Å˛¿ˇ>\'ç_','2026-11-18 12:36:44.257509',_binary 'F\È\Ë\ˆ\›`D)ä\‚Up','ISSUED',3,'YG-6B40113951BF4DCF9667F5A6E959650F',_binary 'ê\»bøJ¥äÅUy7?Uá'),(_binary '\cÄ)AüºB≥ù\ iÖü',_binary 'n\Õc=¿E˘Å˛¿ˇ>\'ç_','2026-11-18 12:36:44.257509',_binary 'F\È\Ë\ˆ\›`D)ä\‚Up','ISSUED',2,'YG-1CBEAE710C864AC797BF06E2A12EA17F',_binary 'ê\»bøJ¥äÅUy7?Uá');
/*!40000 ALTER TABLE `tickets` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-18 13:51:06
