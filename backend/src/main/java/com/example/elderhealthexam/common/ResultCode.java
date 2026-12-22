package com.example.elderhealthexam.common;

import lombok.Getter;

/**
 * 业务状态码枚举。
 * <p>约定：200 成功；4xx 客户端/认证问题；5xx 服务端问题。</p>
 */
@Getter
public enum ResultCode {

    // ==================== 通用 ====================
    SUCCESS(200, "操作成功"),
    FAILED(500, "操作失败"),
    VALIDATE_FAILED(400, "参数校验失败"),
    NOT_FOUND(404, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),

    // ==================== 认证 / 授权 ====================
    UNAUTHORIZED(401, "未登录或登录状态已过期，请重新登录"),
    FORBIDDEN(403, "没有访问权限"),
    LOGIN_FAILED(4010, "用户名或密码错误"),
    ACCOUNT_DISABLED(4011, "账号已被禁用，请联系管理员"),
    TOKEN_INVALID(4012, "Token 无效"),
    TOKEN_EXPIRED(4013, "Token 已过期"),

    // ==================== 业务 ====================
    BUSINESS_ERROR(6000, "业务处理异常"),
    PARAM_ERROR(6001, "请求参数不合法"),
    DATA_NOT_EXIST(6002, "数据不存在"),
    DATA_DUPLICATE(6003, "数据已存在");

    private final Integer code;
    private final String message;

    ResultCode(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}
