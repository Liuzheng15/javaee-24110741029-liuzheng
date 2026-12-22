# 实验室预约系统（Lab Reservation System）

《Java EE 及高级开发课程设计》课程设计项目。学生自助预约实验室时段，教师 / 管理员审批并维护资源。

| 项 | 内容 |
| --- | --- |
| 题目 | **《实验室预约系统》** |
| 选题方式 | 自选（抽题编号：自选 / 无） |
| 难度自评 | 中等偏上：三角色权限叠加与数据范围、时段冲突并发控制、预约状态机 |
| 验收要点 | 跑通「学生预约 → 教师审批 → 取消释放时段」；同室同时段并发只成功一条；三角色入口隔离、越权可拒 |
| 当前状态 | M1–M6 全部完成，28 个单元测试 + 29 项端到端验证通过 |
| 文档状态 | 汇编版（答辩前工作稿），答辩仓库打 `v1.0` 标签时对应 |

## 技术栈

| 层次 | 选型 |
| --- | --- |
| 语言 / 构建 | JDK 17、Maven 3.9+ |
| 框架 | Spring Boot 3.4.1、Spring MVC |
| 持久层 | MyBatis-Plus 3.5.9（单表用 BaseMapper，条件更新与释放槽位手写 SQL） |
| 数据库 | MySQL 8 |
| 视图 | Thymeleaf + Bootstrap 5（CDN） |
| 会话 / 权限 | HttpSession + 登录/角色两个拦截器（不引 Spring Security） |
| 测试 | JUnit 5 + Mockito（固定 Clock 测时间规则） |

单体分层：`Controller → Service → Mapper`，`Entity / DTO / VO` 分离。

## 快速开始

### 1. 环境

- **JDK 17**（必需，Spring Boot 3.x 最低要求；JDK 11 无法编译）。已在 Temurin 17.0.21.1 上完成编译、测试与启动验证。
- MySQL 8.0+，Maven 3.6+。

### 2. 初始化数据库

```bash
# 建表（脚本内含 CREATE DATABASE）
mysql -u root -p --default-character-set=utf8mb4 < db/schema.sql

# 种子数据：2 个账号 + 2 个实验室 + 每周 140 个时段
mysql -u root -p --default-character-set=utf8mb4 < db/data.sql
```

执行后应看到 `users 2 / labs 2 / slots 140`。**没有种子数据就没有可预约时段**，演示时务必先执行 `db/data.sql`。

### 3. 配置

`src/main/resources/application.yml` 已改为环境变量覆盖，仓库内不含真实凭据：

```yaml
url: jdbc:mysql://localhost:3306/${DB_NAME:lab_reservation}?...
username: ${DB_USERNAME:root}
password: ${DB_PASSWORD:123456}
```

本机演示可直接用默认值；换机或改密码时设置 `DB_USERNAME` / `DB_PASSWORD` / `DB_NAME`，不改代码。

### 4. 启动

```bash
mvn spring-boot:run
# 或打包后：mvn clean package -DskipTests && java -jar target/lab-reservation-*.jar
```

IDEA 中运行 `LabReserveApplication`，Project SDK 与 Maven Runner 的 JRE 均选 JDK 17。

访问 <http://localhost:8080>。详细步骤与常见问题见 [部署说明](docs/部署说明.md)。

### 5. 初始账号

| 账号 | 密码 | 角色 | 说明 |
| --- | --- | --- | --- |
| admin | 123456 | 管理员 | 全部管理权限 |
| teacher01 | 123456 | 教师 | 两个演示实验室的负责人 |
| 学生 | 自行注册 | 学生 | 注册页只产生学生；教师/管理员账号在后台创建 |

> 若未执行 `db/data.sql`，首次启动且 `sys_user` 为空时 `DataInitializer` 也会创建 admin 与 teacher01，但此时没有实验室数据。**登录后请先改密码。**

## 功能清单

