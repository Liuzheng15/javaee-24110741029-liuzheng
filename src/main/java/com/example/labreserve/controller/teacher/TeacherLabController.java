package com.example.labreserve.controller.teacher;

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
 * 教师：我负责的实验室 + 本室时段配置。
 * 与 AdminSlotController 调的是同一个 SlotService，数据范围在 Service 的 checkScope 里强制。
 */
@Controller
public class TeacherLabController {

    private final LabService labService;
    private final SlotService slotService;

    public TeacherLabController(LabService labService, SlotService slotService) {
        this.labService = labService;
        this.slotService = slotService;
    }

    @GetMapping("/teacher/labs")
    public String myLabs(HttpServletRequest request, Model model) {
        model.addAttribute("labs", labService.listByOwner(currentUser(request).getId()));
        return "teacher/lab-list";
    }

    @GetMapping("/teacher/labs/{labId}/slots")
    public String page(@PathVariable Long labId, HttpServletRequest request, Model model) {
        // 进页面也校验一次，避免直接改 URL 就能看到别人实验室的配置
        labService.checkScope(labId, currentUser(request));
        model.addAttribute("lab", labService.getById(labId));
        model.addAttribute("slots", slotService.listByLab(labId));
        model.addAttribute("basePath", "/teacher/labs/" + labId + "/slots");
        model.addAttribute("backPath", "/teacher/labs");
        return "admin/slot-list";
    }

    @PostMapping("/teacher/labs/{labId}/slots/save")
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
        return "redirect:/teacher/labs/" + labId + "/slots";
    }

    @PostMapping("/teacher/labs/{labId}/slots/generate")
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
        return "redirect:/teacher/labs/" + labId + "/slots";
    }

    @PostMapping("/teacher/labs/{labId}/slots/{slotId}/delete")
    public String delete(@PathVariable Long labId, @PathVariable Long slotId,
                         HttpServletRequest request, RedirectAttributes ra) {
        try {
            slotService.deleteSlot(labId, slotId, currentUser(request));
            ra.addFlashAttribute("msg", "操作完成");
        } catch (com.example.labreserve.common.BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/teacher/labs/" + labId + "/slots";
    }

    private LoginUser currentUser(HttpServletRequest request) {
        return (LoginUser) request.getSession().getAttribute(LoginUser.SESSION_KEY);
    }
}
