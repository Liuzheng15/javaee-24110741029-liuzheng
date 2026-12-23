package com.example.labreserve.controller;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.ChangePasswordDTO;
import com.example.labreserve.dto.LoginDTO;
import com.example.labreserve.dto.RegisterDTO;
import com.example.labreserve.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 认证入口：注册 / 登录 / 注销 / 改密。
 * 只负责参数绑定、调用 Service、选择视图，不写业务判断（分层硬规则第 1 条）。
 */
@Controller
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(value = "redirect", required = false) String redirect,
                            HttpServletRequest request, Model model) {
        if (currentUser(request) != null) {
            return "redirect:/";
        }
        model.addAttribute("form", new LoginDTO());
        model.addAttribute("redirect", redirect);
        return "login";
    }

    @PostMapping("/login")
    public String doLogin(@Valid @ModelAttribute("form") LoginDTO form,
                          BindingResult binding,
                          @RequestParam(value = "redirect", required = false) String redirect,
                          HttpServletRequest request, Model model) {
        model.addAttribute("redirect", redirect);
        if (binding.hasErrors()) {
            return "login";
        }

        LoginUser user;
        try {
            user = authService.login(form);
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            return "login";
        }

        // 防会话固定攻击：丢弃旧 session，换一个全新的
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        request.getSession(true).setAttribute(LoginUser.SESSION_KEY, user);

        if (isSafeRedirect(redirect)) {
            return "redirect:" + redirect;
        }
        return "redirect:" + user.getRole().getHomePath();
    }

    @GetMapping("/logout")
    public String logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return "redirect:/login?logout=1";
    }

    @GetMapping("/register")
    public String registerPage(HttpServletRequest request, Model model) {
        if (currentUser(request) != null) {
            return "redirect:/";
        }
        model.addAttribute("form", new RegisterDTO());
        return "register";
    }

    @PostMapping("/register")
    public String doRegister(@Valid @ModelAttribute("form") RegisterDTO form,
                             BindingResult binding,
                             Model model) {
        if (binding.hasErrors()) {
            return "register";
        }
        try {
            authService.register(form);
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            return "register";
        }
        return "redirect:/login?registered=1";
    }

    @GetMapping("/password")
    public String passwordPage(Model model) {
        model.addAttribute("form", new ChangePasswordDTO());
        return "password";
    }

    @PostMapping("/password")
    public String doChangePassword(@Valid @ModelAttribute("form") ChangePasswordDTO form,
                                   BindingResult binding,
                                   HttpServletRequest request,
                                   Model model) {
        if (binding.hasErrors()) {
            return "password";
        }
        LoginUser current = currentUser(request);
        try {
            authService.changePassword(current.getId(), form);
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            return "password";
        }

        // 改密后强制重新登录，避免旧会话继续持有旧凭据
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return "redirect:/login?pwdChanged=1";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : (LoginUser) session.getAttribute(LoginUser.SESSION_KEY);
    }

    /**
     * 只允许站内相对路径回跳，防止 //evil.com 这类开放重定向。
     */
    private boolean isSafeRedirect(String redirect) {
        return redirect != null && redirect.startsWith("/") && !redirect.startsWith("//");
    }
}
