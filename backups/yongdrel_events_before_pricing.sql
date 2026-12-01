-- MySQL dump 10.13  Distrib 8.4.11, for Linux (aarch64)
--
-- Host: localhost    Database: yongdrel_events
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
-- Table structure for table `lottery_events`
--

DROP TABLE IF EXISTS `lottery_events`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `lottery_events` (
  `id` binary(16) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `created_by` varchar(255) NOT NULL,
  `description` varchar(1000) DEFAULT NULL,
  `end_date` datetime(6) NOT NULL,
  `start_date` datetime(6) NOT NULL,
  `status` enum('ACTIVE','CANCELLED','COMPLETED','DRAFT','SCHEDULED') NOT NULL,
  `title` varchar(150) NOT NULL,
  `updated_at` datetime(6) NOT NULL,
  `max_tickets` int NOT NULL,
  `reserved_tickets` int NOT NULL,
  `tenant_id` binary(16) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `lottery_events`
--

LOCK TABLES `lottery_events` WRITE;
/*!40000 ALTER TABLE `lottery_events` DISABLE KEYS */;
INSERT INTO `lottery_events` VALUES (_binary 'ªÜ@lu@Aº^MO˚∆©l','2026-11-18 14:41:56.603862','81472b6b-df9d-11f1-aa3d-4234a7c39beb','Testing cross-organizer security','2026-12-10 18:00:00.000000','2026-12-01 10:00:00.000000','DRAFT','Unauthorized Tenant Test','2026-11-18 14:41:56.603862',100,0,_binary 'â\\’ÆzI|Ümp\Ÿ\£mó'),(_binary '•¢í\Zí!C$Öæ\ÌÅF\"|','2026-11-04 21:10:28.657907','5','Weekly lottery event','2026-11-15 18:00:00.000000','2026-11-10 10:00:00.000000','DRAFT','Yongdrel Weekly Lottery','2026-11-04 21:10:28.657907',0,0,NULL),(_binary '˙\⁄wk≤\∆E,ó}\ÿ¡˙\’q\Á','2026-11-18 14:39:58.510840','81472b6b-df9d-11f1-aa3d-4234a7c39beb','Testing Event Service and Tenant Service integration','2026-12-10 18:00:00.000000','2026-12-01 10:00:00.000000','DRAFT','Yongdrel Integration Test Event','2026-11-18 14:39:58.510840',100,0,_binary 'â\\’ÆzI|Ümp\Ÿ\£mó');
/*!40000 ALTER TABLE `lottery_events` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-18 16:23:40