| 角色 | 功能 | 入口 |
| --- | --- | --- |
| 学生 | 注册、登录、改密 | `/login`、`/register`、`/password` |
| 学生 | 浏览实验室、查看某日占用表 | `/labs`、`/labs/{id}?date=` |
| 学生 | 提交预约、我的预约、取消预约 | `/reservations`、`/my/reservations` |
| 教师 | 审批本室预约（通过/驳回）、强制取消 | `/teacher/approvals` |
| 教师 | 查看并配置本人负责实验室的时段 | `/teacher/labs` |
| 管理员 | 实验室增删改、启停、负责人、免审批开关 | `/admin/labs` |
| 管理员 | 时段配置、一键生成 | `/admin/labs/{id}/slots` |
| 管理员 | 全量预约查询、审批、强制取消 | `/admin/reservations` |
| 管理员 | 用户管理（新建账号、禁用、重置密码） | `/admin/users` |
| 管理员 | 审计日志 | `/admin/audits` |
| 通用 | 占用表 JSON 接口 | `/api/labs/{id}/slots?date=` |

> **权限口径**：教师仅有三项管理能力 —— 本室审批、本室时段配置、本室强制取消。实验室信息（容量、免审批开关、负责人）与审计日志仅管理员可操作。

## 关键业务规则实现位置

| 规则 | 实现 | 位置 |
| --- | --- | --- |
| 同室同时段不可重复（BR-01） | 唯一索引 `uk_lab_slot` + `active_flag`（1=占用，NULL=释放） | `db/schema.sql`、`ReservationServiceImpl.create` |
| 同一学生同时段不可跨室重复（BR-09） | 唯一索引 `uk_user_slot` + 服务层区间重叠校验 | 同上 |
| 只能预约未来（BR-02） | 提前量 30 分钟，时间来自注入的 `Clock` | `ReservationServiceImpl.create` |
| 开始前 2 小时不可自行取消（BR-06） | 服务层时间比较 | `ReservationServiceImpl.cancel` |
| 只能操作自己的预约（BR-07） | Session 取 userId，后端比对归属 | `ReservationServiceImpl.cancel/detail` |
| 教师只能管本室（数据范围） | `lab.owner_id` 强制校验 | `LabServiceImpl.checkScope` |
| 状态机终态不可逆（BR-05） | 枚举自校验 + `UPDATE ... WHERE status=旧状态` | `ReservationStatus`、`ReservationMapper` |
| 免审批（BR-12） | `lab.auto_approve` 决定初始状态 | `ReservationServiceImpl.create` |
| 时段不得重叠（BR-13） | 服务层区间校验 | `SlotServiceImpl.overlaps` |
| 审计（BR-11） | 显式调用 `AuditService.record`，失败不影响主事务 | `AuditServiceImpl` |

## 测试

```bash
# 单元测试：28 个用例
mvn test

# 端到端：29 项（需先启动应用并导入 db/data.sql）
python scripts/verify-e2e.py
```

| 类型 | 规模 | 结果 | 材料 |
| --- | --- | --- | --- |
| 单元测试 | 28 | 全通过 | [测试用例集](docs/测试/测试用例集.md) |
| 端到端 | 29 项 | 全通过（首轮 1 项失败已定位为脚本问题） | [测试报告](docs/测试/测试报告.md) |
| 并发 | 20 线程抢同一时段 | 仅 1 条成功 | 同上 |
| 缺陷记录 | 7 项（含 2 项脚本问题） | 全部已修复 | [缺陷与回归记录](docs/测试/缺陷与回归记录.md) |

**环境差异说明**：功能与端到端验证在 JDK 24（`release 17`）下完成；安装 JDK 17 后补做了编译、单元测试、启动与登录验证。两类结果一致，但环境不同，报告中有明确标注。

## 目录结构

```
src/main/java/com/example/labreserve
├─ common/        Result、BizException、GlobalExceptionHandler、LoginUser、角色与状态枚举
├─ config/        Clock/BCrypt Bean、MyBatis-Plus 分页、拦截器注册
├─ interceptor/   LoginInterceptor（登录态）、RoleInterceptor（角色）
├─ controller/    认证、首页、实验室浏览、预约
│  ├─ admin/      实验室、时段、预约、用户、审计
│  ├─ teacher/    本室实验室、本室审批
│  └─ api/        占用表 JSON
├─ service/       六个业务接口
├─ mapper/        各表 Mapper（条件更新手写 SQL）
├─ entity/ dto/ vo/
└─ bootstrap/     DataInitializer

src/main/resources
├─ templates/     23 个页面
├─ static/css/
└─ application.yml

db/              schema.sql（建表）、data.sql（种子数据）
scripts/         verify-e2e.py（端到端可复现脚本）
docs/            设计文档、测试材料、过程材料
src/test/java    单元测试
```

## 文档索引

