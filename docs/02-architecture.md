# 第二阶段（一）：分层架构与技术选型 ADR

> 承接 [01-requirements.md](01-requirements.md) v0.2 的已确认决策。
> 本文只给**结构与决策**，不含业务代码。代码在第三阶段按模块逐个产出。

---

## 1. 架构总览

单体分层，一个 Spring Boot 进程 + 一个 MySQL：

```
浏览器（Thymeleaf 渲染的 HTML + 少量 fetch）
        │  HTTP
┌───────▼──────────────────────────────────────────────┐
│ Filter 链：CharacterEncodingFilter、HiddenHttpMethodFilter │
├──────────────────────────────────────────────────────┤
│ Interceptor：LoginInterceptor（登录态）                   │
│              RoleInterceptor（角色 + /admin /teacher 前缀）│
├──────────────────────────────────────────────────────┤
│ Controller（参数绑定、调用 Service、组装 Model/Result）      │
├──────────────────────────────────────────────────────┤
│ Service（业务规则、事务边界、状态机、数据范围校验）            │
├──────────────────────────────────────────────────────┤
│ Mapper（MyBatis-Plus BaseMapper + 少量自定义 SQL）         │
└───────┬──────────────────────────────────────────────┘
        │ JDBC（HikariCP）
   ┌────▼─────┐
   │ MySQL 8  │  ← 唯一索引是并发一致性的最后一道防线
   └──────────┘
```

横切：`@Transactional`（Service 层）、`GlobalExceptionHandler`（统一异常）、`@AuditLog` + AOP（审计）、`Clock`（可测试的时间源）、`Result<T>`（JSON 统一响应）。

---

## 2. 包结构与职责边界

```
com.example.labreserve
├─ LabReserveApplication.java
├─ common/          Result、BizException、GlobalExceptionHandler、LoginUser、RoleEnum、ReservationStatus
├─ config/          WebConfig（拦截器注册）、MybatisPlusConfig（分页插件）、AppConfig（Clock、PasswordEncoder）
├─ interceptor/     LoginInterceptor、RoleInterceptor
├─ bootstrap/       DataInitializer（首次启动且用户表为空时创建管理员与教师账号）
├─ controller/      页面控制器（返回视图名 / 重定向）
│  ├─ admin/        管理端控制器（实验室、时段、预约、用户、审计）
│  ├─ teacher/      教师端控制器（本室实验室、本室审批）
│  └─ api/          JSON 控制器（占用表）
├─ service/         接口（Auth / Lab / Slot / Reservation / User / Audit）
├─ service/impl/    实现（业务规则都在这里）
├─ mapper/          Mapper 接口（条件更新、释放槽位为手写 SQL）
├─ entity/          数据库映射对象
├─ dto/             入参对象（带 Bean Validation 注解）
└─ vo/              出参对象（页面/JSON 用，绝不返回 password 字段）

db/                 schema.sql（建表）、data.sql（种子数据）—— 位于项目根目录
src/main/resources
├─ templates/       login、register、password、lab、reservation、teacher、admin、home、error
├─ static/css/      少量自定义样式
└─ application.yml
```

> **与实际代码的差异说明**：早期设计中的 `audit/`（`@AuditLog` + AOP）未采用，
> 实现改为 `service/AuditService` 显式调用（理由见 ADR-10 的实现修订）；
> `src/main/resources/mapper/` 下的 XML 当前也**没有使用**，复杂语句用注解 SQL 写在 Mapper 接口上。

| 包 | 职责 | 允许依赖 |
| --- | --- | --- |
| controller | 参数绑定、调用 Service、跳转/返回 | service、dto、vo |
| service | 业务规则、事务、状态机、数据范围 | mapper、entity、common |
| mapper | 只做 SQL | entity |
| common/config/interceptor | 基础设施 | 不反向依赖 service |

### 五条硬规则（代码走查时逐条对照，也是答辩时的"分层"说辞）

