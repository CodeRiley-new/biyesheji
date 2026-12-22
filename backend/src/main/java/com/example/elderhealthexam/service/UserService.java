package com.example.elderhealthexam.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.example.elderhealthexam.dto.LoginDTO;
import com.example.elderhealthexam.dto.RegisterDTO;
import com.example.elderhealthexam.dto.UserDTO;
import com.example.elderhealthexam.dto.UserQuery;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.vo.LoginVO;

import java.util.List;

/**
 * 用户服务接口。
 */
public interface UserService extends IService<SysUser> {

    /**
     * 登录：校验用户名密码，成功后签发 JWT 并写入 Redis 登录态。
     *
     * @param loginDTO 登录参数
     * @return 登录结果（含 token）
     */
    LoginVO login(LoginDTO loginDTO);

    /**
     * 根据用户名查询用户。
     *
     * @param username 用户名
     * @return 用户实体，不存在返回 {@code null}
     */
    SysUser getByUsername(String username);

    /**
     * 根据用户 ID 查询用户。
     *
     * @param userId 用户 ID
     * @return 用户实体，不存在返回 {@code null}
     */
    SysUser getByUserId(Long userId);

    /**
     * 注册用户（框架示例实现，密码使用 BCrypt 加密后入库）。
     *
     * @param registerDTO 注册参数
     * @return 新用户 ID
     */
    Long register(RegisterDTO registerDTO);

    /**
     * 退出登录：清除 Redis 中的登录态。
     *
     * @param userId 用户 ID
     */
    void logout(Long userId);

    // ==================== 用户管理（系统管理员） ====================

    /**
     * 分页查询用户（返回结果不含密码）。
     */
    Page<SysUser> pageUser(UserQuery query);

    /** 用户详情（不含密码） */
    SysUser getUserDetail(Long id);

    /** 新增用户 */
    Long createUser(UserDTO dto);

    /** 修改用户（密码留空表示不修改） */
    void updateUser(UserDTO dto);

    /**
     * 启用 / 禁用用户。
     *
     * <p>禁用时会同时清除该用户的 Redis 登录态，使其立即下线。</p>
     */
    void changeStatus(Long id, Integer status);

    /** 删除用户（逻辑删除） */
    void deleteUser(Long id);

    /** 重置密码 */
    void resetPassword(Long id, String newPassword);

    /** 查询所有启用中的医护人员（供派单下拉选择） */
    List<SysUser> listDoctors();
}
