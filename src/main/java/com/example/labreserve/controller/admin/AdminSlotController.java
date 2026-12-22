package com.example.labreserve.controller.admin;

import com.example.labreserve.common.LoginUser;
import com.example.labreserve.dto.SlotGenerateDTO;
import com.example.labreserve.dto.SlotSaveDTO;
import com.example.labreserve.service.LabService;
import com.example.labreserve.service.SlotService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * 管理员时段配置。与教师侧共用 SlotService，差别只是管理员不受 owner_id 限制。
 */
@Controller
public class AdminSlotController {

    private final LabService labService;
    private final SlotService slotService;

    public AdminSlotController(LabService labService, SlotService slotService) {
        this.labService = labService;
        this.slotService = slotService;
    }

    @GetMapping("/admin/labs/{labId}/slots")
    public String page(@PathVariable Long labId, Model model) {
        model.addAttribute("lab", labService.getById(labId));
        model.addAttribute("slots", slotService.listByLab(labId));
        model.addAttribute("basePath", "/admin/labs/" + labId + "/slots");
        model.addAttribute("backPath", "/admin/labs");
        return "admin/slot-list";
    }

    @PostMapping("/admin/labs/{labId}/slots/save")
    public String save(@PathVariable Long labId,
                       @Valid @ModelAttribute SlotSaveDTO dto, BindingResult binding,
                       HttpServletRequest request, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
        } else {
            try {
                slotService.addSlot(labId, dto, currentUser(request));
                ra.addFlashAttribute("msg", "时段已添加");
            } catch (com.example.labreserve.common.BizException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        }
        return "redirect:/admin/labs/" + labId + "/slots";
    }

    @PostMapping("/admin/labs/{labId}/slots/generate")
    public String generate(@PathVariable Long labId,
                           @Valid @ModelAttribute SlotGenerateDTO dto, BindingResult binding,
                           HttpServletRequest request, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            ra.addFlashAttribute("error", binding.getAllErrors().get(0).getDefaultMessage());
        } else {
            try {
                int created = slotService.generate(labId, dto, currentUser(request));
                ra.addFlashAttribute("msg", "已生成 " + created + " 个时段（重叠的已自动跳过）");
            } catch (com.example.labreserve.common.BizException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        }
        return "redirect:/admin/labs/" + labId + "/slots";
    }

    @PostMapping("/admin/labs/{labId}/slots/{slotId}/delete")
    public String delete(@PathVariable Long labId, @PathVariable Long slotId,
                         HttpServletRequest request, RedirectAttributes ra) {
        try {
            slotService.deleteSlot(labId, slotId, currentUser(request));
            ra.addFlashAttribute("msg", "操作完成（已有预约的时段会被停用而不是删除）");
        } catch (com.example.labreserve.common.BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/labs/" + labId + "/slots";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
