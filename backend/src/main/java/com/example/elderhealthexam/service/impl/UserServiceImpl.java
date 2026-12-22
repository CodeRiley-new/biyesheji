package com.example.elderhealthexam.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.LoginDTO;
import com.example.elderhealthexam.dto.RegisterDTO;
import com.example.elderhealthexam.dto.UserDTO;
import com.example.elderhealthexam.dto.UserQuery;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.filter.JwtAuthenticationFilter;
import com.example.elderhealthexam.mapper.UserMapper;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.utils.JwtUtils;
import com.example.elderhealthexam.utils.RedisUtils;
import com.example.elderhealthexam.utils.SecurityUtils;
import com.example.elderhealthexam.vo.LoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 用户服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, SysUser> implements UserService {

    /** 默认角色：未指定角色时按「老人/家属」处理 */
    private static final String DEFAULT_ROLE = "ELDER";

    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final RedisUtils redisUtils;

    @Override
    public LoginVO login(LoginDTO loginDTO) {
        // 1. 查询用户
        SysUser user = getByUsername(loginDTO.getUsername());
        if (user == null) {
            log.warn("登录失败：用户不存在, username={}", loginDTO.getUsername());
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        // 2. 校验密码（BCrypt 密文比对）
        if (!passwordEncoder.matches(loginDTO.getPassword(), user.getPassword())) {
            log.warn("登录失败：密码错误, username={}", loginDTO.getUsername());
            throw new BusinessException(ResultCode.LOGIN_FAILED);
        }

        // 3. 校验账号状态
        if (user.getStatus() != null && user.getStatus() == 0) {
            log.warn("登录失败：账号已禁用, username={}", loginDTO.getUsername());
            throw new BusinessException(ResultCode.ACCOUNT_DISABLED);
        }

        // 4. 签发 JWT
        String role = StringUtils.hasText(user.getRole()) ? user.getRole() : DEFAULT_ROLE;
        String token = jwtUtils.createToken(user.getId(), user.getUsername(), role);

        // 5. 写入 Redis 登录态，用于主动注销与单点登录控制
        //    注意：Redis 不可用时降级为「仅 JWT 校验」，不影响登录
        boolean cached = redisUtils.set(
                JwtAuthenticationFilter.LOGIN_TOKEN_PREFIX + user.getId(),
                token,
                jwtUtils.getExpireMillis(),
                TimeUnit.MILLISECONDS);
        if (!cached) {
            log.warn("登录态写入 Redis 失败，已降级为纯 JWT 校验, userId={}", user.getId());
        }

        log.info("登录成功, userId={}, username={}, role={}", user.getId(), user.getUsername(), role);

        return LoginVO.builder()
                .token(token)
                .tokenType("Bearer")
                .expiresIn(jwtUtils.getExpireMillis())
                .userId(user.getId())
                .username(user.getUsername())
                .realName(user.getRealName())
                .role(role)
                .build();
    }

    @Override
    public SysUser getByUsername(String username) {
        if (!StringUtils.hasText(username)) {
            return null;
        }
        return getOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username)
                .last("LIMIT 1"));
    }

    @Override
    public SysUser getByUserId(Long userId) {
        if (userId == null) {
            return null;
        }
        return getById(userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long register(RegisterDTO registerDTO) {
        // 1. 用户名唯一性校验
        if (getByUsername(registerDTO.getUsername()) != null) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "用户名已存在");
        }

        // 2. 组装实体，密码加密后入库
        SysUser user = new SysUser();
        user.setUsername(registerDTO.getUsername());
        user.setPassword(passwordEncoder.encode(registerDTO.getPassword()));
        user.setRealName(registerDTO.getRealName());
        user.setPhone(registerDTO.getPhone());
        user.setRole(StringUtils.hasText(registerDTO.getRole()) ? registerDTO.getRole() : DEFAULT_ROLE);
        user.setStatus(1);
        user.setDeleted(0);

        save(user);
        log.info("注册成功, userId={}, username={}", user.getId(), user.getUsername());
        return user.getId();
    }

    @Override
    public void logout(Long userId) {
        if (userId == null) {
            return;
        }
        redisUtils.delete(JwtAuthenticationFilter.LOGIN_TOKEN_PREFIX + userId);
        log.info("退出登录, userId={}", userId);
    }

    // ==================== 用户管理（系统管理员） ====================

    /** 合法角色集合 */
    private static final Set<String> VALID_ROLES =
            Set.of(SecurityUtils.ROLE_ELDER, SecurityUtils.ROLE_DOCTOR,
                    SecurityUtils.ROLE_COMMUNITY_ADMIN, SecurityUtils.ROLE_SYS_ADMIN);

    @Override
    public Page<SysUser> pageUser(UserQuery query) {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .eq(StringUtils.hasText(query.getRole()), SysUser::getRole, query.getRole())
                .eq(query.getStatus() != null, SysUser::getStatus, query.getStatus())
                .eq(query.getCommunityId() != null, SysUser::getCommunityId, query.getCommunityId())
                .orderByDesc(SysUser::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw)
                    .or().like(SysUser::getRealName, kw)
                    .or().like(SysUser::getPhone, kw));
        }

        Page<SysUser> result = page(new Page<>(query.getCurrent(), query.getSize()), wrapper);
        // 统一抹掉密码字段，避免任何情况下泄露
        result.getRecords().forEach(u -> u.setPassword(null));
        return result;
    }

    @Override
    public SysUser getUserDetail(Long id) {
        SysUser user = getById(id);
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }
        user.setPassword(null);
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createUser(UserDTO dto) {
        if (getByUsername(dto.getUsername()) != null) {
            throw new BusinessException(ResultCode.DATA_DUPLICATE, "用户名已存在：" + dto.getUsername());
        }
        if (!StringUtils.hasText(dto.getPassword())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新增用户时密码不能为空");
        }
        validateRole(dto.getRole());

        SysUser user = new SysUser();
        user.setUsername(dto.getUsername().trim());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setRole(dto.getRole());
        user.setCommunityId(dto.getCommunityId());
        user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        user.setRemark(dto.getRemark());
        user.setDeleted(0);
        save(user);

        log.info("新增用户, id={}, username={}, role={}", user.getId(), user.getUsername(), user.getRole());
        return user.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(UserDTO dto) {
        if (dto.getId() == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "修改时必须传入用户 ID");
        }
        SysUser existing = getById(dto.getId());
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }
        validateRole(dto.getRole());

        // 用户名唯一性
        if (StringUtils.hasText(dto.getUsername())
                && !dto.getUsername().equals(existing.getUsername())) {
            SysUser dup = getByUsername(dto.getUsername());
            if (dup != null && !Objects.equals(dup.getId(), dto.getId())) {
                throw new BusinessException(ResultCode.DATA_DUPLICATE, "用户名已被占用：" + dto.getUsername());
            }
        }

        // 防止把最后一个系统管理员降级或禁用，导致无人可管理
        guardLastSysAdmin(existing, dto.getRole(), dto.getStatus(), false);

        SysUser update = new SysUser();
        update.setId(dto.getId());
        update.setUsername(StringUtils.hasText(dto.getUsername()) ? dto.getUsername().trim() : null);
        update.setRealName(dto.getRealName());
        update.setPhone(dto.getPhone());
        update.setRole(dto.getRole());
        update.setCommunityId(dto.getCommunityId());
        update.setStatus(dto.getStatus());
        update.setRemark(dto.getRemark());
        // 密码留空表示不修改：用 hasText 判断，纯空白字符同样视为「不修改」，
        // 避免把 " " 这类值当成新密码写进库里。
        if (StringUtils.hasText(dto.getPassword())) {
            update.setPassword(passwordEncoder.encode(dto.getPassword()));
        }
        updateById(update);
        log.info("修改用户, id={}, 密码是否更新={}", dto.getId(), StringUtils.hasText(dto.getPassword()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, Integer status) {
        SysUser existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "状态取值只能是 0（禁用）或 1（启用）");
        }
        guardLastSysAdmin(existing, null, status, false);

        SysUser statusUpdate = new SysUser();
        statusUpdate.setId(id);
        statusUpdate.setStatus(status);
        updateById(statusUpdate);

        // 禁用时立即清除登录态，让该用户马上掉线
        if (status == 0) {
            redisUtils.delete(JwtAuthenticationFilter.LOGIN_TOKEN_PREFIX + id);
            log.info("禁用用户并清除登录态, id={}", id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(Long id) {
        SysUser existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }
        if (Objects.equals(id, SecurityUtils.getCurrentUserId())) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR, "不能删除当前登录的自己");
        }
        guardLastSysAdmin(existing, null, null, true);

        removeById(id);
        redisUtils.delete(JwtAuthenticationFilter.LOGIN_TOKEN_PREFIX + id);
        log.info("删除用户, id={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(Long id, String newPassword) {
        SysUser existing = getById(id);
        if (existing == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }
        if (!StringUtils.hasText(newPassword) || newPassword.length() < 6) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "新密码长度不能少于 6 位");
        }
        SysUser pwdUpdate = new SysUser();
        pwdUpdate.setId(id);
        pwdUpdate.setPassword(passwordEncoder.encode(newPassword));
        updateById(pwdUpdate);
        // 重置密码后强制下线，要求用新密码重新登录
        redisUtils.delete(JwtAuthenticationFilter.LOGIN_TOKEN_PREFIX + id);
        log.info("重置用户密码, id={}", id);
    }

    @Override
    public List<SysUser> listDoctors() {
        List<SysUser> doctors = list(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRole, SecurityUtils.ROLE_DOCTOR)
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getId));
        doctors.forEach(d -> d.setPassword(null));
        return doctors;
    }

    /** 角色合法性 */
    private void validateRole(String role) {
        if (!StringUtils.hasText(role) || !VALID_ROLES.contains(role)) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    "角色编码不合法，可选值：ELDER / DOCTOR / COMMUNITY_ADMIN / SYS_ADMIN");
        }
    }

    /**
     * 保护最后一个可用系统管理员，避免把自己锁在系统外。
     *
     * @param existing  当前用户
     * @param newRole   新角色，null 表示不变更
     * @param newStatus 新状态，null 表示不变更
     * @param deleting  是否为删除操作
     */
    private void guardLastSysAdmin(SysUser existing, String newRole, Integer newStatus, boolean deleting) {
        if (!SecurityUtils.ROLE_SYS_ADMIN.equals(existing.getRole())) {
            return;
        }
        boolean losingAdmin = deleting
                || (newRole != null && !SecurityUtils.ROLE_SYS_ADMIN.equals(newRole))
                || (newStatus != null && newStatus == 0);
        if (!losingAdmin) {
            return;
        }
        Long remaining = count(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRole, SecurityUtils.ROLE_SYS_ADMIN)
                .eq(SysUser::getStatus, 1)
                .ne(SysUser::getId, existing.getId()));
        if (remaining == null || remaining == 0) {
            throw new BusinessException(ResultCode.BUSINESS_ERROR,
                    "系统至少需要保留一个启用状态的系统管理员，操作被拒绝");
        }
    }
}
