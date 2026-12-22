package com.example.labreserve.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 全局异常兜底。
 * 目标：任何异常都不能让用户看到 500 白页。
 * 表单校验错误不经过这里，由 Controller 的 BindingResult 处理（需要回填表单）。
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ModelAndView handleBiz(BizException ex, HttpServletRequest request) {
        log.warn("业务异常 [{}] {} {} -> {}", ex.getCode(), request.getMethod(), request.getRequestURI(), ex.getMessage());
        return buildView(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ModelAndView handleDuplicateKey(DuplicateKeyException ex, HttpServletRequest request) {
        // 唯一索引是并发一致性的最后一道防线，这里只是兜底；正常应在 Service 内转成 BizException(409)
        log.warn("唯一约束冲突 {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        return buildView(409, "数据已存在，请刷新后重试");
    }

    /**
     * 访问不存在的地址。不加这段的话会被下面的 Exception 兜底吃掉，变成 500。
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ModelAndView handleNotFound(NoResourceFoundException ex, HttpServletRequest request) {
        log.debug("页面不存在: {}", request.getRequestURI());
        ModelAndView mv = new ModelAndView("error/404");
        mv.setStatus(org.springframework.http.HttpStatus.NOT_FOUND);
        return mv;
    }

    @ExceptionHandler(Exception.class)
    public ModelAndView handleOther(Exception ex, HttpServletRequest request) {
        log.error("未处理异常 {} {}", request.getMethod(), request.getRequestURI(), ex);
        return buildView(500, "系统开小差了，请稍后再试");
    }

    private ModelAndView buildView(int status, String message) {
        ModelAndView mv = new ModelAndView("error/biz");
        mv.addObject("status", status);
        mv.addObject("message", message);
        mv.setStatus(org.springframework.http.HttpStatus.valueOf(status));
        return mv;
    }
}
