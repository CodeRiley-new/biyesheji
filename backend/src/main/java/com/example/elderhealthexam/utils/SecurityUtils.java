package com.example.elderhealthexam.utils;

import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.SysUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户工具类。
 *
 * <p>JWT 过滤器把 {@link SysUser} 作为 principal 放入 SecurityContext，
 * 这里统一封装取值逻辑，避免每个 Controller 重复写类型转换。</p>
 */
public final class SecurityUtils {

    /** 角色编码常量 */
    public static final String ROLE_ELDER = "ELDER";
    public static final String ROLE_DOCTOR = "DOCTOR";
    public static final String ROLE_COMMUNITY_ADMIN = "COMMUNITY_ADMIN";
    public static final String ROLE_SYS_ADMIN = "SYS_ADMIN";

    private SecurityUtils() {
    }

    /**
     * 获取当前登录用户。
     *
     * @return 当前用户，未登录返回 {@code null}
     */
    public static SysUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof SysUser user)) {
            return null;
        }
        return user;
    }

    /**
     * 获取当前登录用户，未登录时抛 401。
     */
    public static SysUser requireCurrentUser() {
        SysUser user = getCurrentUser();
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * 当前用户 ID，未登录返回 {@code null}。
     */
    public static Long getCurrentUserId() {
        SysUser user = getCurrentUser();
        return user == null ? null : user.getId();
    }

    /**
     * 当前用户角色编码。
     */
    public static String getCurrentRole() {
        SysUser user = getCurrentUser();
        return user == null ? null : user.getRole();
    }

    /** 是否系统管理员 */
    public static boolean isSysAdmin() {
        return ROLE_SYS_ADMIN.equals(getCurrentRole());
    }

    /** 是否社区管理员 */
    public static boolean isCommunityAdmin() {
        return ROLE_COMMUNITY_ADMIN.equals(getCurrentRole());
    }

    /** 是否医护人员 */
    public static boolean isDoctor() {
        return ROLE_DOCTOR.equals(getCurrentRole());
    }

    /** 是否老人/家属 */
    public static boolean isElder() {
        return ROLE_ELDER.equals(getCurrentRole());
    }

    /** 是否管理员（社区管理员或系统管理员），即具备派单、建档等管理权限 */
    public static boolean isAdmin() {
        return isSysAdmin() || isCommunityAdmin();
    }
}
