CREATE DATABASE IF NOT EXISTS lab_reservation DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE lab_reservation;

DROP TABLE IF EXISTS violation_record;
DROP TABLE IF EXISTS reservation;
DROP TABLE IF EXISTS time_slot;
DROP TABLE IF EXISTS lab;
DROP TABLE IF EXISTS sys_user;

CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL UNIQUE,
  password VARCHAR(100) NOT NULL,
  real_name VARCHAR(50) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'STUDENT',
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE lab (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  lab_name VARCHAR(100) NOT NULL,
  location VARCHAR(100) NOT NULL,
  capacity INT NOT NULL DEFAULT 30,
  status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
  description VARCHAR(255)
);

CREATE TABLE time_slot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  lab_id BIGINT NOT NULL,
  slot_date DATE NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
  CONSTRAINT fk_slot_lab FOREIGN KEY (lab_id) REFERENCES lab(id)
);

CREATE TABLE reservation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  lab_id BIGINT NOT NULL,
  slot_id BIGINT NOT NULL,
  purpose VARCHAR(255) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  reject_reason VARCHAR(255),
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_res_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_res_lab FOREIGN KEY (lab_id) REFERENCES lab(id),
  CONSTRAINT fk_res_slot FOREIGN KEY (slot_id) REFERENCES time_slot(id)
);

CREATE TABLE violation_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  reservation_id BIGINT NOT NULL,
  reason VARCHAR(255) NOT NULL,
  occurred_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_vio_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_vio_res FOREIGN KEY (reservation_id) REFERENCES reservation(id)
);

INSERT INTO sys_user (username, password, real_name, role) VALUES
('student1', '123456', '刘政', 'STUDENT'),
('admin1', '123456', '实验室管理员', 'ADMIN');

INSERT INTO lab (lab_name, location, capacity, status, description) VALUES
('计算机基础实验室', '实验楼A201', 40, 'AVAILABLE', 'Java/数据库课程实验室'),
('网络工程实验室', '实验楼B305', 30, 'AVAILABLE', '网络与路由交换实验');

INSERT INTO time_slot (lab_id, slot_date, start_time, end_time, status) VALUES
(1, '2026-12-23', '08:00:00', '10:00:00', 'OPEN'),
(1, '2026-12-23', '10:10:00', '12:00:00', 'OPEN'),
(2, '2026-12-23', '14:00:00', '16:00:00', 'OPEN');
