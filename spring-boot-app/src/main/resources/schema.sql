--CREATE DATABASE  IF NOT EXISTS `crm` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;
USE `crm`;

-- MySQL dump 10.13  Distrib 8.0.33, for Win64 (x86_64)
--
-- Host: localhost    Database: crm
-- ------------------------------------------------------
-- Server version	8.0.33

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;


--
-- Table structure for table `users`
----

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `users` (
  `id` int NOT NULL AUTO_INCREMENT,
  `email` varchar(100) NOT NULL,
  `password` varchar(255) DEFAULT NULL,
  `hire_date` datetime DEFAULT NULL,
  `created_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` timestamp NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `username` varchar(50) NOT NULL,
  `status` varchar(100) DEFAULT NULL,
  `token` varchar(500) DEFAULT NULL,
  `is_password_set` tinyint(1) DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `email` (`email`),
  UNIQUE KEY `username` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=52 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `oauth_users`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `oauth_users` (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int DEFAULT NULL,
  `access_token` varchar(255) NOT NULL,
  `access_token_issued_at` datetime NOT NULL,
  `access_token_expiration` datetime NOT NULL,
  `refresh_token` varchar(255) NOT NULL,
  `refresh_token_issued_at` datetime NOT NULL,
  `refresh_token_expiration` datetime DEFAULT NULL,
  `granted_scopes` varchar(255) DEFAULT NULL,
  `email` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `email` (`email`),
  KEY `oauth_users_ibfk_1` (`user_id`),
  CONSTRAINT `oauth_users_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=28 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `user_profile`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user_profile` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `first_name` varchar(50) DEFAULT NULL,
  `last_name` varchar(50) DEFAULT NULL,
  `phone` varchar(50) DEFAULT NULL,
  `department` varchar(255) DEFAULT NULL,
  `salary` decimal(10,2) DEFAULT NULL,
  `status` varchar(50) DEFAULT NULL,
  `oauth_user_image_link` varchar(255) DEFAULT NULL,
  `user_image` blob,
  `bio` text,
  `youtube` varchar(255) DEFAULT NULL,
  `twitter` varchar(255) DEFAULT NULL,
  `facebook` varchar(255) DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `country` varchar(100) DEFAULT NULL,
  `position` varchar(100) DEFAULT NULL,
  `address` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `user_id` (`user_id`),
  CONSTRAINT `user_profile_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=33 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `roles`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `roles` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `roles`
--

LOCK TABLES `roles` WRITE;

/*!40000 ALTER TABLE `roles` DISABLE KEYS */;

INSERT IGNORE INTO `roles` (id, name)
VALUES (1, 'ROLE_MANAGER'), (2, 'ROLE_EMPLOYEE'), (3, 'ROLE_CUSTOMER')
ON DUPLICATE KEY UPDATE id = id;

/*!40000 ALTER TABLE `roles` ENABLE KEYS */;

UNLOCK TABLES;

--
-- Table structure for table `user_roles`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `user_roles` (
  `user_id` int NOT NULL,
  `role_id` int NOT NULL,
  PRIMARY KEY (`user_id`,`role_id`),
  KEY `role_id` (`role_id`),
  CONSTRAINT `user_roles_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `user_roles_ibfk_2` FOREIGN KEY (`role_id`) REFERENCES `roles` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `employee`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `employee` (
 `id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(45) NOT NULL,
  `first_name` varchar(45) NOT NULL,
  `last_name` varchar(45) NOT NULL,
  `email` varchar(45) NOT NULL,
  `password` varchar(80) NOT NULL,
  `provider` varchar(45) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=9 DEFAULT CHARSET=latin1;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `email_template`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `email_template` (
  `template_id` int unsigned NOT NULL AUTO_INCREMENT,
  `name` varchar(255) DEFAULT NULL,
  `content` text,
  `user_id` int DEFAULT NULL,
  `json_design` text,
  `created_at` datetime DEFAULT NULL,
  PRIMARY KEY (`template_id`),
  UNIQUE KEY `name` (`name`),
  KEY `user_id` (`user_id`),
  CONSTRAINT `email_template_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=35 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `customer_login_info`
--

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `customer_login_info` (
    `id` int NOT NULL AUTO_INCREMENT,
    `password` varchar(255) DEFAULT NULL,
    `username` varchar(255) DEFAULT NULL,
    `token` varchar(500) DEFAULT NULL,
    `password_set` tinyint(1) DEFAULT '0',
    PRIMARY KEY (`id`),
    UNIQUE KEY `token` (`token`)
  ) ENGINE=InnoDB AUTO_INCREMENT=19 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
  /*!40101 SET character_set_client = @saved_cs_client */;

/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `customer` (
   `customer_id` int unsigned NOT NULL AUTO_INCREMENT,
    `name` varchar(255) DEFAULT NULL,
    `phone` varchar(20) DEFAULT NULL,
    `address` varchar(255) DEFAULT NULL,
    `city` varchar(255) DEFAULT NULL,
    `state` varchar(255) DEFAULT NULL,
    `country` varchar(255) DEFAULT NULL,
    `user_id` int DEFAULT NULL,
    `description` text,
    `position` varchar(255) DEFAULT NULL,
    `twitter` varchar(255) DEFAULT NULL,
    `facebook` varchar(255) DEFAULT NULL,
    `youtube` varchar(255) DEFAULT NULL,
    `created_at` datetime DEFAULT NULL,
    `email` varchar(255) DEFAULT NULL,
    `profile_id` int DEFAULT NULL,
    PRIMARY KEY (`customer_id`),
    KEY `user_id` (`user_id`),
    KEY `profile_id` (`profile_id`),
    CONSTRAINT `customer_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
    CONSTRAINT `customer_ibfk_2` FOREIGN KEY (`profile_id`) REFERENCES `customer_login_info` (`id`)
  ) ENGINE=InnoDB AUTO_INCREMENT=43 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
  /*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `trigger_lead`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `trigger_lead` (
  `lead_id` int unsigned NOT NULL AUTO_INCREMENT,
  `customer_id` int unsigned NOT NULL,
  `user_id` int DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `phone` varchar(20) DEFAULT NULL,
  `employee_id` int DEFAULT NULL,
  `status` varchar(50) DEFAULT NULL,
  `meeting_id` varchar(255) DEFAULT NULL,
  `google_drive` tinyint(1) DEFAULT NULL,
  `google_drive_folder_id` varchar(255) DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `pipeline_stage` varchar(32) NOT NULL DEFAULT 'NEW',
  `lead_score` int NOT NULL DEFAULT 0,
  `score_updated_at` datetime DEFAULT NULL,
  `lost_reason` varchar(200) DEFAULT NULL,
  `estimated_value` decimal(12,2) DEFAULT NULL,
  `expected_close_date` date DEFAULT NULL,
  PRIMARY KEY (`lead_id`),
  UNIQUE KEY `meeting_info` (`meeting_id`),
  KEY `customer_id` (`customer_id`),
  KEY `user_id` (`user_id`),
  KEY `employee_id` (`employee_id`),
  CONSTRAINT `trigger_lead_ibfk_1` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`customer_id`),
  CONSTRAINT `trigger_lead_ibfk_2` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `trigger_lead_ibfk_3` FOREIGN KEY (`employee_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=56 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `trigger_ticket`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `trigger_ticket` (
  `ticket_id` int unsigned NOT NULL AUTO_INCREMENT,
  `subject` varchar(255) DEFAULT NULL,
  `description` text,
  `status` varchar(50) DEFAULT NULL,
  `priority` varchar(50) DEFAULT NULL,
  `customer_id` int unsigned NOT NULL,
  `manager_id` int DEFAULT NULL,
  `employee_id` int DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  PRIMARY KEY (`ticket_id`),
  KEY `fk_ticket_customer` (`customer_id`),
  KEY `fk_ticket_manager` (`manager_id`),
  KEY `fk_ticket_employee` (`employee_id`),
  CONSTRAINT `fk_ticket_customer` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`customer_id`),
  CONSTRAINT `fk_ticket_employee` FOREIGN KEY (`employee_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_ticket_manager` FOREIGN KEY (`manager_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=47 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `trigger_contract`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `trigger_contract` (
  `contract_id` int unsigned NOT NULL AUTO_INCREMENT,
  `subject` varchar(255) DEFAULT NULL,
  `status` varchar(100) DEFAULT NULL,
  `description` text,
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `amount` decimal(10,2) DEFAULT NULL,
  `google_drive` tinyint(1) DEFAULT NULL,
  `google_drive_folder_id` varchar(255) DEFAULT NULL,
  `lead_id` int unsigned DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `customer_id` int unsigned DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  PRIMARY KEY (`contract_id`),
  UNIQUE KEY `uk_trigger_contract_lead_id` (`lead_id`),
  KEY `lead_id` (`lead_id`),
  KEY `user_id` (`user_id`),
  KEY `customer_id` (`customer_id`),
  CONSTRAINT `trigger_contract_ibfk_1` FOREIGN KEY (`lead_id`) REFERENCES `trigger_lead` (`lead_id`),
  CONSTRAINT `trigger_contract_ibfk_2` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `trigger_contract_ibfk_3` FOREIGN KEY (`customer_id`) REFERENCES `customer` (`customer_id`)
) ENGINE=InnoDB AUTO_INCREMENT=19 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `contract_settings`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `contract_settings` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `amount` tinyint(1) DEFAULT NULL,
  `subject` tinyint(1) DEFAULT NULL,
  `description` tinyint(1) DEFAULT NULL,
  `end_date` tinyint(1) DEFAULT NULL,
  `start_date` tinyint(1) DEFAULT NULL,
  `status` tinyint(1) DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `status_email_template` int unsigned DEFAULT NULL,
  `amount_email_template` int unsigned DEFAULT NULL,
  `subject_email_template` int unsigned DEFAULT NULL,
  `description_email_template` int unsigned DEFAULT NULL,
  `start_email_template` int unsigned DEFAULT NULL,
  `end_email_template` int unsigned DEFAULT NULL,
  `customer_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `user_id` (`user_id`),
  KEY `status_email_template` (`status_email_template`),
  KEY `amount_email_template` (`amount_email_template`),
  KEY `subject_email_template` (`subject_email_template`),
  KEY `description_email_template` (`description_email_template`),
  KEY `start_email_template` (`start_email_template`),
  KEY `end_email_template` (`end_email_template`),
  KEY `customer_id` (`customer_id`),
  CONSTRAINT `contract_settings_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `contract_settings_ibfk_2` FOREIGN KEY (`status_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_3` FOREIGN KEY (`amount_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_4` FOREIGN KEY (`subject_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_5` FOREIGN KEY (`description_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_6` FOREIGN KEY (`start_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_7` FOREIGN KEY (`end_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `contract_settings_ibfk_8` FOREIGN KEY (`customer_id`) REFERENCES `customer_login_info` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `lead_action`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `lead_action` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `lead_id` int unsigned NOT NULL,
  `action` varchar(255) DEFAULT NULL,
  `date_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `lead_id` (`lead_id`),
  CONSTRAINT `lead_action_ibfk_1` FOREIGN KEY (`lead_id`) REFERENCES `trigger_lead` (`lead_id`)
) ENGINE=InnoDB AUTO_INCREMENT=13 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;


--
-- Table structure for table `lead_settings`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `lead_settings` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `status` tinyint(1) DEFAULT NULL,
  `meeting` tinyint(1) DEFAULT NULL,
  `phone` tinyint(1) DEFAULT NULL,
  `name` tinyint(1) DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `status_email_template` int unsigned DEFAULT NULL,
  `phone_email_template` int unsigned DEFAULT NULL,
  `meeting_email_template` int unsigned DEFAULT NULL,
  `name_email_template` int unsigned DEFAULT NULL,
  `customer_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `user_id` (`user_id`),
  KEY `status_email_template` (`status_email_template`),
  KEY `phone_email_template` (`phone_email_template`),
  KEY `meeting_email_template` (`meeting_email_template`),
  KEY `name_email_template` (`name_email_template`),
  KEY `customer_id` (`customer_id`),
  CONSTRAINT `lead_settings_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `lead_settings_ibfk_2` FOREIGN KEY (`status_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `lead_settings_ibfk_3` FOREIGN KEY (`phone_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `lead_settings_ibfk_4` FOREIGN KEY (`meeting_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `lead_settings_ibfk_5` FOREIGN KEY (`name_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `lead_settings_ibfk_6` FOREIGN KEY (`customer_id`) REFERENCES `customer_login_info` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=3 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;





--
-- Table structure for table `ticket_settings`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `ticket_settings` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `priority` tinyint(1) DEFAULT NULL,
  `subject` tinyint(1) DEFAULT NULL,
  `description` tinyint(1) DEFAULT NULL,
  `status` tinyint(1) DEFAULT NULL,
  `user_id` int DEFAULT NULL,
  `status_email_template` int unsigned DEFAULT NULL,
  `subject_email_template` int unsigned DEFAULT NULL,
  `priority_email_template` int unsigned DEFAULT NULL,
  `description_email_template` int unsigned DEFAULT NULL,
  `customer_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `user_id` (`user_id`),
  KEY `status_email_template` (`status_email_template`),
  KEY `phone_email_template` (`subject_email_template`),
  KEY `priority_email_template` (`priority_email_template`),
  KEY `description_email_template` (`description_email_template`),
  KEY `customer_id` (`customer_id`),
  CONSTRAINT `ticket_settings_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `ticket_settings_ibfk_2` FOREIGN KEY (`status_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `ticket_settings_ibfk_3` FOREIGN KEY (`subject_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `ticket_settings_ibfk_4` FOREIGN KEY (`priority_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `ticket_settings_ibfk_5` FOREIGN KEY (`description_email_template`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `ticket_settings_ibfk_6` FOREIGN KEY (`customer_id`) REFERENCES `customer_login_info` (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `file`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `file` (
  `file_id` int NOT NULL AUTO_INCREMENT,
  `file_name` varchar(100) DEFAULT NULL,
  `file_data` blob,
  `file_type` varchar(255) DEFAULT NULL,
  `lead_id` int unsigned DEFAULT NULL,
  `contract_id` int unsigned DEFAULT NULL,
  PRIMARY KEY (`file_id`),
  KEY `lead_id` (`lead_id`),
  KEY `contract_id` (`contract_id`),
  CONSTRAINT `file_ibfk_1` FOREIGN KEY (`lead_id`) REFERENCES `trigger_lead` (`lead_id`),
  CONSTRAINT `file_ibfk_2` FOREIGN KEY (`contract_id`) REFERENCES `trigger_contract` (`contract_id`)
) ENGINE=InnoDB AUTO_INCREMENT=140 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `google_drive_file`
--


/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE IF NOT EXISTS `google_drive_file` (
  `id` int unsigned NOT NULL AUTO_INCREMENT,
  `drive_file_id` varchar(255) DEFAULT NULL,
  `drive_folder_id` varchar(255) DEFAULT NULL,
  `lead_id` int unsigned DEFAULT NULL,
  `contract_id` int unsigned DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `lead_id` (`lead_id`),
  KEY `contract_id` (`contract_id`),
  CONSTRAINT `google_drive_file_ibfk_1` FOREIGN KEY (`lead_id`) REFERENCES `trigger_lead` (`lead_id`),
  CONSTRAINT `google_drive_file_ibfk_2` FOREIGN KEY (`contract_id`) REFERENCES `trigger_contract` (`contract_id`)
) ENGINE=InnoDB AUTO_INCREMENT=52 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `audit_log` (Module 1, UC-5 Audit User Activity)
--

CREATE TABLE IF NOT EXISTS `audit_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `username` varchar(255) NOT NULL,
  `action` varchar(50) NOT NULL,
  `target` varchar(255) DEFAULT NULL,
  `details` varchar(500) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_audit_log_created_at` (`created_at`),
  KEY `idx_audit_log_username` (`username`),
  KEY `idx_audit_log_action` (`action`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `contract_approval` (Module 4, contract approval history)
--

CREATE TABLE IF NOT EXISTS `contract_approval` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `contract_id` int unsigned NOT NULL,
  `old_status` varchar(50) NOT NULL,
  `new_status` varchar(50) NOT NULL,
  `changed_by` varchar(255) NOT NULL,
  `reason` varchar(500) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_contract_approval_contract` (`contract_id`),
  CONSTRAINT `fk_contract_approval_contract` FOREIGN KEY (`contract_id`) REFERENCES `trigger_contract` (`contract_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `contract_version` (Module 4, UC-18 Manage Contract Versions)
--

CREATE TABLE IF NOT EXISTS `contract_version` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `contract_id` int unsigned NOT NULL,
  `version_number` int NOT NULL,
  `subject` varchar(255) DEFAULT NULL,
  `description` text,
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `amount` decimal(10,2) DEFAULT NULL,
  `customer_id` int unsigned DEFAULT NULL,
  `customer_name` varchar(255) DEFAULT NULL,
  `note` varchar(255) DEFAULT NULL,
  `created_by` varchar(255) NOT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_contract_version_number` (`contract_id`,`version_number`),
  CONSTRAINT `fk_contract_version_contract` FOREIGN KEY (`contract_id`) REFERENCES `trigger_contract` (`contract_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `ticket_status_history` (Module 3, UC-11.1 Record Status History)
--

CREATE TABLE IF NOT EXISTS `ticket_status_history` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ticket_id` int unsigned NOT NULL,
  `old_status` varchar(50) NOT NULL,
  `new_status` varchar(50) NOT NULL,
  `changed_by` varchar(255) NOT NULL,
  `note` varchar(500) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_status_history_ticket` (`ticket_id`),
  CONSTRAINT `fk_status_history_ticket` FOREIGN KEY (`ticket_id`) REFERENCES `trigger_ticket` (`ticket_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `ticket_sla` (Module 3, UC-12 Set SLA Deadline)
--

CREATE TABLE IF NOT EXISTS `ticket_sla` (
  `ticket_id` int unsigned NOT NULL,
  `deadline` datetime NOT NULL,
  PRIMARY KEY (`ticket_id`),
  KEY `idx_ticket_sla_deadline` (`deadline`),
  CONSTRAINT `fk_ticket_sla_ticket` FOREIGN KEY (`ticket_id`) REFERENCES `trigger_ticket` (`ticket_id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `sla_setting` (Module 3, UC-12 Set SLA Deadline)
--

CREATE TABLE IF NOT EXISTS `sla_setting` (
  `priority` varchar(50) NOT NULL,
  `hours` int NOT NULL,
  PRIMARY KEY (`priority`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Default hours. IGNORE skips rows that already exist, so a restart keeps the manager's changes.
INSERT IGNORE INTO `sla_setting` (`priority`, `hours`)
VALUES ('critical', 4), ('urgent', 8), ('high', 24), ('medium', 48), ('low', 72);

--
-- Table structure for table `ticket_survey` (Module 3, UC-14 Submit Satisfaction Survey)
-- The unique key allows only one rating per ticket, even if two are sent at the same time.
--

CREATE TABLE IF NOT EXISTS `ticket_survey` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `ticket_id` int unsigned NOT NULL,
  `rating` tinyint NOT NULL,
  `comment` varchar(500) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ticket_survey_ticket` (`ticket_id`),
  CONSTRAINT `fk_ticket_survey_ticket` FOREIGN KEY (`ticket_id`) REFERENCES `trigger_ticket` (`ticket_id`) ON DELETE CASCADE,
  CONSTRAINT `chk_ticket_survey_rating` CHECK (`rating` BETWEEN 1 AND 5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `knowledge_article` (Module 3, UC-15 Search Knowledge Base)
--

CREATE TABLE IF NOT EXISTS `knowledge_article` (
  `id` int NOT NULL AUTO_INCREMENT,
  `title` varchar(150) NOT NULL,
  `category` varchar(50) NOT NULL,
  `tags` varchar(255) DEFAULT NULL,
  `content` text NOT NULL,
  `is_public` boolean NOT NULL DEFAULT FALSE,
  `published` boolean NOT NULL DEFAULT FALSE,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Sample articles. IGNORE skips ids that already exist, so a restart never duplicates or overwrites them.
INSERT IGNORE INTO `knowledge_article` (`id`, `title`, `category`, `tags`, `content`, `is_public`, `published`, `created_at`)
VALUES
(1, 'How to reset your password', 'Account', 'password, reset, login',
 'If you forgot your password, contact our support team and ask for a reset. We will check your name and email address before we help you. Choose a new password that is long and hard to guess. Never share your password with anyone, including our staff.',
 1, 1, '2026-01-10 09:00:00'),
(2, 'Cannot log in to your account', 'Account', 'login, password, access',
 'Customers log in on the customer login page, not on the staff login page. Use your email address as the username. Check that Caps Lock is off when you type your password. If you still cannot log in, contact our support team.',
 1, 1, '2026-02-05 10:30:00'),
(3, 'Questions about a payment or invoice', 'Billing', 'payment, invoice, amount',
 'Compare the invoice with the amount shown in your contract. If the numbers are different, contact our support team before you pay. Tell us the invoice number and the contract subject. Never send your card number or password by email.',
 1, 1, '2026-03-12 14:00:00'),
(4, 'How to follow your support ticket', 'Tickets', 'ticket, status, support',
 'Open My Tickets in the menu to see all your tickets. Each ticket shows its status, its priority and the employee who is helping you. The status pending-customer-response means that we are waiting for your answer. A resolved ticket can be reopened if the problem comes back.',
 1, 1, '2026-04-08 11:15:00'),
(5, 'Where to find your contracts', 'Contracts', 'contract, dates, amount',
 'Open My Contracts in the menu to see all your contracts. Open a contract to see its amount, start date, end date and files. Contact our support team if a detail is wrong. We will correct the contract and tell you when it is ready.',
 1, 1, '2026-05-20 16:45:00'),
(6, 'Staff guide for password requests', 'Tickets', 'password, reset, security',
 'Use this guide when a customer asks for a password reset. Check the name and email address of the customer first. Never ask for the old password and never write a password in a ticket. Add a note to the ticket when the reset is done.',
 0, 1, '2026-06-15 09:30:00'),
(7, 'Staff guide for refund requests', 'Billing', 'refund, payment, approval',
 'Check the contract and the payment before you answer the customer. Ask a manager to approve every refund. Write the reason and the amount in the ticket. Do not promise a refund date before the manager has approved it.',
 0, 1, '2026-07-02 13:20:00'),
(8, 'New password rules', 'Account', 'password, reset, rules',
 'This article is a draft and is not ready for readers. The new rules will ask for a longer password. Every user will reset the password once a year. The start date is not decided yet.',
 1, 0, '2026-08-01 08:00:00');

--
-- Table structure for table `customer_segment` (Module 1, UC-1 Segment Customers)
-- Only the rules are stored. A campaign table (Module 5) should reference `id` with a foreign key,
-- which also stops a segment that is in use from being deleted.
--

CREATE TABLE IF NOT EXISTS `customer_segment` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  `country` varchar(255) DEFAULT NULL,
  `state` varchar(255) DEFAULT NULL,
  `city` varchar(255) DEFAULT NULL,
  `position` varchar(255) DEFAULT NULL,
  `created_at` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_customer_segment_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

--
-- Table structure for table `campaign` (Module 5, UC-21 Create Campaign from Template)
-- The foreign keys stop a template or segment that a campaign uses from being deleted.
-- `scheduled_at` is for UC-23; `sent_at`, `sent_count` and `failed_count` are for UC-24.
--

CREATE TABLE IF NOT EXISTS `campaign` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `subject` varchar(150) NOT NULL,
  `template_id` int unsigned NOT NULL,
  `segment_id` int NOT NULL,
  `status` varchar(20) NOT NULL DEFAULT 'DRAFT',
  `created_by` int NOT NULL,
  `created_at` datetime NOT NULL,
  `scheduled_at` datetime DEFAULT NULL,
  `sent_at` datetime DEFAULT NULL,
  `sent_count` int NOT NULL DEFAULT 0,
  `failed_count` int NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_campaign_name` (`name`),
  KEY `idx_campaign_status_scheduled` (`status`, `scheduled_at`),
  CONSTRAINT `fk_campaign_template` FOREIGN KEY (`template_id`) REFERENCES `email_template` (`template_id`),
  CONSTRAINT `fk_campaign_segment` FOREIGN KEY (`segment_id`) REFERENCES `customer_segment` (`id`),
  CONSTRAINT `fk_campaign_user` FOREIGN KEY (`created_by`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;
