#!/usr/bin/env bash
# 一键启动权限管理后台（沙箱内使用）
# 用法：bash /workspace/permission-admin/start-all.sh
set -e

ROOT="$(cd "$(dirname "$0")" && pwd)"
JDK8="${JDK8_HOME:-/opt/jdk8}"
export MYSQL_PASSWORD="${MYSQL_PASSWORD:-root}"
# 国密接口加密配置（本机部署 env 文件，权限 600、不入库；不存在则由 application.yml 默认值/命令行环境变量决定）
if [ -f "$ROOT/server/config/crypto-dev.env" ]; then
  set -a
  . "$ROOT/server/config/crypto-dev.env"
  set +a
fi


echo "[1/5] 启动 Redis ..."
if ! redis-cli ping >/dev/null 2>&1; then
  redis-server --daemonize yes --port 6379 >/dev/null 2>&1
fi
redis-cli ping

echo "[2/5] 启动 MySQL ..."
if ! mysqladmin -uroot -p"$MYSQL_PASSWORD" ping >/dev/null 2>&1; then
  mkdir -p /var/run/mysqld && chown mysql:mysql /var/run/mysqld || true
  (service mysql start >/dev/null 2>&1 || (nohup mysqld_safe >/tmp/mysql.log 2>&1 &))
  for i in $(seq 1 15); do
    mysqladmin -uroot -p"$MYSQL_PASSWORD" ping >/dev/null 2>&1 && break
    sleep 2
  done
fi
mysqladmin -uroot -p"$MYSQL_PASSWORD" ping 2>/dev/null | tail -1

# 首次运行：库不存在则导入初始化脚本
if ! mysql -uroot -p"$MYSQL_PASSWORD" -e "USE permission_admin" >/dev/null 2>&1; then
  echo "        初始化数据库 ..."
  mysql -uroot -p"$MYSQL_PASSWORD" < "$ROOT/sql/permission_admin.sql"
fi

echo "[3/5] 构建后端（如 jar 不存在）..."
JAR="$ROOT/server/target/permission-admin-server.jar"
if [ ! -f "$JAR" ]; then
  (cd "$ROOT/server" && JAVA_HOME="$JDK8" PATH="$JDK8/bin:$PATH" mvn -q -DskipTests package)
fi

echo "[4/5] 启动后端 (8080) ..."
if ! curl -s -o /dev/null --max-time 2 http://127.0.0.1:8080/api/auth/captcha; then
  (cd "$ROOT/server" && JAVA_HOME="$JDK8" PATH="$JDK8/bin:$PATH" nohup java -jar "$JAR" > /tmp/server.log 2>&1 &)
  for i in $(seq 1 20); do
    grep -q "Started PermissionApplication" /tmp/server.log 2>/dev/null && break
    sleep 2
  done
fi
grep -c "Started PermissionApplication" /tmp/server.log || true

echo "[5/5] 启动前端入口 (3000，静态页 + /api 代理) ..."
if [ ! -d "$ROOT/web/dist" ]; then
  (cd "$ROOT/web" && pnpm install --reporter=silent >/dev/null 2>&1 || true; pnpm build)
fi
if ! curl -s -o /dev/null --max-time 2 http://127.0.0.1:3000/; then
  (cd "$ROOT/web" && nohup python3 serve.py 3000 > /tmp/preview.log 2>&1 &)
  sleep 2
fi

echo "--- 检查结果 ---"
curl -s -o /dev/null -w "前端(3000): %{http_code}\n" --max-time 3 http://127.0.0.1:3000/
curl -s -o /dev/null -w "后端(8080): %{http_code}\n" --max-time 3 http://127.0.0.1:8080/api/auth/captcha
echo "全部启动完成。登录账号 admin / Admin@123"
