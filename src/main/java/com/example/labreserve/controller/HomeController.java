package com.example.labreserve.controller;

import com.example.labreserve.common.LoginUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 首页路由。三个角色各自的落地页在 M1 只是壳，M2~M5 往里填内容。
 */
@Controller
public class HomeController {

    @GetMapping("/")
    public String index(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        LoginUser user = session == null ? null : (LoginUser) session.getAttribute(LoginUser.SESSION_KEY);
        if (user == null) {
            return "redirect:/login";
        }
        return "redirect:" + user.getRole().getHomePath();
    }

    @GetMapping("/student/home")
    public String studentHome() {
        return "home/student";
    }

    @GetMapping("/teacher/home")
    public String teacherHome() {
        return "home/teacher";
    }

    @GetMapping("/admin/home")
    public String adminHome() {
        return "home/admin";
    }
}
