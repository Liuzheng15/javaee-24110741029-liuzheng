# -*- coding: utf-8 -*-
"""
实验室预约系统 —— 端到端可复现验证脚本

用途：把 AI_LOG 中记录的端到端用例固化为可重复执行的脚本，避免"只在对话里跑过"。
依赖：仅 Python 3.8+ 标准库，无需第三方包。
前置：
  1. MySQL 已执行 db/schema.sql 与 db/data.sql（提供 lab 1/2 与周时段）
  2. 应用已启动（默认 http://localhost:8080）
用法：
  python verify-e2e.py
  BASE_URL=http://localhost:18080 python verify-e2e.py
退出码：0 = 全部通过；1 = 有失败项
"""
import http.cookiejar
import json
import os
import re
import sys
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import date, datetime, timedelta

BASE = os.environ.get("BASE_URL", "http://localhost:8080").rstrip("/")
ADMIN = (os.environ.get("ADMIN_USER", "admin"), os.environ.get("ADMIN_PWD", "123456"))
TEACHER = (os.environ.get("TEACHER_USER", "teacher01"), os.environ.get("TEACHER_PWD", "123456"))

results = []


def next_monday():
    today = date.today()
    return today + timedelta(days=(7 - today.weekday()) % 7 or 7)


TARGET_DATE = next_monday().isoformat()


# ---------------------------------------------------------------- HTTP 工具
def new_session():
    cj = http.cookiejar.CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(cj)), cj


def call(op, path, data=None, accept="text/html", method=None):
    body = urllib.parse.urlencode(data, doseq=True).encode("utf-8") if data is not None else None
    req = urllib.request.Request(BASE + path, data=body, method=method)
    req.add_header("Accept", accept)
    try:
        resp = op.open(req, timeout=30)
        return resp.status, resp.read().decode("utf-8"), resp.geturl()
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode("utf-8", "ignore"), path
    except Exception as e:  # 连接失败等
        return 0, str(e), path


def flash(body):
    """取页面上的提示文案（Bootstrap alert）。"""
    m = re.findall(r'alert[^>]*>([^<]{0,200})<', body)
    return m[0].strip() if m else ""


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(("PASS  " if ok else "FAIL  ") + name + ("  | " + str(detail) if detail else ""), flush=True)


def login(user, pwd):
    op, cj = new_session()
    st, body, final = call(op, "/login", {"username": user, "password": pwd})
    return op, cj, final


def cookie_of(cj):
    return "; ".join(f"{c.name}={c.value}" for c in cj)


def slots_of(op, lab_id, day):
    st, body, _ = call(op, f"/api/labs/{lab_id}/slots?date={day}", accept="application/json")
    if st != 200:
        return []
    return json.loads(body)["data"]


def free_slot_id(op, lab_id, day, start_time):
    for s in slots_of(op, lab_id, day):
        if s["startTime"] == start_time and s["state"] == "FREE":
            return s["slotId"]
    return None


def first_free(op, lab_id, day):
    for s in slots_of(op, lab_id, day):
        if s["state"] == "FREE":
            return s
    return None


