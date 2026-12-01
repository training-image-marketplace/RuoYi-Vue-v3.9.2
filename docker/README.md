# RuoYi 单镜像说明

一个镜像包含：前端静态站点（nginx）+ 后端 jar（Spring Boot）+ 容器内 Redis + 建表自举。

## 环境变量

| 变量 | 必填 | 默认 | 说明 |
| --- | --- | --- | --- |
| APP_DB_HOST | ✅ | — | MySQL 主机（平台注入的命令里一般是 host.docker.internal） |
| APP_DB_PORT | | 3306 | |
| APP_DB_NAME | ✅ | — | 库名；平台会按实例改写 |
| APP_DB_USER | ✅ | — | 平台侧是 pt_app |
| APP_DB_PASSWORD | | 空 | |
| APP_UPLOAD_DIR | | /app/uploadPath | 上传根目录，建议挂卷 |
| CAPTCHA_ENABLED | | false | 初始化后写入 sys_config；需要验证码测试时设 true |
| INTERNAL_TOKEN | | 空 | 平台内部接口令牌；平台按实例注入并改写启动命令。空值时只允许回环访问 |
| REDIS_EMBEDDED | | true | 容器内起 redis-server；接外部 Redis 时设 false 并配 REDIS_HOST/PORT |
| JAVA_OPTS | | -Xms128m -Xmx512m | |

## 端口

- 容器对外：8889（nginx）
- 容器内后端：8080（不对外）
- 容器内 Redis：127.0.0.1:6379

## 构建与运行

```bash
docker build -t practical-training/ruoyi:3.9.2 .
docker run -d -p 8889:8889 \
  -e APP_DB_HOST=host.docker.internal -e APP_DB_PORT=3306 \
  -e APP_DB_USER=pt_app -e APP_DB_PASSWORD='***' \
  -e APP_DB_NAME=ry-vue \
  -v ruoyi_uploads:/app/uploadPath \
  practical-training/ruoyi:3.9.2
```

## 平台内部接口（供实训平台下发开关）

| 端点 | 说明 |
| --- | --- |
| GET /internal/health | 存活 |
| GET /internal/switches/schema | 开关组清单（当前 1 组 menus，11 项） |
| PUT /internal/switches | 下发配置 {scope,scope_id,config}，落库 sys_switch_config |
| GET /internal/switches | 调试：回显配置 |

- 鉴权：X-Internal-Token（读 INTERNAL_TOKEN，回退 RUOYI_INTERNAL_TOKEN；常量时间比较）。
- 失败返回真实状态码（400/401/403），成功才是 HTTP 200 + {code:200}。
- 菜单关闭时对应接口直接 403；表 sys_switch_config 由代码启动时自建。

## 开关分组与缺陷

| 组 | 项 |
| --- | --- |
| bugs-auth | RY-01 重置密码不校验权限；RY-06 改密不校验原密码 |
| bugs-data | RY-02 翻页永远第 1 页；RY-03 导出忽略筛选；RY-04 用户名可重复 |
| bugs-state | RY-05 停用账号仍可登录 |
| menus | 11 个可关闭菜单（关掉后接口 403） |

缺陷默认关，只有平台下发 true 才生效。

> RY-04 别拿 admin 做重名实验（会产生两条 admin，之后登录报 selectOne found: 2）；
> RY-01 要用**无角色用户**演示，RuoYi 的「普通角色」权限很大，看不出越权。

## 与平台的启动方式

平台用 `command` 覆盖 CMD，但不会覆盖 ENTRYPOINT。本镜像的 entrypoint 开头会判断参数：
有参数就 `exec "$@"`（把平台给的 `sh -c "ENV=… /entrypoint.sh"` 原样跑掉），没有才走默认流程。
所以既能在平台上被 command 注入环境变量，也能 `docker run -e …` 直接起。

## 初始化逻辑

1. 等 MySQL 可连（最多 120 秒）；
2. 尝试建库（无权限时忽略，平台会先建好）；
3. 缺 `sys_user` 时导入 `sql/ry_20260320.sql`；缺 `QRTZ_LOCKS` 时导入 `sql/quartz.sql`；
4. `CAPTCHA_ENABLED=false` 时把 `sys.account.captchaEnabled` 改成 false；
5. 起 Redis → 起 jar（:8080）→ 前台跑 nginx（:8889）。

> 两个 SQL 都是 `drop table if exists` 的重建脚本，**只在缺表时执行**；重启不会清库。

## 已知限制

- 前端口令：admin / admin123，部署后请改。
- 未实现 `/internal/switches`（平台开关下发用），见 docs/08 `10.4。
- 镜像约 714 MB（Debian base + nginx + redis + mysql client）。