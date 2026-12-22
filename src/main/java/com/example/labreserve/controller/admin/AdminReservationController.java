package com.example.labreserve.controller.admin;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.service.LabService;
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
 * 管理员：全量预约查询、审批、强制取消。
 */
@Controller
public class AdminReservationController {

    private final ReservationService reservationService;
    private final LabService labService;

    public AdminReservationController(ReservationService reservationService, LabService labService) {
        this.reservationService = reservationService;
        this.labService = labService;
    }

    @GetMapping("/admin/reservations")
    public String list(@RequestParam(value = "labId", required = false) Long labId,
                       @RequestParam(value = "date", required = false) String date,
                       @RequestParam(value = "status", required = false) String status,
                       @RequestParam(value = "keyword", required = false) String keyword,
                       @RequestParam(value = "page", defaultValue = "1") long page,
                       HttpServletRequest request, Model model) {
        model.addAttribute("page", reservationService.pageForManager(
                currentUser(request), labId, date, status, keyword, page, 10));
        model.addAttribute("labId", labId);
        model.addAttribute("date", date);
        model.addAttribute("status", status);
        model.addAttribute("keyword", keyword);
        model.addAttribute("labs", labService.listEnabled());
        return "admin/reservation-list";
    }

    @PostMapping("/admin/reservations/{id}/approve")
    public String approve(@PathVariable Long id, HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.approve(id, currentUser(request));
            ra.addFlashAttribute("msg", "已通过");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/reservations?status=PENDING";
    }

    @PostMapping("/admin/reservations/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(value = "reason", required = false) String reason,
                         HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.reject(id, reason, currentUser(request));
            ra.addFlashAttribute("msg", "已驳回，时段已释放");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/reservations?status=PENDING";
    }

    @PostMapping("/admin/reservations/{id}/cancel")
    public String forceCancel(@PathVariable Long id,
                              @RequestParam(value = "reason", required = false) String reason,
                              HttpServletRequest request, RedirectAttributes ra) {
        try {
            reservationService.forceCancel(id, reason, currentUser(request));
            ra.addFlashAttribute("msg", "已强制取消");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/reservations";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
