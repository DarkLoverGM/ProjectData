-- ============================================================
-- Schema + seed cho hello-react (MariaDB/MySQL)
-- Tao DB moi:   mysql -u root -e "CREATE DATABASE IF NOT EXISTS YT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci"
-- Import:       mysql -u root YT < server/database.sql
-- CANH BAO: file nay DROP va tao lai toan bo bang -> mat du lieu cu.
-- ============================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS `WATCH_HISTORY`;
DROP TABLE IF EXISTS `VALUE_IN_LIBRARY`;
DROP TABLE IF EXISTS `USER_RESETPASS`;
DROP TABLE IF EXISTS `EMAIL_VERIFICATION`;
DROP TABLE IF EXISTS `REPORT_COMMENT`;
DROP TABLE IF EXISTS `REPORTS`;
DROP TABLE IF EXISTS `BLOCKED_USERS`;
DROP TABLE IF EXISTS `NOTIFICATION`;
DROP TABLE IF EXISTS `LOGS`;
DROP TABLE IF EXISTS `LIBRARY`;
DROP TABLE IF EXISTS `FOLLOWERS`;
DROP TABLE IF EXISTS `COMMENT`;
DROP TABLE IF EXISTS `ACTION_VIDEO`;
DROP TABLE IF EXISTS `VIDEO_TAG`;
DROP TABLE IF EXISTS `TAG`;
DROP TABLE IF EXISTS `VIDEO`;
DROP TABLE IF EXISTS `USERS`;

