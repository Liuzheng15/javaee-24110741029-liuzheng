package com.example.labreserve.interceptor;

import com.example.labreserve.common.LoginUser;
import com.example.labreserve.common.enums.RoleEnum;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 角色校验。
 * 只做「功能权限」：能不能进这个入口。至于能操作哪些数据（教师只能管自己的实验室），
 * 属于数据范围，必须在 Service 层用 lab.owner_id 校验，不能只在拦截器里挡。
 */
public class RoleInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RoleInterceptor.class);

    private final RoleEnum[] allowed;

    public RoleInterceptor(RoleEnum... allowed) {
        this.allowed = allowed;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        HttpSession session = request.getSession(false);
        LoginUser user = session == null ? null : (LoginUser) session.getAttribute(LoginUser.SESSION_KEY);
        if (user == null) {
            // 正常情况下 LoginInterceptor 已经拦掉了，这里只是防御
            response.sendRedirect(request.getContextPath() + "/login");
            return false;
        }

        if (user.getRole() != null && user.getRole().in(allowed)) {
            return true;
        }

        log.warn("越权访问: user={} role={} uri={}", user.getUsername(), user.getRole(), request.getRequestURI());
        response.sendError(HttpServletResponse.SC_FORBIDDEN);
        return false;
    }
}
