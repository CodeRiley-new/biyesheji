package com.example.elderhealthexam.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.elderhealthexam.common.Result;
import com.example.elderhealthexam.dto.UserDTO;
import com.example.elderhealthexam.dto.UserQuery;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户管理接口（系统管理员）。
 */
@Slf4j
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@Tag(name = "07-用户管理", description = "用户账号的增删改查、启停用与密码重置")
@SecurityRequirement(name = "Bearer")
public class UserController {

    private final UserService userService;

    @GetMapping("/page")
    @Operation(summary = "分页查询用户", description = "返回结果不含密码字段")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Page<SysUser>> page(UserQuery query) {
        return Result.success(userService.pageUser(query));
    }

    @GetMapping("/doctors")
    @Operation(summary = "医护人员列表",
            description = "返回所有启用中的医护人员，供派单下拉选择。社区管理员也可调用")
    @PreAuthorize("hasAnyRole('COMMUNITY_ADMIN', 'SYS_ADMIN')")
    public Result<List<SysUser>> doctors() {
        return Result.success(userService.listDoctors());
    }

    @GetMapping("/{id}")
    @Operation(summary = "用户详情")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<SysUser> detail(@PathVariable Long id) {
        return Result.success(userService.getUserDetail(id));
    }

    @PostMapping
    @Operation(summary = "新增用户")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Long> create(@Valid @RequestBody UserDTO dto) {
        return Result.success("新增成功", userService.createUser(dto));
    }

    @PutMapping
    @Operation(summary = "修改用户", description = "密码留空表示不修改密码")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> update(@Valid @RequestBody UserDTO dto) {
        userService.updateUser(dto);
        return Result.success("修改成功", null);
    }

    @PutMapping("/{id}/status")
    @Operation(summary = "启用/禁用用户", description = "禁用后该用户的登录态会被立即清除")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> changeStatus(@PathVariable Long id,
                                     @Parameter(description = "1-启用，0-禁用") @RequestParam Integer status) {
        userService.changeStatus(id, status);
        return Result.success(status == 1 ? "已启用" : "已禁用", null);
    }

    @PutMapping("/{id}/password")
    @Operation(summary = "重置用户密码", description = "重置后该用户会被强制下线")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> resetPassword(@PathVariable Long id,
                                      @Parameter(description = "新密码，至少 6 位") @RequestParam String newPassword) {
        userService.resetPassword(id, newPassword);
        return Result.success("密码重置成功", null);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除用户", description = "不能删除自己，也不能删掉最后一个系统管理员")
    @PreAuthorize("hasRole('SYS_ADMIN')")
    public Result<Void> delete(@PathVariable Long id) {
        userService.deleteUser(id);
        return Result.success("删除成功", null);
    }
}
