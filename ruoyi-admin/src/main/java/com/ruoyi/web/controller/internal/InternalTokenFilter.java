package com.ruoyi.web.controller.internal;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * /internal/** 的令牌校验（平台契约：X-Internal-Token）。
 *
 * 令牌来源：INTERNAL_TOKEN（平台按实例注入并改写启动命令）→ RUOYI_INTERNAL_TOKEN（兼容旧命名）。
 * 未配置令牌时只允许回环地址访问，避免镜像默认「无鉴权」。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class InternalTokenFilter extends OncePerRequestFilter
{
    private static final Logger log = LoggerFactory.getLogger(InternalTokenFilter.class);
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        String path = request.getRequestURI();
        if (path == null || !path.startsWith("/internal/"))
        {
            chain.doFilter(request, response);
            return;
        }

        String expected = firstNonBlank(System.getenv("INTERNAL_TOKEN"), System.getenv("RUOYI_INTERNAL_TOKEN"));
        if (expected == null)
        {
            if (LOOPBACK.contains(request.getRemoteAddr()))
            {
                chain.doFilter(request, response);
                return;
            }
            reject(response, "内部接口未配置令牌，只允许本机访问");
            return;
        }

        String provided = request.getHeader("X-Internal-Token");
        if (provided != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8)))
        {
            chain.doFilter(request, response);
            return;
        }

        log.warn("内部接口令牌校验失败: {} {}", request.getMethod(), path);
        reject(response, "X-Internal-Token 无效");
    }

    private void reject(HttpServletResponse response, String msg) throws IOException
    {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"code\":401,\"msg\":\"" + msg + "\"}");
    }

    private String firstNonBlank(String... values)
    {
        for (String value : values)
        {
            if (value != null && !value.isBlank())
            {
                return value;
            }
        }
        return null;
    }
}
