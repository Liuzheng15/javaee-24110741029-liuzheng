# 第二阶段（三）：接口清单

> 承接 [02-architecture.md](02-architecture.md) ADR-04、ADR-06，[03-database.md](03-database.md) 的表结构。
> 本项目是**服务端渲染**，所以大多数"接口"是返回视图的页面路由，少量是 JSON。

---

## 1. 通用约定

| 项 | 约定 |
| --- | --- |
| 风格 | 资源名词复数 + 动作路径（`/reservations/{id}/cancel`），不用 `PUT/DELETE`（HTML 表单只支持 GET/POST） |
| 写操作 | 一律 `POST`，成功后 `302` 重定向（PRG），错误时回到原页面并回填数据 |
| 权限前缀 | `/admin/**` 仅 ADMIN；`/teacher/**` 仅 TEACHER/ADMIN；其余需登录 |
| 分页 | `?page=1&size=10`（page 从 1 开始），返回 `PageResult{records,total,page,size,pages}` |
| 字符编码 | 全链路 UTF-8 |
| 时间格式 | 页面提交 `yyyy-MM-dd` + `HH:mm`；JSON 返回 `yyyy-MM-dd HH:mm:ss` |
| 业务码 | 直接复用 HTTP 状态码（400/401/403/404/409/500），不另建编码表 |

**JSON 统一响应**：

```json
{ "code": 0, "message": "ok", "data": { } }
```

`code = 0` 表示成功；非 0 时 `code` 与 HTTP 状态码一致，`data` 为 `null`。

---

## 2. 认证模块（M1）

| # | 方法 | 路径 | 权限 | 入参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| A1 | GET | `/login` | 公开 | `redirect`（可选） | 登录页 |
| A2 | POST | `/login` | 公开 | `username`、`password` | 成功后按角色跳转，并新建 session |
| A3 | GET | `/logout` | 登录 | — | 注销，清 session |
| A4 | GET | `/register` | 公开 | — | 注册页（默认学生角色） |
| A5 | POST | `/register` | 公开 | `username`、`password`、`password2`、`realName`、`phone` | 用户名重复 → 409 |
| A6 | GET | `/password` | 登录 | — | 改密页 |
| A7 | POST | `/password` | 登录 | `oldPassword`、`newPassword`、`newPassword2` | 成功后强制重登 |
| A8 | GET | `/` | 登录 | — | 按角色重定向到 `/labs`、`/teacher` 或 `/admin` |

**登录跳转规则**：`ADMIN → /admin`，`TEACHER → /teacher`，`STUDENT → /labs`；若带 `redirect` 参数且是站内相对路径，优先回跳。

---

## 3. 实验室与时段（M2 / M3）

| # | 方法 | 路径 | 权限 | 入参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| B1 | GET | `/labs` | 登录 | `page`、`size` | 实验室列表，只显示 `status=1` |
| B2 | GET | `/labs/{labId}` | 登录 | `date`（默认今天） | 详情 + 当日占用表 |
| B3 | GET | `/api/labs/{labId}/slots` | 登录 | `date` | **JSON**：占用表数据，供页面局部刷新 |
| B4 | GET | `/admin/labs` | ADMIN | `page`、`size`、`keyword` | 含停用实验室 |
| B5 | GET | `/admin/labs/form` | ADMIN | `id`（可选） | 新增 / 编辑页 |
| B6 | POST | `/admin/labs/save` | ADMIN | `id`、`name`、`location`、`capacity`、`ownerId`、`autoApprove`、`description` | 新增或更新 |
| B7 | POST | `/admin/labs/{id}/status` | ADMIN | `status` | 启用 / 停用 |
| B8 | POST | `/admin/labs/{id}/delete` | ADMIN | — | 存在有效预约时拒绝（409） |
| B9 | GET | `/admin/labs/{id}/slots` | ADMIN | — | 时段配置页 |
| B10 | POST | `/admin/labs/{id}/slots/save` | ADMIN | `dayOfWeek`、`startTime`、`endTime`、`capacity` | 新增时段，重叠 → 400 |
| B11 | POST | `/admin/labs/{id}/slots/generate` | ADMIN | `daysOfWeek[]`、`begin`、`end`、`stepMinutes` | 一键生成（默认 08:00–22:00，60 分钟） |
| B12 | POST | `/admin/labs/{id}/slots/{slotId}/delete` | ADMIN | — | 删除时段（已产生预约则改为停用） |
| B13 | GET | `/teacher/labs` | TEACHER | — | 我负责的实验室 |
| B14 | GET | `/teacher/labs/{id}/slots` | TEACHER | — | 同 B9，但校验 `owner_id` |
| B15 | POST | `/teacher/labs/{id}/slots/save` | TEACHER | 同 B10 | 同 B10，但校验 `owner_id` |
| B16 | POST | `/teacher/labs/{id}/slots/{slotId}/delete` | TEACHER | — | 同 B12 |

