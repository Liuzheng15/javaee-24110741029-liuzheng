# 第二阶段（二）：数据库设计

> 承接 [02-architecture.md](02-architecture.md) 的 ADR-02、ADR-07。
> DDL 只作为设计说明，**已在 `db/schema.sql` 落地**。

---

## 1. 表清单

| 表 | 说明 | 数据量级 |
| --- | --- | --- |
| `sys_user` | 用户（学生 / 教师 / 管理员） | ≤ 500 |
| `lab` | 实验室 | ≤ 30 |
| `lab_slot` | 开放时段模板（按星期） | ≤ 30 × 7 × 14 |
| `reservation` | 预约记录 | ≤ 5 万 |
| `audit_log` | 审计日志 | 随操作增长 |

关系：

```
sys_user 1 ──< N lab            （owner_id：教师负责的实验室）
lab      1 ──< N lab_slot       （一个实验室的周时段模板）
lab      1 ──< N reservation
sys_user 1 ──< N reservation    （预约人）
lab_slot 1 ──< N reservation    （来源时段，仅溯源）
sys_user 1 ──< N audit_log      （操作人）
```

**不建物理外键**：课程项目里外键会让删改数据变复杂，也挡住"删除实验室前先检查是否有预约"这类业务提示。用应用层校验 + 索引保证引用完整性，并在文档中说明这一取舍。

---

## 2. 表结构

### 2.1 `sys_user`

| 字段 | 类型 | 允许空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | 自增 | 主键 |
| username | VARCHAR(32) | 否 | | 登录名，唯一 |
| password | VARCHAR(60) | 否 | | BCrypt 哈希（固定 60 字符） |
| real_name | VARCHAR(32) | 否 | '' | 姓名 |
| role | VARCHAR(16) | 否 | | `STUDENT` / `TEACHER` / `ADMIN` |
| phone | VARCHAR(20) | 是 | NULL | 联系方式 |
| status | TINYINT | 否 | 1 | 1 启用 / 0 禁用 |
| create_time | DATETIME | 否 | CURRENT_TIMESTAMP | |
| update_time | DATETIME | 否 | ON UPDATE | |

**索引**：`uk_username (username)` 唯一。

> 用户名唯一性交给数据库：注册接口先查再插仍有并发窗口，唯一索引才是终态保证（与 ADR-02 同一思路）。

### 2.2 `lab`

| 字段 | 类型 | 允许空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | 自增 | 主键 |
| name | VARCHAR(64) | 否 | | 实验室名称 |
| location | VARCHAR(128) | 否 | '' | 位置 |
| capacity | INT | 否 | 20 | 容量（人数上限） |
| owner_id | BIGINT UNSIGNED | 是 | NULL | 负责教师 `sys_user.id`，NULL 表示直管 |
| auto_approve | TINYINT | 否 | 0 | 1 = 预约免审批直接通过 |
| status | TINYINT | 否 | 1 | 1 启用 / 0 停用 |
| description | VARCHAR(255) | 是 | '' | 简介 |
| create_time / update_time | DATETIME | 否 | | |

**索引**：`idx_owner (owner_id)`——教师端所有查询都会带这个条件。

> `auto_approve` 放在实验室上而不是全局配置：不同实验室的管理强度本来就不同，这是 BR-12 的落点。

### 2.3 `lab_slot`

| 字段 | 类型 | 允许空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | 自增 | 主键 |
| lab_id | BIGINT UNSIGNED | 否 | | 所属实验室 |
| day_of_week | TINYINT | 否 | | 1=周一 … 7=周日（与 `LocalDate.getDayOfWeek().getValue()` 对齐） |
| start_time | TIME | 否 | | 开始时间 |
| end_time | TIME | 否 | | 结束时间，必须 > start_time |
| capacity | INT | 否 | | 该时段容量，≤ `lab.capacity` |
| status | TINYINT | 否 | 1 | 1 开放 / 0 关闭 |
| create_time | DATETIME | 否 | | |

**索引**：`idx_lab_day (lab_id, day_of_week)`。

**约束（应用层）**：
- `start_time < end_time`；
- 同一 `lab_id + day_of_week` 下**时段不得重叠**（BR-13），由 Service 做区间校验（E-16 / AC-21）；
- `capacity <= lab.capacity`。

> 为什么不给 `lab_slot` 也加唯一索引？重叠不是"相等"，`(lab_id, day_of_week, start_time)` 唯一只能防完全相同的起点，10:00-11:00 与 10:30-11:30 依然能插进去。区间重叠只能用服务层判断（配置频率极低，无并发压力）。

### 2.4 `reservation`（核心表）

| 字段 | 类型 | 允许空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | 自增 | 主键 |
| user_id | BIGINT UNSIGNED | 否 | | 预约人 |
| lab_id | BIGINT UNSIGNED | 否 | | 实验室 |
| slot_id | BIGINT UNSIGNED | 否 | | 来源时段（溯源用，允许模板后来被改） |
| reserve_date | DATE | 否 | | 预约日期 |
| start_time | TIME | 否 | | 开始时间（冗余自时段） |
| end_time | TIME | 否 | | 结束时间（冗余自时段） |
| purpose | VARCHAR(100) | 否 | | 用途 |
| people_count | INT | 否 | 1 | 使用人数 |
| status | VARCHAR(16) | 否 | | `PENDING`/`APPROVED`/`REJECTED`/`CANCELLED`/`COMPLETED` |
| reject_reason | VARCHAR(200) | 是 | NULL | 驳回原因 |
| approver_id | BIGINT UNSIGNED | 是 | NULL | 审批人 |
| approve_time | DATETIME | 是 | NULL | 审批时间 |
| cancel_time | DATETIME | 是 | NULL | 取消时间 |
| **active_flag** | TINYINT | **是** | 1 | 1 = 占用槽位；**NULL = 已释放** |
| create_time / update_time | DATETIME | 否 | | |

