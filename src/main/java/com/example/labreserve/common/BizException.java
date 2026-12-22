package com.example.labreserve.common;

/**
 * 业务异常。
 * code 直接复用 HTTP 状态码（400 参数错误 / 401 未登录 / 403 越权 / 404 不存在 / 409 冲突），
 * 这样不用再维护一套业务码表（见 docs/02-architecture.md 第 5 节）。
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int code;

    public BizException(String message) {
        this(400, message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