# ---------------------------------------------------------------- 用例
def main():
    print(f"BASE={BASE}  测试日期={TARGET_DATE}\n")

    # 0. 可用性自检
    st, body, _ = call(new_session()[0], "/login")
    if st != 200:
        print(f"应用未启动或不可访问（status={st}）：{body[:120]}")
        return 1
    check("应用可访问 /login", True, f"status={st}")

    # 1. 三种角色登录
    admin, _, admin_final = login(*ADMIN)
    check("管理员登录", admin_final.endswith("/admin/home"), admin_final)
    teacher, _, teacher_final = login(*TEACHER)
    check("教师登录", teacher_final.endswith("/teacher/home"), teacher_final)

    # 2. 实验室数据就绪（约定 db/data.sql：1 号需审批、2 号免审批）
    needs_approval = int(os.environ.get("LAB_APPROVAL", "1"))
    auto_approve = int(os.environ.get("LAB_AUTO", "2"))
    st, body, _ = call(admin, "/admin/labs")
    check("实验室数据就绪", f"/admin/labs/{needs_approval}/slots" in body
          and f"/admin/labs/{auto_approve}/slots" in body,
          f"需审批={needs_approval} 免审批={auto_approve}")

    # 3. 学生账号
    stu_user = "stu_e2e"
    call(admin, "/admin/users/save", {"username": stu_user, "password": "123456",
                                      "realName": "端到端学生", "role": "STUDENT"})
    stu, stu_cj, stu_final = login(stu_user, "123456")
    check("学生登录", stu_final.endswith("/student/home"), stu_final)

    # 4. 页面与占用表
    st, page, _ = call(stu, "/labs")
    check("学生实验室列表", st == 200 and "可预约实验室" in page, f"status={st}")
    st, page, _ = call(stu, f"/labs/{needs_approval}?date={TARGET_DATE}")
    check("占用表页面", st == 200 and "提交预约" in page, f"status={st}")

    free = first_free(stu, needs_approval, TARGET_DATE)
    if not free:
        print(f"\n{needs_approval} 号实验室在 {TARGET_DATE} 没有空闲时段，请先执行 db/data.sql")
        return 1
    check("占用表 JSON 接口", free is not None, f"首个空闲={free['startTime']}")

    # 5. 正常预约（需审批）
    r = call(stu, "/reservations", {"labId": needs_approval, "slotId": free["slotId"],
                                    "reserveDate": TARGET_DATE, "purpose": "E2E正常预约",
                                    "peopleCount": 5})
    check("提交预约成功", r[2].endswith("/my/reservations"), flash(r[1]))

    # 6. 同室同时段重复
    r = call(stu, "/reservations", {"labId": needs_approval, "slotId": free["slotId"],
                                    "reserveDate": TARGET_DATE, "purpose": "E2E重复",
                                    "peopleCount": 5})
    check("同室同时段重复被拒", "占用" in flash(r[1]), flash(r[1]))

    # 7. 超容量
    other = None
    for s in slots_of(stu, needs_approval, TARGET_DATE):
        if s["state"] == "FREE" and s["slotId"] != free["slotId"]:
            other = s
            break
    if other:
        r = call(stu, "/reservations", {"labId": needs_approval, "slotId": other["slotId"],
                                        "reserveDate": TARGET_DATE, "purpose": "E2E超容量",
                                        "peopleCount": 999})
        check("超容量被拒", "超过" in flash(r[1]) or "超出" in flash(r[1]), flash(r[1]))

    # 8. 过去时间
    past_day = (date.today() - timedelta(days=7)).isoformat()
    r = call(stu, "/reservations", {"labId": needs_approval, "slotId": free["slotId"],
                                    "reserveDate": past_day, "purpose": "E2E过去",
                                    "peopleCount": 2})
    check("过去时间被拒", "未来" in flash(r[1]) or "不开放" in flash(r[1]), flash(r[1]))

    # 9. 免审批实验室直接通过（用独立学生，避免撞上"同一学生跨室同时段"规则）
    if auto_approve:
        call(admin, "/admin/users/save", {"username": "stu_auto", "password": "123456",
                                          "realName": "免审批测试", "role": "STUDENT"})
        sa, _, _ = login("stu_auto", "123456")
        af = first_free(sa, auto_approve, TARGET_DATE)
        if af:
            call(sa, "/reservations", {"labId": auto_approve, "slotId": af["slotId"],
                                       "reserveDate": TARGET_DATE, "purpose": "E2E免审批",
                                       "peopleCount": 3})
            st, page, _ = call(sa, "/my/reservations")
            check("免审批直接通过", "E2E免审批" in page and "已通过" in page, f"时段={af['startTime']}")
            st, page, _ = call(teacher, "/teacher/approvals?status=PENDING")
            check("免审批不进待审批列表", "E2E免审批" not in page)

    # 10. 秘书取预约 id -> 教师审批
    st, page, _ = call(stu, "/my/reservations")
    m = None
    for row in re.findall(r"<tr>(.*?)</tr>", page, re.S):
        if "E2E正常预约" in row:
            mm = re.search(r"/reservations/(\d+)", row)
            if mm:
                m = mm.group(1)
                break
    check("定位到预约 id", m is not None, f"id={m}")

    if m:
        r = call(teacher, f"/teacher/reservations/{m}/approve", {}, method="POST")
        check("教师审批通过", "已通过" in flash(r[1]), flash(r[1]))
        r = call(teacher, f"/teacher/reservations/{m}/approve", {}, method="POST")
        check("重复审批被拒", "状态" in flash(r[1]), flash(r[1]))
        st, page, _ = call(stu, "/my/reservations?status=APPROVED")
        check("学生侧显示已通过", "E2E正常预约" in page)

        # 11. 取消并释放
        r = call(stu, f"/reservations/{m}/cancel", {}, method="POST")
        check("学生取消成功", "已取消" in flash(r[1]), flash(r[1]))
        again = free_slot_id(stu, needs_approval, TARGET_DATE, free["startTime"])
        check("取消后时段恢复可约", again is not None, f"slotId={again}")

        # 12. 水平越权
        call(admin, "/admin/users/save", {"username": "stu_e2e2", "password": "123456",
                                          "realName": "越权测试", "role": "STUDENT"})
        stu2, _, _ = login("stu_e2e2", "123456")
        st, _, _ = call(stu2, f"/reservations/{m}")
        check("学生查看他人预约返回 403", st == 403, f"status={st}")

    # 13. 权限隔离
    st, _, _ = call(stu, "/admin/home")
    check("学生访问 /admin 返回 403", st == 403, f"status={st}")
    st, _, _ = call(stu, "/teacher/approvals")
    check("学生访问 /teacher 返回 403", st == 403, f"status={st}")

    # 14. 并发：同一时段只允许一条
    target = first_free(stu, needs_approval, TARGET_DATE)
    if target:
        ck = cookie_of(stu_cj)

        def rush(_):
            data = urllib.parse.urlencode({"labId": needs_approval, "slotId": target["slotId"],
                                           "reserveDate": TARGET_DATE, "purpose": "E2E并发",
                                           "peopleCount": 2}).encode("utf-8")
            req = urllib.request.Request(BASE + "/reservations", data=data, method="POST")
            req.add_header("Cookie", ck)
            req.add_header("Accept", "text/html")
            try:
                return urllib.request.build_opener().open(req, timeout=40).geturl()
            except Exception as e:
                return str(e)

        with ThreadPoolExecutor(max_workers=20) as pool:
            urls = list(pool.map(rush, range(20)))
        ok_count = sum(1 for u in urls if u.endswith("/my/reservations"))
        check("20 并发抢同一时段仅 1 条成功", ok_count == 1, f"success={ok_count}")

    # 15. 管理端页面
    for path, kw in [("/admin/labs", "实验室管理"), ("/admin/reservations", "预约管理"),
                     ("/admin/users", "用户管理"), ("/admin/audits", "审计日志")]:
        st, page, _ = call(admin, path)
        check(f"管理端页面 {path}", st == 200 and kw in page, f"status={st}")
    st, page, _ = call(admin, "/admin/audits")
    check("审计日志有审批/取消记录", "APPROVE" in page or "CANCEL" in page)

    # 汇总
    failed = [n for n, ok, _ in results if not ok]
    print(f"\n===== 共 {len(results)} 项，通过 {len(results) - len(failed)} 项，失败 {len(failed)} 项 =====")
    for n in failed:
        print("FAILED:", n)
    with open("verify-e2e-result.txt", "w", encoding="utf-8") as f:
        f.write(f"时间: {datetime.now():%Y-%m-%d %H:%M:%S}\n目标日期: {TARGET_DATE}\n")
        for n, ok, d in results:
            f.write(f"[{'PASS' if ok else 'FAIL'}] {n} {d}\n")
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
