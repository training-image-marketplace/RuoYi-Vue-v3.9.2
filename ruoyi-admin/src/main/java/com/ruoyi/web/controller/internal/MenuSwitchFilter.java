package com.ruoyi.web.controller.internal;

import java.io.IOException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import com.ruoyi.system.toggle.SwitchCatalog;
import com.ruoyi.system.toggle.SwitchConfigService;

/**
 * 菜单开关网关：平台把某些菜单关掉后，对应接口直接 403。
 *
 * 只拦「菜单对应的资源段」，不做前缀猜测；未配置的菜单默认放行。
 * 前端隐藏菜单是另一件事（可选），接口拦截才是平台验收的判据。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class MenuSwitchFilter extends OncePerRequestFilter
{
    private final SwitchConfigService switches;

    public MenuSwitchFilter(SwitchConfigService switches)
    {
        this.switches = switches;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        String path = request.getRequestURI();
        String menu = SwitchCatalog.menuOf(path);
        if (menu != null && !switches.menuEnabled(menu))
        {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":403,\"msg\":\"该菜单已被平台关闭（" + menu + "）\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}