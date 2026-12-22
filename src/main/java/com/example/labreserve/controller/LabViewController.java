package com.example.labreserve.controller;

import com.example.labreserve.dto.ReservationCreateDTO;
import com.example.labreserve.service.LabService;
import com.example.labreserve.service.SlotService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Clock;
import java.time.LocalDate;

/**
 * 学生侧浏览：实验室列表与某日占用表。
 */
@Controller
public class LabViewController {

    private final LabService labService;
    private final SlotService slotService;
    private final Clock clock;

    public LabViewController(LabService labService, SlotService slotService, Clock clock) {
        this.labService = labService;
        this.slotService = slotService;
        this.clock = clock;
    }

    @GetMapping("/labs")
    public String list(Model model) {
        model.addAttribute("labs", labService.listEnabled());
        return "lab/list";
    }

    @GetMapping("/labs/{labId}")
    public String detail(@PathVariable Long labId,
                         @RequestParam(value = "date", required = false) String date,
                         Model model) {
        LocalDate target = (date == null || date.isBlank())
                ? LocalDate.now(clock) : LocalDate.parse(date.trim());
        model.addAttribute("lab", labService.getEnabled(labId));
        model.addAttribute("date", target.toString());
        model.addAttribute("today", LocalDate.now(clock).toString());
        model.addAttribute("slots", slotService.occupancy(labId, target));
        model.addAttribute("form", new ReservationCreateDTO());
        return "lab/detail";
    }
}
