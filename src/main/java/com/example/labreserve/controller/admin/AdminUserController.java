package com.example.labreserve.controller.admin;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 管理员：用户管理。教师/管理员账号在这里分配（注册页只产生学生）。
 */
@Controller
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/admin/users")
    public String list(@RequestParam(value = "role", required = false) String role,
                       @RequestParam(value = "keyword", required = false) String keyword,
                       @RequestParam(value = "page", defaultValue = "1") long page,
                       Model model) {
        model.addAttribute("page", userService.page(role, keyword, page, 10));
        model.addAttribute("role", role);
        model.addAttribute("keyword", keyword);
        return "admin/user-list";
    }

    @PostMapping("/admin/users/save")
    public String create(@RequestParam("username") String username,
                         @RequestParam("password") String password,
                         @RequestParam("realName") String realName,
                         @RequestParam("role") String role,
                         HttpServletRequest request, RedirectAttributes ra) {
        try {
            userService.createUser(username, password, realName, role, currentUser(request));
            ra.addFlashAttribute("msg", "账号已创建");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/admin/users/{id}/status")
    public String changeStatus(@PathVariable Long id, @RequestParam("status") Integer status,
                               HttpServletRequest request, RedirectAttributes ra) {
        try {
            userService.changeStatus(id, status, currentUser(request));
            ra.addFlashAttribute("msg", "状态已更新");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/admin/users/{id}/reset-password")
    public String resetPassword(@PathVariable Long id, @RequestParam("newPassword") String newPassword,
                                RedirectAttributes ra) {
        try {
            userService.resetPassword(id, newPassword);
            ra.addFlashAttribute("msg", "密码已重置");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
