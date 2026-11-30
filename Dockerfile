# syntax=docker/dockerfile:1
# RuoYi-Vue 单镜像：前端静态站点 + 后端 jar +（可选）容器内 Redis
# 构建：docker build -t practical-training/ruoyi:3.9.2 .
# 运行：见 docker/entrypoint.sh 的环境变量约定（APP_DB_* / APP_UPLOAD_DIR / INTERNAL_TOKEN）

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml ./
COPY ruoyi-admin/pom.xml ruoyi-admin/
COPY ruoyi-common/pom.xml ruoyi-common/
COPY ruoyi-framework/pom.xml ruoyi-framework/
COPY ruoyi-generator/pom.xml ruoyi-generator/
COPY ruoyi-quartz/pom.xml ruoyi-quartz/
COPY ruoyi-system/pom.xml ruoyi-system/
RUN mvn -B -q -DskipTests dependency:go-offline
COPY . .
RUN mvn -B -q -DskipTests package

FROM node:16-alpine AS ui
WORKDIR /ui
COPY ruoyi-ui/package.json ./
# 官方仓库未提供 package-lock.json，只能 npm install
RUN npm install --no-audit --no-fund
COPY ruoyi-ui/ ./
RUN npm run build:prod

FROM eclipse-temurin:17-jre
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx512m" \
    APP_UPLOAD_DIR=/app/uploadPath
RUN apt-get update \
 && apt-get install -y --no-install-recommends nginx redis-server default-mysql-client curl tzdata \
 && rm -rf /var/lib/apt/lists/* \
 && ln -sf /usr/share/zoneinfo/Asia/Shanghai /etc/localtime
WORKDIR /app
COPY --from=build /src/ruoyi-admin/target/ruoyi-admin.jar /app/app.jar
COPY --from=ui /ui/dist /app/web
COPY docker/nginx.conf /app/nginx.conf
COPY docker/entrypoint.sh /entrypoint.sh
COPY sql /app/sql
RUN chmod +x /entrypoint.sh && mkdir -p /app/uploadPath
EXPOSE 8889
ENTRYPOINT ["/entrypoint.sh"]