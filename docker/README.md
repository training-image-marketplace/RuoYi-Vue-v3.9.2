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
