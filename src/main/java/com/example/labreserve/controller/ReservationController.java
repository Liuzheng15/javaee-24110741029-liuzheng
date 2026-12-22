package com.example.labreserve.controller;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.ReservationCreateDTO;
import com.example.labreserve.service.ReservationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 学生侧预约：创建、我的预约、详情、取消。
 */
@Controller
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/reservations")
    public String create(@Valid @ModelAttribute("form") ReservationCreateDTO form,
                         BindingResult binding,
                         HttpServletRequest request, RedirectAttributes ra) {
        String back = (form.getLabId() == null)
                ? "/labs"
                : "/labs/" + form.getLabId() + "?date=" + form.getReserveDate();
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
            return "redirect:" + back;
        }
        try {
            reservationService.create(form, currentUser(request));
        } catch (BizException e) {
            // 失败时回到占用表页面，保留实验室与日期上下文
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:" + back;
        }
        ra.addFlashAttribute("msg", "预约已提交，请在我的预约中查看状态");
        return "redirect:/my/reservations";
    }

    @GetMapping("/my/reservations")
    public String my(@RequestParam(value = "status", required = false) String status,
                     @RequestParam(value = "page", defaultValue = "1") long page,
                     HttpServletRequest request, Model model) {
        model.addAttribute("page", reservationService.myPage(currentUser(request), status, page, 10));
        model.addAttribute("status", status);
        return "reservation/my";
    }

    @GetMapping("/reservations/{id}")
    public String detail(@PathVariable Long id, HttpServletRequest request, Model model) {
        model.addAttribute("r", reservationService.detail(id, currentUser(request)));
        return "reservation/detail";
    }

    @PostMapping("/reservations/{id}/cancel")
    public String cancel(@PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.cancel(id, currentUser(request));
            ra.addFlashAttribute("msg", "预约已取消，时段已释放");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/my/reservations";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
