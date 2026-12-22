package com.example.labreserve.controller.admin;

import com.example.labreserve.service.AuditService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AdminAuditController {

    private final AuditService auditService;

    public AdminAuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/admin/audits")
    public String list(@RequestParam(value = "action", required = false) String action,
                       @RequestParam(value = "page", defaultValue = "1") long page,
                       Model model) {
        model.addAttribute("page", auditService.page(action, page, 15));
        model.addAttribute("action", action);
        return "admin/audit-list";
    }
}
