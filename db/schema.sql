-- ============================================================
-- 实验室预约系统 建库脚本（对应 docs/03-database.md）
-- 使用方式：mysql -u root -p < db/schema.sql
-- 说明：本脚本只建表，不插入业务数据。
--       种子数据（账号 / 实验室 / 周时段）见同目录的 db/data.sql。
--       即使不执行 data.sql，应用首次启动时 DataInitializer 也会自动创建
--       admin 与 teacher01 两个账号，保证至少能登录。
-- ============================================================

CREATE DATABASE IF NOT EXISTS lab_reservation
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE lab_reservation;
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS sys_user (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  username    VARCHAR(32)  NOT NULL COMMENT '登录名',
  password    VARCHAR(60)  NOT NULL COMMENT 'BCrypt 哈希',
  real_name   VARCHAR(32)  NOT NULL DEFAULT '' COMMENT '姓名',
  role        VARCHAR(16)  NOT NULL COMMENT 'STUDENT/TEACHER/ADMIN',
  phone       VARCHAR(20)  DEFAULT NULL,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';

CREATE TABLE IF NOT EXISTS lab (
  id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  name         VARCHAR(64)  NOT NULL COMMENT '实验室名称',
  location     VARCHAR(128) NOT NULL DEFAULT '',
  capacity     INT          NOT NULL DEFAULT 20 COMMENT '容量',
  owner_id     BIGINT UNSIGNED DEFAULT NULL COMMENT '负责教师',
  auto_approve TINYINT      NOT NULL DEFAULT 0 COMMENT '1=免审批',
  status       TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  description  VARCHAR(255) DEFAULT '',
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_owner (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实验室';

CREATE TABLE IF NOT EXISTS lab_slot (
  id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  lab_id      BIGINT UNSIGNED NOT NULL,
  day_of_week TINYINT      NOT NULL COMMENT '1=周一…7=周日',
  start_time  TIME         NOT NULL,
  end_time    TIME         NOT NULL,
  capacity    INT          NOT NULL,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1开放 0关闭',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_lab_day (lab_id, day_of_week)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='开放时段模板';

CREATE TABLE IF NOT EXISTS reservation (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id       BIGINT UNSIGNED NOT NULL COMMENT '预约人',
  lab_id        BIGINT UNSIGNED NOT NULL,
  slot_id       BIGINT UNSIGNED NOT NULL COMMENT '来源时段，仅溯源',
  reserve_date  DATE         NOT NULL,
  start_time    TIME         NOT NULL,
  end_time      TIME         NOT NULL,
  purpose       VARCHAR(100) NOT NULL COMMENT '用途',
  people_count  INT          NOT NULL DEFAULT 1,
  status        VARCHAR(16)  NOT NULL COMMENT 'PENDING/APPROVED/REJECTED/CANCELLED/COMPLETED',
  reject_reason VARCHAR(200) DEFAULT NULL,
  approver_id   BIGINT UNSIGNED DEFAULT NULL,
  approve_time  DATETIME     DEFAULT NULL,
  cancel_time   DATETIME     DEFAULT NULL,
  active_flag   TINYINT      DEFAULT 1 COMMENT '1=占用；NULL=已释放（唯一索引允许多个 NULL）',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lab_slot  (lab_id, reserve_date, start_time, active_flag),
  UNIQUE KEY uk_user_slot (user_id, reserve_date, start_time, active_flag),
  KEY idx_user_date (user_id, reserve_date),
  KEY idx_lab_date  (lab_id, reserve_date),
  KEY idx_status    (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预约记录';

CREATE TABLE IF NOT EXISTS audit_log (
  id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  operator_id   BIGINT UNSIGNED NOT NULL,
  operator_name VARCHAR(32)  NOT NULL,
  operator_role VARCHAR(16)  NOT NULL,
  action        VARCHAR(32)  NOT NULL,
  target_type   VARCHAR(32)  NOT NULL,
  target_id     BIGINT UNSIGNED DEFAULT NULL,
  detail        VARCHAR(500) DEFAULT '',
  ip            VARCHAR(45)  DEFAULT '',
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_create_time (create_time),
  KEY idx_operator (operator_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审计日志';
