package com.example.elderhealthexam.filter;

import com.example.elderhealthexam.common.ResultCode;
import com.example.elderhealthexam.entity.SysUser;
import com.example.elderhealthexam.utils.JwtUtils;
import com.example.elderhealthexam.utils.RedisUtils;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

/**
 * JWT 认证过滤器。
 *
 * <p>执行流程：</p>
 * <ol>
 *   <li>从请求头 {@code Authorization: Bearer xxx} 中取出 token；</li>
 *   <li>校验签名与过期时间；</li>
 *   <li>校验 Redis 中的登录态（支持主动注销 / 单点登录踢人）；</li>
 *   <li>把认证信息写入 {@link SecurityContextHolder}，后续接口即可通过
 *       {@code SecurityContextHolder} 或 {@code @AuthenticationPrincipal} 取到当前用户。</li>
 * </ol>
 *
 * <p>注意：本过滤器不负责抛出 401。若 token 缺失或无效，则不设置认证信息，
 * 由 Spring Security 的 {@code AuthorizationFilter} 决定放行或交给
 * {@link RestAuthenticationEntryPoint} 返回 401，这样白名单接口仍可匿名访问。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    /** 请求属性名：保存 token 校验失败原因，供未认证处理器输出更精确的提示 */
    public static final String ATTR_AUTH_ERROR = "JWT_AUTH_ERROR";

    /** Redis 中保存登录态的 key 前缀 */
    public static final String LOGIN_TOKEN_PREFIX = "elder:login:token:";

    private final JwtUtils jwtUtils;
    private final RedisUtils redisUtils;

    @Value("${jwt.header:Authorization}")
    private String header;

    @Value("${jwt.prefix:Bearer }")
    private String prefix;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        String token = resolveToken(request);

        // 无 token 或已存在认证信息，直接放行
        if (!StringUtils.hasText(token) || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        Claims claims = jwtUtils.parseToken(token);
        if (claims == null) {
            // 区分「过期」与「无效」，便于前端决定是否跳登录页
            String error = jwtUtils.isExpired(token)
                    ? ResultCode.TOKEN_EXPIRED.getMessage()
                    : ResultCode.TOKEN_INVALID.getMessage();
            request.setAttribute(ATTR_AUTH_ERROR, error);
            log.debug("Token 校验失败: {}", error);
            filterChain.doFilter(request, response);
            return;
        }

        // 校验 Redis 登录态：已注销 / 被踢下线 / 已在别处登录，都视为 token 失效
        Number userIdClaim = claims.get(JwtUtils.CLAIM_USER_ID, Number.class);
        Long userId = userIdClaim == null ? null : userIdClaim.longValue();
        String username = claims.get(JwtUtils.CLAIM_USERNAME, String.class);
        String role = claims.get(JwtUtils.CLAIM_ROLE, String.class);

        if (userId == null) {
            request.setAttribute(ATTR_AUTH_ERROR, ResultCode.TOKEN_INVALID.getMessage());
            filterChain.doFilter(request, response);
            return;
        }

        String redisKey = LOGIN_TOKEN_PREFIX + userId;
        Object cached = redisUtils.get(redisKey);

        if (RedisUtils.isUnavailable(cached)) {
            // Redis 不可用：降级为「仅校验 JWT」，保证系统仍可用
            log.warn("Redis 不可用，登录态校验已降级为纯 JWT 校验, userId={}", userId);
        } else if (cached == null) {
            // Redis 中不存在该用户的登录态：
            // 可能是 ①已调用 /logout 注销 ②被踢下线 ③Redis 重启导致登录态丢失
            // 无论哪种，都不应再信任该 token，否则「退出登录」将形同虚设。
            request.setAttribute(ATTR_AUTH_ERROR, "登录状态已失效，请重新登录");
            log.warn("登录态不存在，拒绝访问, userId={}", userId);
            filterChain.doFilter(request, response);
            return;
        } else if (!token.equals(String.valueOf(cached))) {
            // Redis 中存的是另一个 token，说明该账号已在别处登录
            request.setAttribute(ATTR_AUTH_ERROR, "账号已在其他设备登录，请重新登录");
            log.warn("检测到重复登录, userId={}", userId);
            filterChain.doFilter(request, response);
            return;
        }

        // 构建认证对象：principal 为用户名，authorities 为 ROLE_xxx
        SysUser principal = new SysUser();
        principal.setId(userId);
        principal.setUsername(username);
        principal.setRole(role);

        String authority = StringUtils.hasText(role) ? "ROLE_" + role : "ROLE_ELDER";
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                Collections.singletonList(new SimpleGrantedAuthority(authority)));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContextHolder.getContext().setAuthentication(authentication);
        log.debug("JWT 认证通过, userId={}, username={}, role={}", userId, username, role);

        filterChain.doFilter(request, response);
    }

    /**
     * 从请求头解析 token，兼容带前缀（Bearer ）与不带前缀两种写法。
     */
    private String resolveToken(HttpServletRequest request) {
        String value = request.getHeader(header);
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmedPrefix = prefix == null ? "" : prefix.trim();
        if (!trimmedPrefix.isEmpty() && value.startsWith(trimmedPrefix)) {
            return value.substring(trimmedPrefix.length()).trim();
        }
        return value.trim();
    }
}