| 类别 | 文档 | 说明 |
| --- | --- | --- |
| **汇总** | [课程设计文档（总览）](docs/00-总览-课程设计文档.md) | 七章汇编版，每章标注阶段、原始文档与对应代码 |
| 设计 | [需求规格](docs/01-requirements.md) | 边界、三角色、16 用例、状态机、BR 规则、AC 验收 |
| 设计 | [分层架构与 ADR](docs/02-architecture.md) | ADR-01~10，含放弃的方案与理由 |
| 设计 | [数据库设计](docs/03-database.md) | 5 张表、索引、DDL |
| 设计 | [接口清单](docs/04-api.md) | 40 余个路由、权限矩阵、调用链、实现差异 |
| 运行 | [部署说明](docs/部署说明.md) | 环境、建库、配置、启动、常见问题、Git 规范 |
| 测试 | [测试用例集](docs/测试/测试用例集.md) | 28 单测 + 29 端到端，与需求的覆盖映射 |
| 测试 | [测试报告](docs/测试/测试报告.md) | 环境、结果、覆盖与未覆盖、结论 |
| 测试 | [缺陷与回归记录](docs/测试/缺陷与回归记录.md) | 7 项缺陷、回归轮次、复现命令 |
| 过程 | [工程总结报告](docs/工程总结报告.md) | 需求/设计/实现/测试/不足/改进 |
| 过程 | [中期检查](docs/中期检查.md) | 第 6 周、第 10 周完成度与整改 |
| 过程 | [评语整改台账](docs/评语整改台账.md) | 17 条评语、闭环率 88%、未闭环原因 |
| 答辩 | [答辩材料](docs/答辩材料.md) | PPT 大纲、演示步骤、记录模板、必问方向（陈述由本人完成） |
| 记录 | [AI 协作记录](AI_LOG.md) | 每次协作的时间、产出、采纳与修改情况 |

## 核心设计要点

1. **提交即占位**：`PENDING` 就占用时段，冲突在入口被唯一索引拦下，审批只做状态确认。
2. **`active_flag` 用 1 与 NULL**：MySQL 唯一索引对 NULL 不去重，已释放记录可无限多；用 0 会导致该时段永久不可约。
3. **条件更新防重复审批**：`UPDATE ... WHERE status = 旧状态`，影响行数为 0 即返回 409。

## 已知限制（主动说明）

- 提交即占位：学生连提多条待审批会占用时段，靠取消时限与审批约束缓解；信用分属扩展点。
- 未做签到与爽约（NO_SHOW）、消息推送、支付、硬件联动。
- CSRF token 未加，已在测试报告中列为未覆盖项。
- `COMPLETED` 的自动结转未加定时任务：记录仍显示「已通过」，但占用表按时间自动置为不可约。
- 会话基于单机内存，多实例部署需改共享会话。
- 未做浏览器逐页视觉核对与性能压测。

## Git 仓库规范

| 项 | 约定 |
| --- | --- |
| 仓库名 | `javaee-cd-2025-学号-姓名` |
| 分支 | `main`（可运行）→ `dev`（集成）→ `feature/模块名` |
| 提交格式 | `类型(范围): 说明`，如 `feat(reservation): 增加取消时限校验` |
| 标签 | `v0.1` 需求冻结、`v0.2` 架构评审、`v0.5` 中期、`v1.0` 答辩 |
| 频率 | 每周不少于 3 次有效提交，避免期末集中提交 |

## AI 工具使用声明

本项目在课程设计过程中使用了 **AI 编程助手（TraeCode）** 作为辅助工具，特此声明：

1. **使用范围**：需求梳理与文档草稿、架构方案对比、数据库与接口设计建议、代码骨架与局部实现、报错排查建议、测试脚本编写。
2. **人工把控**：AI 产出的内容均经本人阅读、修改，并在本地实际运行验证后才纳入项目；架构与业务规则的最终决策由本人做出。
3. **未使用 AI 的部分**：答辩陈述与问答准备由本人独立完成；测试结论均来自本机真实执行，未使用 AI 生成的数据或结果。
4. **可追溯性**：每次实质性协作均记录在 [AI_LOG.md](AI_LOG.md)（时间 / 工具 / 目的 / 提示要点 / 产出摘要 / 采纳与修改情况）。
5. **责任声明**：本人对提交的全部代码与文档内容负责，理解并能解释其中的关键逻辑。