> B14–B16 与 B9–B12 **共用同一个 Service 方法**，区别只有"数据范围校验"是调用方注入的。这是 ADR-01 第 4 条规则的直接体现，不要复制两套实现。

**`/api/labs/{labId}/slots` 返回结构**（只暴露占用状态，不暴露他人隐私）：

```json
{
  "code": 0,
  "data": [
    { "slotId": 12, "startTime": "08:00", "endTime": "09:00",
      "capacity": 40, "state": "FREE" },
    { "slotId": 13, "startTime": "09:00", "endTime": "10:00",
      "capacity": 40, "state": "TAKEN" },
    { "slotId": 14, "startTime": "10:00", "endTime": "11:00",
      "capacity": 40, "state": "EXPIRED" }
  ]
}
```

`state` ∈ `FREE` / `TAKEN`（已占用，含 PENDING）/ `EXPIRED`（已过时间）/ `CLOSED`（时段停用）。**绝不返回预约人、用途、人数**。

---

## 4. 预约（M4）

| # | 方法 | 路径 | 权限 | 入参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| C1 | POST | `/reservations` | 登录 | `labId`、`slotId`、`reserveDate`、`purpose`、`peopleCount` | 创建预约；冲突 → 409 |
| C2 | GET | `/my/reservations` | 登录 | `status`（可选）、`page`、`size` | 只查当前用户 |
| C3 | GET | `/reservations/{id}` | 本人 / 审批人 / ADMIN | — | 详情；非本人且非管理者 → 403 |
| C4 | POST | `/reservations/{id}/cancel` | 本人 | — | 取消；超时限 → 400 |

**C1 入参校验**：

| 字段 | 规则 | 失败提示 |
| --- | --- | --- |
| labId | 非空、实验室存在且启用 | 实验室不存在或已停用 |
| slotId | 非空、属于该实验室、该日开放 | 该时段未开放预约 |
| reserveDate | 非空、`yyyy-MM-dd`、不得早于今天 | 日期格式不正确 |
| purpose | 非空、≤ 100 字 | 请填写使用用途 |
| peopleCount | ≥ 1 且 ≤ 时段容量 | 使用人数应在 1 到 {容量} 之间 |

**C1 返回**：

| 情况 | 结果 |
| --- | --- |
| 成功（需审批） | 302 → `/my/reservations`，提示"预约提交成功，等待审批" |
| 成功（`auto_approve=1`） | 302 → `/my/reservations`，提示"预约成功" |
| 时段已被占 | 409，"该时段刚被他人占用，请刷新后重选" |
| 该生同时段已有预约 | 409，"该时段你已有预约" |
| 过去时间 | 400，"只能预约未来时段" |
| 人数越界 | 400，字段级提示 |

---

## 5. 审批与强制取消（M5）

| # | 方法 | 路径 | 权限 | 入参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| D1 | GET | `/teacher/approvals` | TEACHER | `status`（默认 PENDING）、`page` | **仅本室**待审批列表 |
| D2 | POST | `/teacher/reservations/{id}/approve` | TEACHER | — | 通过，校验 `owner_id` |
| D3 | POST | `/teacher/reservations/{id}/reject` | TEACHER | `reason` | 驳回，原因必填 |
| D4 | POST | `/teacher/reservations/{id}/cancel` | TEACHER | `reason` | 强制取消，校验 `owner_id` |
| D5 | GET | `/admin/reservations` | ADMIN | `labId`、`date`、`status`、`keyword`、`page` | 全量预约，多条件筛选 |
| D6 | POST | `/admin/reservations/{id}/approve` | ADMIN | — | 通过 |
| D7 | POST | `/admin/reservations/{id}/reject` | ADMIN | `reason` | 驳回 |
| D8 | POST | `/admin/reservations/{id}/cancel` | ADMIN | `reason` | 强制取消 |

**D2/D6 的失败情形**：

| 情况 | 结果 |
| --- | --- |
| 预约不存在 | 404 |
| 教师非本室负责人 | 403 |
| 状态已不是 PENDING（被他人改过） | 409，"状态已变更，请刷新" |
| 同室同时段已有其他有效预约（防御性兜底） | 409 |

**D3/D7 驳回**：`reason` 为空或 > 200 字 → 400；驳回后 `active_flag` 置 NULL，时段立即释放。

---

## 6. 用户与审计（M6，P1）

| # | 方法 | 路径 | 权限 | 入参 | 说明 |
| --- | --- | --- | --- | --- | --- |
| E1 | GET | `/admin/users` | ADMIN | `role`、`keyword`、`page` | 用户列表（不含密码） |
| E2 | POST | `/admin/users/{id}/status` | ADMIN | `status` | 启用 / 禁用；不能禁用自己 |
| E3 | POST | `/admin/users/{id}/reset-password` | ADMIN | `newPassword` | 重置密码 |
| E4 | GET | `/admin/audits` | ADMIN | `action`、`page` | 审计日志，时间倒序 |