1. **Controller 不写业务**：不出现状态判断、不直接调 Mapper、不出现 `if (reservation.getStatus()...)`。
2. **Service 不碰 Web**：不出现 `HttpServletRequest`、`Model`、`RedirectAttributes`、`HttpSession`；当前用户由 Controller 以 `LoginUser` 对象传入。
3. **Entity 不出 Controller**：对外一律 `VO`，Entity 只在 Service/Mapper 之间流动。
4. **跨表写由一个 Service 编排**：`ReservationService` 可以调 `LabService`/`SlotService` 的**只读**方法，反向不允许（防循环依赖）。
5. **事务只在 Service 层开**，且只加在"写"方法上；查询方法不加 `@Transactional`。

---

## 3. 请求处理链路（以"提交预约"为例）

```
POST /reservations
 → CharacterEncodingFilter（UTF-8）
 → LoginInterceptor：Session 无 loginUser → 302 /login?redirect=/reservations
 → RoleInterceptor：/reservations 仅需登录，放行
 → ReservationController.create(ReservationCreateDTO dto, HttpSession session)
      · @Validated 触发 Bean Validation（人数 > 0、用途非空、日期格式）
      · 从 session 取 LoginUser
 → ReservationService.create(dto, loginUser)   @Transactional(rollbackFor = Exception.class)
      ① 实验室存在且启用
      ② 时段属于该实验室且该日开放
      ③ 未来时间校验（Clock）
      ④ 容量校验
      ⑤ 冲突预检（给友好提示）
      ⑥ 该生当日区间重叠校验（BR-09）
      ⑦ insert（唯一索引兜底）
      ⑧ 按 autoApprove 决定 PENDING / APPROVED
      ⑨ 审计
 → 成功：redirect:/my/reservations + flash 提示（PRG，防刷新重复提交）
 → 失败：BizException → GlobalExceptionHandler → 页面显示错误、表单数据回填
```

**为什么用 PRG（Post-Redirect-Get）**：表单 POST 后直接渲染页面，用户刷新就会重复提交；重定向后刷新只是 GET。这是防重复提交的第一层，第二层是唯一索引，第三层是前端按钮禁用。

---

## 4. ADR

> 每条 ADR 的固定结构：背景 → 候选方案 → 决策 → 放弃理由 → 代价。答辩问"为什么这么选"时，**说放弃理由比说选择理由更有说服力**。

### ADR-01 分层结构：三层 + DTO/VO 转换

**背景**：课程要求"分层清晰"，同时要最小可运行。

**候选**：
| 方案 | 优点 | 缺点 |
| --- | --- | --- |
| A. Controller 里直接用 MP 的 `IService` 写业务 | 代码量最少 | 无业务层，事务与规则散落，等于没分层 |
| B. 三层（Controller/Service/Mapper）+ DTO/VO | 职责清晰、可单测 | 多写转换代码 |
| C. DDD 四层（domain/application/infrastructure） | 最"专业" | 聚合根、仓储接口等对 5 张表的小系统是纯负担 |

**决策**：B。

**放弃理由**：A 无法通过"分层"的课程考察；C 的领域建模成本远超业务复杂度，且评审一问"你的聚合根边界依据是什么"很容易答不上来。

**代价**：Entity ↔ VO 的手工转换代码变多（不引入 MapStruct，字段就十几个，手写更直观）。

---

### ADR-02 并发模型：提交即占位 + 数据库唯一索引

**背景**：BR-01/BR-09 要求同一时段不能重复预约，且并发 20 请求只能成功 1 个。

**候选**：
| 方案 | 能否真正防重 | 代价 |
| --- | --- | --- |
| A. 先 `select` 判断再 `insert` | 不能，两个请求可能同时查到"没有" | 零，但正确性靠运气 |
| B. `SELECT ... FOR UPDATE` 悲观锁 | 能 | 必须包在事务里；锁的是索引记录，写法不当会锁全表/死锁；QPS 低 |
| C. `synchronized` / `ReentrantLock` | 单 JVM 内能 | 多实例失效；锁粒度粗（整个创建方法串行） |
| D. Redis 分布式锁 | 能 | 引入中间件、锁续期、宕机释放等一堆问题 |
| E. **唯一索引 + 捕获冲突** | 能（数据库层强制） | 需要设计"释放槽位"的表示法 |

