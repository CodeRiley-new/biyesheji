package com.example.elderhealthexam.utils;

/**
 * 敏感信息脱敏工具。
 *
 * <p>用于响应体中对身份证号、手机号等个人隐私字段做掩码，
 * 避免非必要角色看到完整明文。</p>
 */
public final class DesensitizeUtils {

    private DesensitizeUtils() {
    }

    /**
     * 身份证号脱敏：保留前 6 位与后 4 位，中间用 * 代替。
     *
     * <p>例：{@code 350582195007250044} → {@code 350582********0044}</p>
     */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 10) {
            return idCard;
        }
        int keepFront = 6;
        int keepBack = 4;
        int maskLen = idCard.length() - keepFront - keepBack;
        if (maskLen <= 0) {
            return idCard;
        }
        return idCard.substring(0, keepFront)
                + "*".repeat(maskLen)
                + idCard.substring(idCard.length() - keepBack);
    }

    /**
     * 手机号脱敏：保留前 3 位与后 4 位。
     *
     * <p>例：{@code 13800000004} → {@code 138****0004}</p>
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 8) {
            return phone;
        }
        return phone.substring(0, 3)
                + "****"
                + phone.substring(phone.length() - 4);
    }

    /**
     * 姓名脱敏：保留姓，其余用 * 代替。
     *
     * <p>例：{@code 张大爷} → {@code 张**}</p>
     */
    public static String maskName(String name) {
        if (name == null || name.length() <= 1) {
            return name;
        }
        return name.charAt(0) + "*".repeat(name.length() - 1);
    }
}