---

## 7. 接口与权限矩阵对照

| 模块 | 学生 | 教师 | 管理员 |
| --- | --- | --- | --- |
| A1–A8 认证 | ✅ | ✅ | ✅ |
| B1–B3 浏览 | ✅ | ✅ | ✅ |
| B4–B12 实验室/时段管理 | ❌ | ❌ | ✅ |
| B13–B16 本室时段管理 | ❌ | 仅本室 | — |
| C1–C4 预约 | ✅ 本人 | ✅ 本人 | ✅ |
| D1–D4 审批 | ❌ | 仅本室 | — |
| D5–D8 全量审批 | ❌ | — | ✅ |
| E1–E4 用户/审计 | ❌ | ❌ | ✅ |

> 注意 B14–B16 与 B9–B12、D1–D4 与 D5–D8 的区别**只在数据范围**，不在功能。实现上是一个 Service 方法 + 一个 `lab.owner_id` 条件，这也是答辩时解释"为什么不需要写两套代码"的答案。

---

## 8. 两条完整调用链（答辩时讲这个）

### 8.1 创建预约 `POST /reservations`

```
LoginInterceptor        检查 session.loginUser，无 → 302 /login?redirect=/labs/3?date=...
ReservationController   @Validated 校验 DTO；从 session 取 LoginUser
ReservationService.create(dto, loginUser)      @Transactional(rollbackFor=Exception.class)
  ├ LabServiceImpl.getEnabledLab(labId)        实验室不存在/停用 → BizException 404/400
  ├ SlotServiceImpl.getOpenSlot(labId, date, slotId)
  │     时段不属于该室 / 该日不开放 / 已停用 → 400
  ├ 未来时间校验（Clock）                        startDateTime <= now + 30min → 400
  ├ 容量校验                                     peopleCount > min(lab.capacity, slot.capacity) → 400
  ├ ReservationMapper.countActive(labId,date,start) > 0 → 409（友好提示，唯一索引才是兜底）
  ├ ReservationMapper.listActiveByUser(userId,date) → 区间重叠 → 409（BR-09）
  ├ ReservationMapper.insert(po)                DuplicateKeyException → catch 后 throw BizException(409)
  ├ 状态 = lab.autoApprove ? APPROVED : PENDING （active_flag = 1）
  └ AuditAspect 记录（免审批时记一条 AUTO_APPROVED）
Controller → redirect:/my/reservations + flash("预约提交成功，等待审批")
```

### 8.2 教师审批 `POST /teacher/reservations/88/approve`

```
RoleInterceptor         /teacher/** 且角色 ∈ {TEACHER, ADMIN}
TeacherController.approve(88, session)
ReservationService.approve(88, loginUser)      @Transactional
  ├ Mapper.selectById(88)                       不存在 → 404
  ├ LabMapper.selectById(res.labId).ownerId != loginUser.id → 403（数据范围）
  ├ Mapper.updateStatus(88, PENDING → APPROVED, approverId, approveTime)
  │     影响行数 = 0 → 409 "状态已变更，请刷新"
  └ AuditAspect 写 APPROVE + "PENDING→APPROVED"
Controller → redirect:/teacher/approvals
```

**关键点**：第 6 步的"影响行数"就是并发控制——两个浏览器同时点"通过"，只有一个能把 `PENDING` 改成 `APPROVED`，另一个拿到 0 行并收到 409。这条 SQL 是 `UPDATE ... WHERE id=? AND status='PENDING'`，永远不会出现"双重审批"。

---

## 9. 第三阶段开始前的接口自检

- [ ] 每个写操作都有对应的成功跳转与失败提示路径（不允许 500 白页）
- [ ] 每个"带 `{id}`"的接口都写了归属/范围校验
- [ ] 教师与管理员的审批入口没有出现两份业务代码
- [ ] `page`/`size` 有上限（size ≤ 50），防止一次拉全表

---

## 10. 实现阶段的差异（已落地代码为准）

| 项 | 设计 | 实现 |
| --- | --- | --- |
| 占用表 | B3 JSON 接口驱动局部刷新 | **页面直接服务端渲染**（`/labs/{id}?date=`），JSON 接口 `/api/labs/{id}/slots` 保留用于 AJAX；少写 JS、少一个出错点 |
| 新建账号 | 未列 | 新增 `POST /admin/users/save`（用户名/姓名/初始密码/角色），因为注册页只产生学生，教师必须有来源 |
| 审批失败反馈 | 返回 409 页面 | 控制器捕获 `BizException` 后以 flash 提示回到列表页；`409` 语义保留在 Service 与错误页 |
| 全局异常 | 仅有 BizException/重复键/其它 | 额外补了 `NoResourceFoundException → 404`，否则未知地址会被 `Exception` 兜底显示成 500 |
| Session | 默认 | `tracking-modes: cookie`，避免 URL 出现 `;jsessionid=` 泄露会话标识 |

