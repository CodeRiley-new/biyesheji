package com.example.elderhealthexam.controller;

import com.example.elderhealthexam.common.BusinessException;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.dto.LoginDTO;
import com.example.elderhealthexam.dto.RegisterDTO;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.UserService;
import com.example.elderhealthexam.vo.LoginVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 认证相关接口。
 */
@Slf4j
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "01-认证管理", description = "登录、注册、登出、当前用户信息")
public class AuthController {

    private final UserService userService;

    /**
     * 健康检查（无需登录），用于确认服务是否正常启动。
     */
    @GetMapping("/health")
    @Operation(summary = "健康检查", description = "无需登录，返回服务运行状态")
    public Result<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("application", "elder-health-exam");
        data.put("time", LocalDateTime.now());
        return Result.success("服务运行正常", data);
    }

    /**
     * 登录接口。
     *
     * <p>示例请求：</p>
     * <pre>
     * POST /api/auth/login
     * { "username": "admin", "password": "123456" }
     * </pre>
     *
     * @param loginDTO 登录参数
     * @return token 及基本用户信息
     */
    @PostMapping("/login")
    @Operation(summary = "登录", description = "校验用户名密码，成功返回 JWT token。测试账号：admin / 123456")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO loginDTO) {
        LoginVO loginVO = userService.login(loginDTO);
        return Result.success("登录成功", loginVO);
    }

    /**
     * 注册接口（框架示例，可按需开放或限制为管理员调用）。
     */
    @PostMapping("/register")
    @Operation(summary = "注册", description = "新增用户，密码以 BCrypt 加密存储")
    public Result<Long> register(@Valid @RequestBody RegisterDTO registerDTO) {
        return Result.success("注册成功", userService.register(registerDTO));
    }

    /**
     * 获取当前登录用户信息（需要 token）。
     */
    @GetMapping("/me")
    @Operation(summary = "当前登录用户", description = "根据 token 解析出当前用户信息",
            security = @SecurityRequirement(name = "Bearer"))
    public Result<SysUser> currentUser(
            @Parameter(hidden = true) Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }

        SysUser principal = (SysUser) authentication.getPrincipal();
        SysUser user = userService.getByUserId(principal.getId());
        if (user == null) {
            throw new BusinessException(ResultCode.DATA_NOT_EXIST, "用户不存在");
        }

        // 出于安全考虑不返回密码
        user.setPassword(null);
        return Result.success(user);
    }

    /**
     * 退出登录：清除 Redis 中的登录态。
     */
    @PostMapping("/logout")
    @Operation(summary = "退出登录", description = "清除服务端登录态，前端同时删除本地 token",
            security = @SecurityRequirement(name = "Bearer"))
    public Result<Void> logout() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof SysUser principal) {
            userService.logout(principal.getId());
        }
        return Result.success("退出成功", null);
    }
}