**决策**：E。并采用 **提交即占位**：预约一创建就占用槽位（`active_flag = 1`），`PENDING` 与 `APPROVED` 都算占用；取消/驳回时把 `active_flag` 置 `NULL` 释放。

**关键实现**：`UNIQUE KEY uk_lab_slot(lab_id, reserve_date, start_time, active_flag)`。MySQL 的唯一索引**允许多行 NULL**，所以"已释放"的记录不会互相冲突——这是选择 `NULL` 而不是 `0` 的原因（用 `0` 会导致同一个时段第二次预约直接插不进去）。

**放弃理由**：A 是错的；B 能work但把并发问题从"约束"降级成"锁策略"，且学生很难讲清 InnoDB 的锁范围；C 在单机确实有效，但"为什么单机就不用锁"恰恰说明锁不是必需品，属于多余复杂度；D 为一个 5 张表的课设引入 Redis，性价比极低。

**代价（必须主动说明，这是设计诚实度）**：
- 提交即占位意味着"恶意占位"可能发生：学生连提 5 条 PENDING 把时段占满。缓解手段是取消时限 + 单日预约次数上限（E-05，可配）；彻底解决需要信用分/黑名单，已列入扩展点。
- 因为 `PENDING` 已占位，**审批阶段不存在"抢同一时段"的竞争**：同一时段不可能有两条有效预约。因此审批的并发风险只剩下"同一预约被点两次"。这一点在原需求文档的 E-08/AC-12 里写得不准确，已在 v0.3 勘误。

---

### ADR-03 状态流转：枚举 + 条件更新

**背景**：BR-05 要求终态不可逆、非法转移拒绝，且要防"两人同时审批同一条"。

**候选**：
| 方案 | 说明 |
| --- | --- |
| A. Service 里散落 `if/else` 判断状态 | 规则分散，改一处漏三处 |
| B. Spring StateMachine | 官方组件，配置重、概念多（State/Transition/Guard/Action） |
| C. **枚举自校验 + `UPDATE ... WHERE status = 旧状态`** | 规则集中、用影响行数做乐观校验 |

**决策**：C。`ReservationStatus` 枚举内提供 `canTransitTo(target)`；更新时执行
`UPDATE reservation SET status=#{new}, ... WHERE id=#{id} AND status=#{old}`，返回 0 行即说明状态已被别人改过 → 抛 `BizException(409)`。

**放弃理由**：A 不可维护；B 对 6 个状态、8 条转移来说属于"用框架解决框架不存在的问题"，且答辩时容易被追问配置细节。

**代价**：条件更新的 SQL 要手写（不套 MP 的 `updateById`），因此这部分走 XML 或 `@Update` 注解——这是"该手写就手写"的例子。

---

### ADR-04 认证授权：Session + 两个拦截器

**背景**：需要登录态、三种角色、以及"教师只能管自己的实验室"的数据范围。

**候选**：
| 方案 | 优点 | 缺点 |
| --- | --- | --- |
| A. Spring Security | 生态标准、CSRF/会话固定等开箱 | 配置与概念成本高；数据范围仍需自定义；调试困难 |
| B. Apache Shiro | 比 Security 轻 | 额外的学习成本，Spring Boot 3 下集成资料零散 |
| C. **自写 LoginInterceptor + RoleInterceptor + BCrypt** | 完全可控、代码量小、每行都能讲 | CSRF、会话固定等要自己做 |

**决策**：C。BCrypt 只引 `spring-security-crypto` 这一个工具包（不引整个 Security 起步依赖）。

**放弃理由**：A 的过滤器链对"按 `lab.owner_id` 过滤"没有开箱支持，最终还是要自己写一行 `and owner_id = ?`——那 Security 带来的净收益就只剩"不用自己写登录"，却要付出配置成本。B 同理。

**代价与补偿措施**（必须写进文档，说明自己知道风险）：
- 登录成功后 `session.invalidate()` 再新建 session（防会话固定攻击）；
- 表单页面加 CSRF token 属于 P1，若时间不足则在文档写明"已知未覆盖"；
- 密码用 BCrypt，任何 VO 不含 password 字段。

---

