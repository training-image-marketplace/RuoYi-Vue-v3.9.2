package com.ruoyi.web.controller.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.annotation.Anonymous;
import com.ruoyi.system.toggle.SwitchCatalog;
import com.ruoyi.system.toggle.SwitchConfigService;

/**
 * 实训平台的内部接口（平台契约见 docs/08 §2）。
 *
 * 成功一律 {code:200,msg:"ok",data:...} 且 HTTP 200；失败必须给真实状态码，
 * 不能走 RuoYi 的 AjaxResult（异常会被包成 HTTP 200 + code 500，平台会当成成功）。
 */
@Anonymous
@RestController
@RequestMapping("/internal")
public class InternalSwitchController
{
    private final SwitchConfigService switches;

    public InternalSwitchController(SwitchConfigService switches)
    {
        this.switches = switches;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "up");
        return ok(data);
    }

    /** 平台读开关组清单：镜像自报有哪些组、每组有哪些项。 */
    @GetMapping("/switches/schema")
    public ResponseEntity<Map<String, Object>> schema()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("list", SwitchCatalog.groups());
        return ok(data);
    }

    /** 调试用：看当前 all 作用域的配置。 */
    @GetMapping("/switches")
    public ResponseEntity<Map<String, Object>> get(
            @RequestParam(value = "scope", defaultValue = "all") String scope,
            @RequestParam(value = "scope_id", defaultValue = "0") long scopeId)
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", scope);
        data.put("scope_id", scopeId);
        data.put("config", switches.load(scope, scopeId));
        return ok(data);
    }

    /** 平台下发：{scope, scope_id, config:{组:{项:布尔}}}，整份覆盖。 */
    @PutMapping("/switches")
    public ResponseEntity<Map<String, Object>> put(@RequestBody Map<String, Object> payload)
    {
        String scope = payload.get("scope") == null ? "all" : String.valueOf(payload.get("scope"));
        long scopeId = payload.get("scope_id") instanceof Number n ? n.longValue() : 0L;
        if (!"all".equals(scope) && !"group".equals(scope) && !"personal".equals(scope))
        {
            return fail(400, "scope 只能是 all / group / personal");
        }
        if (!"all".equals(scope) && scopeId <= 0)
        {
            return fail(400, scope + " 作用域必须带 scope_id");
        }
        Map<String, Map<String, Boolean>> config = toConfig(payload.get("config"));
        if (config == null)
        {
            return fail(400, "config 必须形如 {组:{项:布尔}}");
        }
        switches.save(scope, scopeId, config);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scope", scope);
        data.put("scope_id", scopeId);
        return ok(data);
    }

    private ResponseEntity<Map<String, Object>> ok(Object data)
    {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", 200);
        body.put("msg", "ok");
        body.put("data", data);
        return ResponseEntity.ok(body);
    }

    private ResponseEntity<Map<String, Object>> fail(int code, String msg)
    {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("msg", msg);
        return ResponseEntity.status(code).body(body);
    }

    /** 平台下发的是 {组:{项:布尔}}；这里只做形状校验，不认业务字段。 */
    @SuppressWarnings("unchecked")
    private Map<String, Map<String, Boolean>> toConfig(Object raw)
    {
        if (!(raw instanceof Map<?, ?> groups))
        {
            return null;
        }
        Map<String, Map<String, Boolean>> config = new LinkedHashMap<>();
        for (Map.Entry<?, ?> group : groups.entrySet())
        {
            if (!(group.getValue() instanceof Map<?, ?> items))
            {
                return null;
            }
            Map<String, Boolean> converted = new LinkedHashMap<>();
            for (Map.Entry<?, ?> item : items.entrySet())
            {
                Object value = item.getValue();
                if (!(value instanceof Boolean flag))
                {
                    return null;
                }
                converted.put(String.valueOf(item.getKey()), flag);
            }
            config.put(String.valueOf(group.getKey()), converted);
        }
        return config;
    }
}