-- USERS
CREATE TABLE `USERS` (
  `id` varchar(36) NOT NULL,
  `avatar` varchar(100) DEFAULT NULL,
  `banner` varchar(100) DEFAULT NULL,
  `username` varchar(50) DEFAULT NULL,
  `email` varchar(100) DEFAULT NULL,
  `password` varchar(100) DEFAULT NULL,
  `role` varchar(10) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- VIDEO
CREATE TABLE `VIDEO` (
  `id` varchar(36) NOT NULL,
  `src` varchar(100) NOT NULL,
  `title` varchar(100) DEFAULT NULL,
  `slug` varchar(100) DEFAULT NULL,
  `subtitle` varchar(100) DEFAULT NULL,
  `thumbnail` varchar(100) DEFAULT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `view` int(11) DEFAULT NULL,
  `status` int(11) DEFAULT 1,
  `uploadAt` date DEFAULT NULL,
  `description` text DEFAULT NULL,
  `video_group` varchar(10) NOT NULL DEFAULT 'main',
  `start_op_time` int(11) DEFAULT NULL,
  `end_op_time` int(11) DEFAULT NULL,
  `start_ep_time` int(11) DEFAULT NULL,
  `end_ep_time` int(11) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `f_v` (`user_id`),
  CONSTRAINT `f_v` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- TAG: moi tag chi luu 1 lan, slug dung de so trung va lam URL (/tag/hanh-dong)
CREATE TABLE `TAG` (
  `id` varchar(36) NOT NULL,
  `name` varchar(30) NOT NULL,
  `slug` varchar(40) NOT NULL,
  `created_at` datetime DEFAULT current_timestamp(),
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_tag_slug` (`slug`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- VIDEO_TAG: 1 video co nhieu tag, 1 tag gan cho nhieu video
CREATE TABLE `VIDEO_TAG` (
  `video_id` varchar(36) NOT NULL,
  `tag_id` varchar(36) NOT NULL,
  PRIMARY KEY (`video_id`,`tag_id`),
  KEY `idx_video_tag_tag` (`tag_id`),
  CONSTRAINT `fk_vt_video` FOREIGN KEY (`video_id`) REFERENCES `VIDEO` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_vt_tag` FOREIGN KEY (`tag_id`) REFERENCES `TAG` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ACTION_VIDEO
CREATE TABLE `ACTION_VIDEO` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) NOT NULL,
  `video_id` varchar(36) NOT NULL,
  `action` varchar(8) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `f_AV` (`user_id`),
  KEY `f__AV` (`video_id`),
  CONSTRAINT `f_AV` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`),
  CONSTRAINT `f__AV` FOREIGN KEY (`video_id`) REFERENCES `VIDEO` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- COMMENT
CREATE TABLE `COMMENT` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `video_id` varchar(36) DEFAULT NULL,
  `parent_id` varchar(36) DEFAULT NULL,
  `content` varchar(10000) DEFAULT NULL,
  `report_id` varchar(36) DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `f_c` (`user_id`),
  KEY `f_c2` (`video_id`),
  KEY `idx_comment_parent` (`parent_id`),
  CONSTRAINT `f_c` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`),
  CONSTRAINT `f_c2` FOREIGN KEY (`video_id`) REFERENCES `VIDEO` (`id`),
  CONSTRAINT `f_c3` FOREIGN KEY (`parent_id`) REFERENCES `COMMENT` (`id`) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- FOLLOWERS
CREATE TABLE `FOLLOWERS` (
  `id` varchar(36) NOT NULL,
  `follower_id` varchar(36) NOT NULL,
  `following_id` varchar(36) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_follow_pair` (`follower_id`,`following_id`),
  KEY `idx_followers_following` (`following_id`),
  CONSTRAINT `fk_followers_follower` FOREIGN KEY (`follower_id`) REFERENCES `USERS` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_followers_following` FOREIGN KEY (`following_id`) REFERENCES `USERS` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- BLOCKED_USERS (khong de xuat video cua nguoi bi chan)
CREATE TABLE `BLOCKED_USERS` (
  `user_id` varchar(36) NOT NULL,
  `blocked_id` varchar(36) NOT NULL,
  `created_at` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`user_id`,`blocked_id`),
  KEY `idx_blocked_users_blocked` (`blocked_id`),
  CONSTRAINT `fk_blocked_users_user` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_blocked_users_blocked` FOREIGN KEY (`blocked_id`) REFERENCES `USERS` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- LIBRARY
CREATE TABLE `LIBRARY` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `library_name` varchar(100) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `f_l` (`user_id`),
  CONSTRAINT `f_l` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- LOGS
CREATE TABLE `LOGS` (
  `id` varchar(36) NOT NULL,
  `ip` varchar(45) DEFAULT NULL,
  `user_agent` varchar(255) DEFAULT NULL,
  `referrer` varchar(255) DEFAULT NULL,
  `timestamp` datetime DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- NOTIFICATION
CREATE TABLE `NOTIFICATION` (
  `id` varchar(36) NOT NULL,
  `title` varchar(255) DEFAULT NULL,
  `content` varchar(255) DEFAULT NULL,
  `user_id` varchar(36) NOT NULL,
  `is_read` tinyint(1) DEFAULT 0,
  `created_at` datetime DEFAULT current_timestamp(),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- REPORTS
CREATE TABLE `REPORTS` (
  `id` varchar(36) NOT NULL,
  `comment_id` varchar(36) DEFAULT NULL,
  `reported_user` varchar(100) DEFAULT NULL,
  `reporter` varchar(100) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `detail` text DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `status` varchar(50) DEFAULT 'pending',
  PRIMARY KEY (`id`),
  KEY `idx_reports_comment` (`comment_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- REPORT_COMMENT
CREATE TABLE `REPORT_COMMENT` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `comment_id` varchar(36) DEFAULT NULL,
  `video_id` varchar(36) DEFAULT NULL,
  `reason` varchar(255) DEFAULT NULL,
  `detail` varchar(255) DEFAULT NULL,
  `created_at` datetime DEFAULT NULL,
  `status` int(11) DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- USER_RESETPASS
CREATE TABLE `USER_RESETPASS` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `otp_hash` varchar(255) DEFAULT NULL,
  `attemps` int(11) NOT NULL DEFAULT 0,
  `verified` tinyint(1) NOT NULL DEFAULT 0,
  `createAt` datetime DEFAULT current_timestamp(),
  `expiresAt` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `f_urp` (`user_id`),
  CONSTRAINT `f_urp` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- EMAIL_VERIFICATION: ma xac minh email khi dang ky (PK = email, dang ky xong thi xoa)
CREATE TABLE `EMAIL_VERIFICATION` (
  `email` varchar(255) NOT NULL,
  `code_hash` varchar(255) NOT NULL,
  `attempts` int(11) NOT NULL DEFAULT 0,
  `createAt` datetime NOT NULL DEFAULT current_timestamp(),
  `expiresAt` datetime NOT NULL,
  PRIMARY KEY (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- VALUE_IN_LIBRARY
CREATE TABLE `VALUE_IN_LIBRARY` (
  `id` varchar(36) NOT NULL,
  `library_id` varchar(36) DEFAULT NULL,
  `video_id` varchar(36) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `library_id` (`library_id`),
  CONSTRAINT `f_vil` FOREIGN KEY (`library_id`) REFERENCES `LIBRARY` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- WATCH_HISTORY
CREATE TABLE `WATCH_HISTORY` (
  `id` varchar(36) NOT NULL,
  `user_id` varchar(36) DEFAULT NULL,
  `video_id` varchar(36) DEFAULT NULL,
  `time` int(11) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `f_w` (`user_id`),
  KEY `f_w2` (`video_id`),
  CONSTRAINT `f_w` FOREIGN KEY (`user_id`) REFERENCES `USERS` (`id`),
  CONSTRAINT `f_w2` FOREIGN KEY (`video_id`) REFERENCES `VIDEO` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ============================================================
-- SEED: tai khoan test (mat khau tat ca: 123456)
-- ============================================================
INSERT INTO `USERS` (id, username, email, password, role, avatar) VALUES
  ('00000000-0000-0000-0000-000000000001', 'admin', 'admin@test.local', '$2b$10$Loy0TxdhoRMRArdjIftFDO8QjgLK1/Sy85yqfMcPVvfIriNq4uuOe', 'admin', '/default-avatar.png'),
  ('00000000-0000-0000-0000-000000000002', 'user1', 'user1@test.local', '$2b$10$Loy0TxdhoRMRArdjIftFDO8QjgLK1/Sy85yqfMcPVvfIriNq4uuOe', 'user', '/default-avatar.png'),
  ('00000000-0000-0000-0000-000000000003', 'user2', 'user2@test.local', '$2b$10$Loy0TxdhoRMRArdjIftFDO8QjgLK1/Sy85yqfMcPVvfIriNq4uuOe', 'user', '/default-avatar.png');

INSERT INTO `LIBRARY` (id, user_id, library_name) VALUES
  ('seed-lib-1', '00000000-0000-0000-0000-000000000001', 'Thư viện của admin'),
  ('seed-lib-2', '00000000-0000-0000-0000-000000000002', 'Thư viện của user1'),
  ('seed-lib-3', '00000000-0000-0000-0000-000000000003', 'Thư viện của user2');

-- user1 va user2 follow admin (de test thong bao video moi)
INSERT INTO `FOLLOWERS` (id, follower_id, following_id) VALUES
  ('seed-follow-1', '00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-000000000001'),
  ('seed-follow-2', '00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000001');

SET FOREIGN_KEY_CHECKS = 1;