### ADR-05 持久层：MyBatis-Plus

**背景**：课程技术栈要求 MyBatis 系。

**候选**：A. 纯 MyBatis + 全 XML；B. JPA/Hibernate；C. MyBatis-Plus。

**决策**：C，并约定使用边界：**单表 CRUD 用 `BaseMapper`/`LambdaQueryWrapper`，多表联查与条件更新手写 XML/@Select**。

**放弃理由**：A 的样板 XML 太多（5 张表 × 5 个方法），且易错；B 的 JPQL/动态条件在"按多个可选条件筛选预约"这类场景下不如 Wrapper 直观，且与本课程要求的 MyBatis 不符。

**代价**：MP 的 `updateById` 会跳过 null 字段，容易造成"想把某字段置空却置不掉"的坑——这正是 `active_flag` 释放槽位必须手写 SQL 的原因（要把值置成 `NULL`）。

---

### ADR-06 视图层：Thymeleaf 服务端渲染

**候选**：A. Thymeleaf；B. Vue/React + REST 前后端分离；C. JSP。

**决策**：A。

**放弃理由**：B 需要额外工程、跨域/CORS、token 管理，对"单体分层"的考察点无加分，反而分散精力；C 在 Spring Boot 内嵌 Tomcat 的可执行 jar 下对 JSP 支持有约束（`src/main/webapp` 不打进 jar），部署易踩坑。

**代价**：页面局部刷新要写一点原生 `fetch`（只有占用表一处），不引入前端框架。

---

### ADR-07 时段建模：`reserve_date + start_time + end_time` 冗余存储

**背景**：可预约时段来自 `lab_slot`（按星期配置的模板），但预约要落到具体日期。

**候选**：
| 方案 | 问题 |
| --- | --- |
| A. 预约表只存 `slot_id` + `reserve_date` | 唯一索引无法直接用到 `start_time`（要先 join），且时段模板被删改后历史预约失真 |
| B. 只存 `start_datetime` / `end_datetime` | 两条唯一索引需要函数索引或额外列，MySQL 8 支持函数索引但可读性差 |
| C. **存 `slot_id`（溯源）+ `reserve_date` + `start_time` + `end_time`（冗余）** | 少量冗余，换来索引直接可用 |

**决策**：C。

**放弃理由**：A 的历史数据会随模板变更而"漂移"，一个已完成的预约不该因为管理员改了时段模板就变了时间；B 的唯一索引写法不直观。

**代价**：模板与预约可能不一致（管理员改了模板不改历史预约）——这是**有意为之**：历史预约应保持签约时的样子。

---

### ADR-08 事务与异常：Service 层 `@Transactional` + 全局异常处理

**决策**：
- `@Transactional(rollbackFor = Exception.class)` 只加在 Service 的写方法上；
- 业务失败统一抛 `BizException(code, message)`，由 `GlobalExceptionHandler` 转成页面提示或 JSON；
- **捕获 `DuplicateKeyException` 必须在事务方法内部就地转成 `BizException` 并抛出**。

**为什么强调这点（最容易被追问的坑）**：`@Transactional` 默认只在异常**抛出**时回滚。如果在事务方法里 `try { insert } catch (DuplicateKeyException e) { return 失败结果 }`，异常被吞掉，事务会正常提交，前面的写操作不会回滚。所以 catch 之后必须 `throw new BizException(...)`。

**代价**：异常类型到 HTTP 状态的映射要维护一张表（见下文），但只有 6 类。

---

### ADR-09 时间源：注入 `java.time.Clock`

**背景**：BR-02（只能约未来）、BR-06（取消时限）都是时间敏感规则，边界值必须可测。

**候选**：A. 到处 `LocalDateTime.now()`；B. 注入 `Clock`。

**决策**：B。`AppConfig` 提供 `Clock.systemDefaultZone()`，Service 通过 `LocalDate.now(clock)` / `LocalDateTime.now(clock)` 取时间。

**放弃理由**：A 无法在单元测试里固定时间，"开始时间恰好等于 now + 30 分钟"这类边界只能靠手工点页面验证，且结果不稳定。

**代价**：多一个构造注入参数，可接受。

