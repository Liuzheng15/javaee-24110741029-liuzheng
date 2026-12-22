-- ============================================================
-- 种子数据（演示用）：2 个账号 + 2 个实验室 + 每室每周 70 个时段
--
-- 使用方式：
--   mysql -u root -p lab_reservation < db/data.sql
--
-- 账号：
--   admin     / 123456  （管理员）
--   teacher01 / 123456  （教师，同时是两个实验室的负责人）
--
-- password 列存的是 BCrypt 哈希，由 spring-security-crypto 的
-- BCryptPasswordEncoder 现场生成并校验通过（verify=true），不是手写编造。
--
-- 幂等性设计：
--   账号     —— INSERT IGNORE（username 唯一索引）
--   实验室   —— ON DUPLICATE KEY UPDATE（主键 1、2）
--   周时段   —— 先删除演示实验室的旧时段再重建
--
-- 注意：若这两个演示实验室已经产生过预约记录，重跑本脚本会让预约的
--       slot_id 指向不存在的时段。**建议只在初始化空库时执行一次。**
-- ============================================================

USE lab_reservation;
SET NAMES utf8mb4;

-- ---------- 1. 账号 ----------
INSERT IGNORE INTO sys_user (id, username, password, real_name, role, phone, status) VALUES
(1, 'admin',     '$2a$10$K/mKFD98m8iUpPZmas.ovO6Uemakw47GoVRaxpinkjEdqYAfY6oFq', '系统管理员', 'ADMIN',   NULL, 1),
(2, 'teacher01', '$2a$10$K/mKFD98m8iUpPZmas.ovO6Uemakw47GoVRaxpinkjEdqYAfY6oFq', '张老师',     'TEACHER', NULL, 1);

-- ---------- 2. 实验室 ----------
INSERT INTO lab (id, name, location, capacity, owner_id, auto_approve, status, description) VALUES
(1, '计算机基础实验室', '实验楼 A302', 40, 2, 0, 1, '课程实验与上机，提交后需教师审批'),
(2, '网络工程实验室',   '实验楼 B201', 30, 2, 1, 1, '免审批实验室，提交即通过，用于对比演示')
ON DUPLICATE KEY UPDATE
  name         = VALUES(name),
  location     = VALUES(location),
  capacity     = VALUES(capacity),
  owner_id     = VALUES(owner_id),
  auto_approve = VALUES(auto_approve),
  status       = VALUES(status),
  description  = VALUES(description);

-- ---------- 3. 周时段 ----------
-- 周一至周五，08:00 开始，每小时一节，最后一节 21:00-22:00
-- 每室 5 天 × 14 节 = 70 节，两室共 140 节
DELETE s FROM lab_slot s WHERE s.lab_id IN (1, 2);

INSERT INTO lab_slot (lab_id, day_of_week, start_time, end_time, capacity, status)
SELECT l.id,
       d.d,
       ADDTIME(CAST('08:00:00' AS TIME), SEC_TO_TIME(h.n * 3600)),
       ADDTIME(CAST('08:00:00' AS TIME), SEC_TO_TIME((h.n + 1) * 3600)),
       l.capacity,
       1
FROM lab l
CROSS JOIN (SELECT 1 AS d UNION ALL SELECT 2 UNION ALL SELECT 3
            UNION ALL SELECT 4 UNION ALL SELECT 5) d
CROSS JOIN (SELECT 0 AS n UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
            UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6
            UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
            UNION ALL SELECT 10 UNION ALL SELECT 11 UNION ALL SELECT 12
            UNION ALL SELECT 13) h
WHERE l.id IN (1, 2);

-- ---------- 校验（执行后应看到 2 个用户、2 个实验室、140 个时段）----------
SELECT (SELECT COUNT(*) FROM sys_user)  AS users,
       (SELECT COUNT(*) FROM lab)       AS labs,
       (SELECT COUNT(*) FROM lab_slot)  AS slots;