**索引**：

| 名称 | 列 | 作用 |
| --- | --- | --- |
| `uk_lab_slot` | (lab_id, reserve_date, start_time, active_flag) | BR-01：同室同日同起始时间只能 1 条有效 |
| `uk_user_slot` | (user_id, reserve_date, start_time, active_flag) | BR-09：同一学生同一时刻只能 1 条有效 |
| `idx_user_date` | (user_id, reserve_date) | "我的预约"、学生区间校验 |
| `idx_lab_date` | (lab_id, reserve_date) | 占用表查询 |
| `idx_status` | (status) | 待审批列表、审批条件更新 |

#### `active_flag` 为什么是"1 或 NULL"，为什么不能是"1 或 0"

MySQL 唯一索引对 `NULL` 的处理是"每个 NULL 都不相同"，所以同一时段可以有任意多条 `active_flag IS NULL` 的历史记录；而 `0` 是具体值，两条已取消记录会直接撞唯一索引，导致**取消过一次的时段再也约不了**。

取消 / 驳回 / 完成时执行的是：

```sql
UPDATE reservation SET status = #{new}, active_flag = NULL, cancel_time = NOW()
WHERE id = #{id} AND status = #{oldStatus}
```

注意这里**不能用** MP 的 `updateById`——它默认跳过 null 字段，`active_flag` 永远置不成 NULL（ADR-05 的代价）。

#### 状态与 `active_flag` 的对应关系（必须自洽）

| status | active_flag | 是否占用时段 |
| --- | --- | --- |
| PENDING | 1 | 是 |
| APPROVED | 1 | 是 |
| REJECTED | NULL | 否 |
| CANCELLED | NULL | 否 |
| COMPLETED | NULL | 否（时段已过，释放无副作用） |

> 如果哪天发现 `COMPLETED` 也置 NULL 会让"历史占用"统计失真，应改成保留 1 并用 `status` 过滤——这是设计上的可讨论点，答辩时可以主动提。

### 2.5 `audit_log`

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT UNSIGNED | 否 | 主键 |
| operator_id | BIGINT UNSIGNED | 否 | 操作人 |
| operator_name | VARCHAR(32) | 否 | 操作人姓名（冗余，防用户改名后追溯失真） |
| operator_role | VARCHAR(16) | 否 | 操作时角色 |
| action | VARCHAR(32) | 否 | `APPROVE`/`REJECT`/`FORCE_CANCEL`/`LAB_UPDATE`/`SLOT_UPDATE`/`USER_STATUS` |
| target_type | VARCHAR(32) | 否 | `RESERVATION`/`LAB`/`SLOT`/`USER` |
| target_id | BIGINT UNSIGNED | 是 | 目标主键 |
| detail | VARCHAR(500) | 是 | 摘要，如 `PENDING→APPROVED` |
| ip | VARCHAR(45) | 是 | 兼容 IPv6 |
| create_time | DATETIME | 否 | |

**索引**：`idx_create_time (create_time)`、`idx_operator (operator_id)`。

> 只记录**写操作**，不记录查询。查询日志属于运维监控范畴，用 logback 输出即可，不必入库。

---

## 3. 参考 DDL

```sql
CREATE DATABASE IF NOT EXISTS lab_reservation
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE lab_reservation;

CREATE TABLE sys_user (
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

CREATE TABLE lab (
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

CREATE TABLE lab_slot (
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

CREATE TABLE reservation (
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

CREATE TABLE audit_log (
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
```

---

## 4. 初始化数据（种子数据，非测试结果）

| 数据 | 说明 |
| --- | --- |
| 1 个管理员 `admin` | 密码需在阶段三用 `BCryptPasswordEncoder` 生成真实哈希后写入，**不要照抄文档里的占位符** |
| 2 个实验室 | `计算机基础实验室`（容 40，需审批）、`网络工程实验室`（容 30，设 `auto_approve=1`）用于演示免审批分支 |
| 时段 | 每个实验室按周一至周五 08:00–22:00 每小时一节，共 14 节/天 |

> 这些是**初始演示数据**，与"测试结果"无关；任何压测/并发数据都必须由你在本地实际跑出来再写进测试记录。

---

## 5. 你需要能讲清的 3 个数据库点

1. **两个唯一索引 + `active_flag` 用 NULL 而不是 0**：为什么 NULL 能"重复"，为什么 0 会导致取消过的时段再也约不了。
2. **`updateById` 置不了 NULL**：MP 默认跳过 null 字段，所以释放槽位必须手写 SQL。
3. **为什么 `lab_slot` 不加唯一索引**：唯一索引只能防"完全相同"，防不了区间重叠，所以重叠靠服务层校验（BR-13）。