---

### ADR-10 审计日志：`@AuditLog` + AOP

**候选**：A. 在每个 Service 方法里显式调 `auditService.log(...)`；B. 自定义注解 + `@Aspect` 拦截。

**决策**：B。注解标注 action 与 target 类型，切面在方法成功返回后记录操作人、目标、详情。

> **实现修订（第三阶段）**：实际代码改为**显式调用 `AuditService.record(...)`**（见 `AuditServiceImpl`）。
> 原因：AOP 方案需要额外约定"业务 id 从哪个方法参数取"，属于隐式契约，出问题难定位；
> 显式调用在只有 6 个审计点的项目里更直观、更好讲。保留本节作为方案对比记录。
> 不变的原则：审计写入失败只记日志，**不能拖垮业务事务**。

**放弃理由**：A 侵入业务代码，且新增操作容易忘记记录。

**代价**：切面里拿"业务 ID"要约定（从方法参数或返回值取），只对**签名固定**的方法生效；审计写入失败必须 `try-catch` 吞掉并打日志，**不能因为日志失败而回滚业务事务**。

---

## 5. 异常到响应的映射

| 异常 | HTTP | 页面表现 | JSON 表现 |
| --- | --- | --- | --- |
| `MethodArgumentNotValidException`（Bean Validation） | 400 | 回填表单 + 字段级错误 | `{code:400, message:"人数必须大于0"}` |
| `BizException(400)` | 400 | 顶部红色提示 | 同上 |
| 未登录（拦截器判断） | 302 → /login | 跳登录，带 `redirect` 参数 | 401 |
| `BizException(403)` | 403 | 无权限页 | `{code:403, message:"无权访问"}` |
| `BizException(404)` | 404 | 404 页 | `{code:404,...}` |
| `DuplicateKeyException`（未被转换时兜底） | 409 | "该时段刚被占用，请刷新重选" | `{code:409,...}` |
| `BizException(409)` | 409 | 同状态冲突提示 | 同上 |
| 其它 `Exception` | 500 | 错误页 + traceId | `{code:500, message:"系统繁忙"}` |

> 业务码直接用 HTTP 状态码，不另建一套 `10001` 式编码表——教学项目里维护两套编码只会增加出错概率。这个取舍本身可以讲。

---

## 6. 并发与一致性策略汇总

| 风险点 | 处理 | 位置 |
| --- | --- | --- |
| 两人抢同一实验室同一时段 | 唯一索引 `uk_lab_slot` | 数据库 |
| 同一学生同时段约两个实验室 | 唯一索引 `uk_user_slot` + 服务层区间重叠校验 | 数据库 + Service |
| 同一预约被点两次"通过" | `UPDATE ... WHERE status='PENDING'`，影响 0 行即 409 | Mapper SQL |
| 重复提交表单 | PRG + 前端禁用按钮 + 唯一索引 | View + DB |
| 审批通过时名额已满 | 提交即占位使其不可能发生；仍保留一次防御性校验 | Service |
| 时段配置重叠 | 服务层区间校验 + 同一事务内插入 | Service |
| 审计写入失败 | `try-catch` 吞掉并记 warn，不影响主事务 | AuditAspect |

---

## 7. 第三阶段的模块拆分顺序

| 模块 | 内容 | 依赖 | 可独立验证 |
| --- | --- | --- | --- |
| M1 | 工程骨架 + 认证（注册/登录/注销/改密）+ 拦截器 + 统一异常 | 无 | 能登录并看到角色首页 |
| M2 | 实验室管理（管理员）+ 列表/详情（学生可见） | M1 | 能增删改实验室 |
| M3 | 开放时段配置 + 占用表查询接口 | M2 | 能配时段、能看到占用表 |
| M4 | 预约创建 / 我的预约 / 取消 | M3 | BR-01/02/06/09 全部可测 |
| M5 | 审批（教师 + 管理员）+ 强制取消 + 审计 | M4 | 状态机全路径可测 |
| M6 | 用户管理 + 审计日志页（P1） | M5 | 补全 P1 |

每个模块一次提交，都保证"能启动、能点通"，不做半成品堆积。
