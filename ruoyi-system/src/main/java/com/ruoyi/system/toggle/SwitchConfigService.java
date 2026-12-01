package com.ruoyi.system.toggle;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.TypeReference;

/**
 * 平台开关配置的存取。
 *
 * 存储结构：{"<组>":{"<项>":true}}，例如 {"menus":{"user":false}}。
 * 平台会把「全体 ⊕ 小组 ⊕ 个人」合并成 all 再下发，所以这里只需要存一层。
 */
@Service
public class SwitchConfigService
{
    private static final Logger log = LoggerFactory.getLogger(SwitchConfigService.class);
    private static final TypeReference<Map<String, Map<String, Boolean>>> CONFIG_TYPE =
            new TypeReference<Map<String, Map<String, Boolean>>>() { };
    /** 菜单判断每次请求都会读，加个短缓存；保存时立即失效。 */
    private static final long CACHE_TTL_MS = 5000L;

    private final DataSource dataSource;
    private volatile Map<String, Map<String, Boolean>> cache;
    private volatile long cacheAt = 0L;

    public SwitchConfigService(DataSource dataSource)
    {
        this.dataSource = dataSource;
        ensureTable();
    }

    /** 老库没有这张表也能跑：启动时补建，不依赖 SQL 初始化脚本。 */
    private void ensureTable()
    {
        String ddl = "CREATE TABLE IF NOT EXISTS sys_switch_config ("
                + " scope VARCHAR(16) NOT NULL,"
                + " scope_id BIGINT NOT NULL DEFAULT 0,"
                + " config_json TEXT NOT NULL,"
                + " update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,"
                + " PRIMARY KEY (scope, scope_id)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
        try (Connection conn = dataSource.getConnection(); Statement st = conn.createStatement())
        {
            st.execute(ddl);
        }
        catch (SQLException e)
        {
            log.warn("创建 sys_switch_config 失败（开关将不可用）: {}", e.getMessage());
        }
    }

    public Map<String, Map<String, Boolean>> load(String scope, long scopeId)
    {
        String sql = "SELECT config_json FROM sys_switch_config WHERE scope = ? AND scope_id = ?";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setString(1, scope);
            ps.setLong(2, scopeId);
            try (ResultSet rs = ps.executeQuery())
            {
                if (rs.next())
                {
                    return parse(rs.getString(1));
                }
            }
        }
        catch (SQLException e)
        {
            log.warn("读取开关配置失败 scope={} scopeId={}: {}", scope, scopeId, e.getMessage());
        }
        return new LinkedHashMap<>();
    }

    public void save(String scope, long scopeId, Map<String, Map<String, Boolean>> config)
    {
        String json;
        try
        {
            json = JSON.toJSONString(config == null ? Collections.emptyMap() : config);
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("配置不是合法的 JSON 对象", e);
        }
        String sql = "INSERT INTO sys_switch_config (scope, scope_id, config_json) VALUES (?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE config_json = VALUES(config_json)";
        try (Connection conn = dataSource.getConnection(); PreparedStatement ps = conn.prepareStatement(sql))
        {
            ps.setString(1, scope);
            ps.setLong(2, scopeId);
            ps.setString(3, json);
            ps.executeUpdate();
            cache = null;
        }
        catch (SQLException e)
        {
            throw new IllegalStateException("保存开关配置失败: " + e.getMessage(), e);
        }
    }

    /** all 作用域的配置（带 5 秒缓存）。 */
    public Map<String, Map<String, Boolean>> effective()
    {
        long now = System.currentTimeMillis();
        Map<String, Map<String, Boolean>> snapshot = cache;
        if (snapshot != null && now - cacheAt < CACHE_TTL_MS)
        {
            return snapshot;
        }
        snapshot = load("all", 0L);
        cache = snapshot;
        cacheAt = now;
        return snapshot;
    }

    /** 缺陷默认关：只有显式配置 true 才生效。 */
    public boolean bugOn(String code)
    {
        Map<String, Boolean> bugs = effective().get("bugs");
        if (bugs == null || bugs.isEmpty())
        {
            return false;
        }
        return Boolean.TRUE.equals(bugs.get(code));
    }

    /** 未配置的菜单默认开着；显式 false 才算关闭。 */
    public boolean menuEnabled(String code)
    {
        Map<String, Boolean> menus = effective().get("menus");
        if (menus == null || menus.isEmpty())
        {
            return true;
        }
        Boolean value = menus.get(code);
        return value == null || value;
    }

    private Map<String, Map<String, Boolean>> parse(String json)
    {
        if (json == null || json.isBlank())
        {
            return new LinkedHashMap<>();
        }
        try
        {
            Map<String, Map<String, Boolean>> parsed = JSON.parseObject(json, CONFIG_TYPE);
            return parsed == null ? new LinkedHashMap<>() : parsed;
        }
        catch (Exception e)
        {
            log.warn("开关配置 JSON 解析失败，按未配置处理: {}", e.getMessage());
            return new LinkedHashMap<>();
        }
    }
}