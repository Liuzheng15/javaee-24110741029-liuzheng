package com.example.labreserve.controller.teacher;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.service.ReservationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 教师审批。只调 ReservationService，数据范围由 Service 强制。
 */
@Controller
public class TeacherApprovalController {

    private final ReservationService reservationService;

    public TeacherApprovalController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @GetMapping("/teacher/approvals")
    public String list(@RequestParam(value = "status", defaultValue = "PENDING") String status,
                       @RequestParam(value = "page", defaultValue = "1") long page,
                       HttpServletRequest request, Model model) {
        model.addAttribute("page",
                reservationService.pageForManager(currentUser(request), null, null, status, null, page, 10));
        model.addAttribute("status", status);
        return "teacher/approvals";
    }

    @PostMapping("/teacher/reservations/{id}/approve")
    public String approve(@PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.approve(id, currentUser(request));
            ra.addFlashAttribute("msg", "已通过");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/teacher/approvals";
    }

    @PostMapping("/teacher/reservations/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(value = "reason", required = false) String reason,
                         HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.reject(id, reason, currentUser(request));
            ra.addFlashAttribute("msg", "已驳回，时段已释放");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/teacher/approvals";
    }

    @PostMapping("/teacher/reservations/{id}/cancel")
    public String forceCancel(@PathVariable Long id,
                              @RequestParam(value = "reason", required = false) String reason,
                              HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.forceCancel(id, reason, currentUser(request));
            ra.addFlashAttribute("msg", "已强制取消");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/teacher/approvals?status=";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
