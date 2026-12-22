package com.example.labreserve.controller.admin;

import com.example.labreserve.common.BizException;
import com.example.labreserve.dto.LabSaveDTO;
import com.example.labreserve.service.LabService;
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
 * 管理员：实验室增删改查、启用停用、负责人分配、免审批开关。
 * 入口已被 RoleInterceptor 限定为 ADMIN。
 */
@Controller
public class AdminLabController {

    private final LabService labService;

    public AdminLabController(LabService labService) {
        this.labService = labService;
    }

    @GetMapping("/admin/labs")
    public String list(@RequestParam(value = "keyword", required = false) String keyword,
                       @RequestParam(value = "page", defaultValue = "1") long page,
                       Model model) {
        model.addAttribute("page", labService.pageForAdmin(keyword, page, 10));
        model.addAttribute("keyword", keyword);
        model.addAttribute("teacherMap", labService.teacherNameMap());
        return "admin/lab-list";
    }

    @GetMapping("/admin/labs/form")
    public String form(@RequestParam(value = "id", required = false) Long id, Model model) {
        LabSaveDTO form = new LabSaveDTO();
        if (id != null) {
            var lab = labService.getById(id);
            form.setId(lab.getId());
            form.setName(lab.getName());
            form.setLocation(lab.getLocation());
            form.setCapacity(lab.getCapacity());
            form.setOwnerId(lab.getOwnerId());
            form.setAutoApprove(lab.getAutoApprove());
            form.setDescription(lab.getDescription());
        }
        model.addAttribute("form", form);
        model.addAttribute("teachers", labService.listTeacherOptions());
        return "admin/lab-form";
    }

    @PostMapping("/admin/labs/save")
    public String save(@Valid @ModelAttribute("form") LabSaveDTO form,
                       BindingResult binding, Model model, RedirectAttributes ra) {
        if (binding.hasErrors()) {
            model.addAttribute("teachers", labService.listTeacherOptions());
            return "admin/lab-form";
        }
        try {
            labService.save(form);
        } catch (BizException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("teachers", labService.listTeacherOptions());
            return "admin/lab-form";
        }
        ra.addFlashAttribute("msg", "保存成功");
        return "redirect:/admin/labs";
    }

    @PostMapping("/admin/labs/{id}/status")
    public String changeStatus(@PathVariable Long id, @RequestParam("status") Integer status,
                               RedirectAttributes ra) {
        labService.changeStatus(id, status);
        ra.addFlashAttribute("msg", status == 1 ? "已启用" : "已停用");
        return "redirect:/admin/labs";
    }

    @PostMapping("/admin/labs/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            labService.delete(id);
            ra.addFlashAttribute("msg", "已删除");
        } catch (BizException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/labs";
    }
}
