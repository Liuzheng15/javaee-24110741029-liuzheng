package com.example.labreserve.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.entity.AuditRecord;

public interface AuditService {

    /**
     * 记录一次关键写操作。
     * 实现说明：这里采用显式调用而不是 ADR-10 里的 AOP 注解，原因是显式调用不依赖
     * 方法签名约定、出问题容易定位；审计写入失败只记日志，绝不让它拖垮主事务。
     */
    void record(LoginUser operator, String action, String targetType, Long targetId, String detail);

    Page<AuditRecord> page(String action, long page, long size);
}
