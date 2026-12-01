package com.ruoyi.system.toggle;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开关目录：可关闭菜单 + 可注入缺陷。
 *
 * code 同时是平台的开关项 code；分组名（bugs- 前缀与 menus）只是给老师看的，
 * 平台不认具体名字，换一份目录平台侧不用改。
 */
public final class SwitchCatalog
{
    // ---- 缺陷码（业务代码里用 SwitchConfigService.bugOn(code) 分支）----
    public static final String RY01 = "RY-01"; // 越权：重置密码接口不校验权限
    public static final String RY02 = "RY-02"; // 分页失效：翻页永远第 1 页
    public static final String RY03 = "RY-03"; // 导出忽略筛选条件
    public static final String RY04 = "RY-04"; // 用户名唯一性校验缺失
    public static final String RY05 = "RY-05"; // 停用账号仍可登录
    public static final String RY06 = "RY-06"; // 改密码不校验原密码

    public record Bug(String code, String name, String nameEn)
    {
    }

    public record Menu(String code, String name, String nameEn, String prefix)
    {
    }

    private static final List<Bug> BUGS = List.of(
            new Bug(RY01, "重置密码接口不校验权限", "Reset password without permission"),
            new Bug(RY06, "改密码不校验原密码", "Password change skips old password"),
            new Bug(RY02, "翻页永远返回第 1 页", "Pagination always page 1"),
            new Bug(RY03, "导出忽略筛选条件", "Export ignores filters"),
            new Bug(RY04, "用户名可以重复", "Duplicate username allowed"),
            new Bug(RY05, "停用账号仍可登录", "Disabled account can log in"));

    private static final List<Menu> MENUS = List.of(
            new Menu("user", "用户管理", "Users", "/system/user"),
            new Menu("role", "角色管理", "Roles", "/system/role"),
            new Menu("menu", "菜单管理", "Menus", "/system/menu"),
            new Menu("dept", "部门管理", "Departments", "/system/dept"),
            new Menu("post", "岗位管理", "Posts", "/system/post"),
            new Menu("dict", "字典管理", "Dictionaries", "/system/dict"),
            new Menu("config", "参数设置", "Parameters", "/system/config"),
            new Menu("notice", "通知公告", "Notices", "/system/notice"),
            new Menu("job", "定时任务", "Scheduled jobs", "/monitor/job"),
            new Menu("gen", "代码生成", "Code generator", "/tool/gen"),
            new Menu("druid", "数据监控", "Druid monitor", "/monitor/druid"));

    /** 关掉菜单也不能拦的公共接口：参数键查询（登录页/前端初始化用）、个人中心资料。 */
    private static final List<String> WHITELIST = List.of(
            "/system/config/configKey/",
            "/system/user/profile");

    private SwitchCatalog()
    {
    }

    public static List<Bug> bugs()
    {
        return BUGS;
    }

    public static List<Menu> menus()
    {
        return MENUS;
    }

    /** 请求路径 -> 菜单 code；没命中返回 null。 */
    public static String menuOf(String path)
    {
        if (path == null || path.isEmpty())
        {
            return null;
        }
        for (String allowed : WHITELIST)
        {
            if (path.startsWith(allowed))
            {
                return null;
            }
        }
        for (Menu menu : MENUS)
        {
            if (path.equals(menu.prefix()) || path.startsWith(menu.prefix() + "/"))
            {
                return menu.code();
            }
            if ("druid".equals(menu.code())
                    && (path.equals("/druid") || path.startsWith("/druid/")))
            {
                return "druid";
            }
        }
        return null;
    }

    /** 菜单组件路径 -> 菜单 code；没命中返回 null（目录、其他页面）。 */
    public static String menuCodeOfComponent(String component)
    {
        if (component == null || component.isBlank())
        {
            return null;
        }
        String c = component.trim();
        if (c.startsWith("system/user")) return "user";
        if (c.startsWith("system/role")) return "role";
        if (c.startsWith("system/menu")) return "menu";
        if (c.startsWith("system/dept")) return "dept";
        if (c.startsWith("system/post")) return "post";
        if (c.startsWith("system/dict")) return "dict";
        if (c.startsWith("system/config")) return "config";
        if (c.startsWith("system/notice")) return "notice";
        if (c.startsWith("monitor/job")) return "job";
        if (c.startsWith("monitor/druid")) return "druid";
        if (c.startsWith("tool/gen")) return "gen";
        return null;
    }

    /** 平台 GET /internal/switches/schema 的开关组清单。 */
    public static List<Map<String, Object>> groups()
    {
        List<Map<String, Object>> groups = new ArrayList<>();
        groups.add(group("bugs-auth", "权限类缺陷", "Auth defects", List.of(RY01, RY06)));
        groups.add(group("bugs-data", "数据类缺陷", "Data defects", List.of(RY02, RY03, RY04)));
        groups.add(group("bugs-state", "状态类缺陷", "State defects", List.of(RY05)));
        groups.add(menusGroup());
        return groups;
    }

    private static Map<String, Object> group(String code, String name, String nameEn, List<String> bugCodes)
    {
        List<Map<String, Object>> items = new ArrayList<>();
        for (String bugCode : bugCodes)
        {
            Bug bug = BUGS.stream().filter(b -> b.code().equals(bugCode)).findFirst().orElseThrow();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", bug.code());
            item.put("name", bug.name());
            item.put("name_en", bug.nameEn());
            items.add(item);
        }
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("code", code);
        group.put("name", name);
        group.put("name_en", nameEn);
        group.put("default", Boolean.FALSE);
        group.put("items", items);
        return group;
    }

    private static Map<String, Object> menusGroup()
    {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Menu menu : MENUS)
        {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("code", menu.code());
            item.put("name", menu.name());
            item.put("name_en", menu.nameEn());
            items.add(item);
        }
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("code", "menus");
        group.put("name", "可关闭菜单");
        group.put("name_en", "Closable menus");
        group.put("default", Boolean.TRUE);
        group.put("items", items);
        return group;
    }
}