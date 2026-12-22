package com.example.labreserve.controller.api;

import com.example.labreserve.common.BizException;
import com.example.labreserve.common.Result;
import com.example.labreserve.service.SlotService;
import com.example.labreserve.vo.SlotView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * 占用表 JSON 接口，供页面局部刷新使用。
 * 只返回占用状态，不返回预约人、用途、人数。
 */
@RestController
public class LabApiController {

    private final SlotService slotService;
    private final Clock clock;

    public LabApiController(SlotService slotService, Clock clock) {
        this.slotService = slotService;
        this.clock = clock;
    }

    @GetMapping("/api/labs/{labId}/slots")
    public Result<List<SlotView>> slots(@PathVariable Long labId,
                                        @RequestParam(value = "date", required = false)
                                        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        LocalDate target = date == null ? LocalDate.now(clock) : date;
        return Result.ok(slotService.occupancy(labId, target));
    }

    @org.springframework.web.bind.annotation.ExceptionHandler(BizException.class)
    public Result<Void> handleBiz(BizException e) {
        return Result.error(e.getCode(), e.getMessage());
    }
}
