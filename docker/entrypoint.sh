#!/bin/sh
# 单镜像启动脚本：等库 -> 初始化 -> 起 Redis -> 起后端 -> 前台跑 nginx
# 必需：APP_DB_HOST APP_DB_NAME APP_DB_USER
# 可选：APP_DB_PORT(3306) APP_DB_PASSWORD APP_UPLOAD_DIR(/app/uploadPath)
#       CAPTCHA_ENABLED(false) JAVA_OPTS
set -e

# 平台用 command 覆盖 CMD，ENTRYPOINT 会收到形如 `sh -c "ENV=... /entrypoint.sh"` 的参数；
# 有参数就把参数当命令执行（env 赋值在那一层生效），没有参数才走默认启动流程。
if [ "$#" -gt 0 ]; then
  exec "$@"
fi

: "${APP_DB_HOST:?APP_DB_HOST is required}"
: "${APP_DB_NAME:?APP_DB_NAME is required}"
: "${APP_DB_USER:?APP_DB_USER is required}"
APP_DB_PORT="${APP_DB_PORT:-3306}"
APP_UPLOAD_DIR="${APP_UPLOAD_DIR:-/app/uploadPath}"

MYSQL="mysql --connect-timeout=3 --default-character-set=utf8mb4 -h${APP_DB_HOST} -P${APP_DB_PORT} -u${APP_DB_USER}"
if [ -n "${APP_DB_PASSWORD:-}" ]; then
  MYSQL="${MYSQL} -p${APP_DB_PASSWORD}"
fi

echo "[init] waiting for mysql ${APP_DB_HOST}:${APP_DB_PORT} ..."
i=0
until ${MYSQL} -N -B -e "SELECT 1" >/dev/null 2>&1; do
  i=$((i+1))
  if [ "${i}" -ge 60 ]; then
    echo "[init] mysql not ready after 120s" >&2
    exit 1
  fi
  sleep 2
done

# 平台会先把库建好；独立部署时尝试自建（无权限就忽略）
${MYSQL} -e "CREATE DATABASE IF NOT EXISTS \`${APP_DB_NAME}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci" >/dev/null 2>&1 || true

table_exists() {
  ${MYSQL} -N -B -e "SELECT COUNT(*) FROM information_schema.tables \
    WHERE table_schema='${APP_DB_NAME}' AND table_name='$1'" | grep -q '^1$'
}

# 建表：脚本本身带 DROP TABLE IF EXISTS，只在缺表时执行
if ! table_exists sys_user; then
  echo "[init] loading sql/ry_20260320.sql into ${APP_DB_NAME}"
  ${MYSQL} "${APP_DB_NAME}" < /app/sql/ry_20260320.sql
fi
if ! table_exists QRTZ_LOCKS; then
  echo "[init] loading sql/quartz.sql into ${APP_DB_NAME}"
  ${MYSQL} "${APP_DB_NAME}" < /app/sql/quartz.sql
fi

# 教学环境默认关验证码，避免批量开环境/自动化时卡在验证码
if [ "${CAPTCHA_ENABLED:-false}" = "false" ]; then
  ${MYSQL} "${APP_DB_NAME}" -e \
    "UPDATE sys_config SET config_value='false' WHERE config_key='sys.account.captchaEnabled'" || true
fi

mkdir -p "${APP_UPLOAD_DIR}"
chown -R www-data:www-data "${APP_UPLOAD_DIR}" 2>/dev/null || true

# 容器内 Redis（RuoYi 的 token / 验证码 / 缓存都依赖它）
if [ "${REDIS_EMBEDDED:-true}" = "true" ]; then
  echo "[init] starting embedded redis"
  redis-server --bind 127.0.0.1 --port 6379 --save '' --appendonly no --daemonize yes
fi

echo "[init] starting ruoyi backend on :8080"
# shellcheck disable=SC2086
java ${JAVA_OPTS:--Xms128m -Xmx512m} -jar /app/app.jar &

# 等后端起来再放流量（失败也让 nginx 起，便于看到 502 之外的错误页）
for _ in $(seq 1 60); do
  if curl -fsS -o /dev/null "http://127.0.0.1:8080/captchaImage" 2>/dev/null; then
    echo "[init] backend is up"
    break
  fi
  sleep 1
done

echo "[init] starting nginx on :8889"
exec nginx -c /app/nginx.conf -g 'daemon off;'