#!/usr/bin/env bash
# 沙箱开机自启动入口（由平台自启动配置调用）
# 职责：按序拉起 Redis / MySQL / Spring Boot 后端，最后前台运行前端入口（3000），
# 平台侧配置了 restart:true，所以本脚本必须幂等：已在运行的服务直接跳过。
set -u

ROOT="/workspace/permission-admin"
JDK8="/opt/jdk8"
export MYSQL_PASSWORD="${MYSQL_PASSWORD:-root}"
LOG="/tmp/boot.log"
# 国密接口加密配置（本机部署 env 文件，权限 600、不入库；不存在则由 application.yml 默认值/命令行环境变量决定）
if [ -f "$ROOT/server/config/crypto-dev.env" ]; then
  set -a
  . "$ROOT/server/config/crypto-dev.env"
  set +a
fi


log() { echo "[$(date '+%F %T')] $*"; }

# 单实例保护：平台自启动与 supervisord 可能同时拉起本脚本，抢到锁的才继续
# 注意：不能用 flock + exec 9>file，fd 会被 redis/mysqld/java 等子进程继承，锁永不释放
LOCK_DIR="/tmp/permission-admin-boot.lockd"
if ! mkdir "$LOCK_DIR" 2>/dev/null; then
  OLD_PID="$(cat "$LOCK_DIR/pid" 2>/dev/null || true)"
  if [ -n "$OLD_PID" ] && kill -0 "$OLD_PID" 2>/dev/null; then
    log "another boot instance is holding the lock (pid $OLD_PID), exit"
    exit 0
  fi
  rm -rf "$LOCK_DIR"
  mkdir "$LOCK_DIR" 2>/dev/null || { log "lock dir unavailable, exit"; exit 0; }
fi
echo "$$" > "$LOCK_DIR/pid"
trap 'rm -rf "$LOCK_DIR"' EXIT

log "===== boot start ====="
mkdir -p /var/run/mysqld 2>/dev/null && chown mysql:mysql /var/run/mysqld 2>/dev/null

# 1. Redis
if ! redis-cli ping >/dev/null 2>&1; then
  log "starting redis"
  redis-server --daemonize yes --port 6379 >/dev/null 2>&1
  for i in $(seq 1 10); do redis-cli ping >/dev/null 2>&1 && break; sleep 1; done
fi
log "redis: $(redis-cli ping 2>&1)"

# 2. MySQL
if ! mysqladmin -uroot -p"$MYSQL_PASSWORD" ping >/dev/null 2>&1; then
  log "starting mysql"
  service mysql start >/dev/null 2>&1 || (nohup mysqld_safe >/tmp/mysql.log 2>&1 &)
  for i in $(seq 1 30); do
    mysqladmin -uroot -p"$MYSQL_PASSWORD" ping >/dev/null 2>&1 && break
    sleep 2
  done
fi
log "mysql: $(mysqladmin -uroot -p"$MYSQL_PASSWORD" ping 2>&1 | tail -1)"

# 首次启动若库不存在则自动导入初始化脚本
if ! mysql -uroot -p"$MYSQL_PASSWORD" -e "USE permission_admin" >/dev/null 2>&1; then
  log "importing init sql"
  mysql -uroot -p"$MYSQL_PASSWORD" < "$ROOT/sql/permission_admin.sql" >/dev/null 2>&1
fi

# 3. 后端
if ! curl -s -o /dev/null --max-time 2 http://127.0.0.1:8080/api/auth/captcha; then
  log "starting backend"
  JAR="$ROOT/server/target/permission-admin-server.jar"
  if [ ! -f "$JAR" ]; then
    log "ERROR: jar not found: $JAR"
  else
    (cd "$ROOT/server" && nohup "$JDK8/bin/java" -jar "$JAR" > /tmp/server.log 2>&1 &)
    for i in $(seq 1 30); do
      curl -s -o /dev/null --max-time 2 http://127.0.0.1:8080/api/auth/captcha && break
      sleep 2
    done
  fi
fi
log "backend: $(curl -s -o /dev/null -w '%{http_code}' --max-time 3 http://127.0.0.1:8080/api/auth/captcha)"

# 3.5 后端存活守护：每 15 秒探测一次，挂了自动重拉（随本进程组一起退出）
(
  while true; do
    sleep 15
    if ! curl -s -o /dev/null --max-time 3 http://127.0.0.1:8080/api/auth/captcha; then
      log "watchdog: backend down, restarting"
      (cd "$ROOT/server" && nohup "$JDK8/bin/java" -jar "$ROOT/server/target/permission-admin-server.jar" >> /tmp/server.log 2>&1 &)
    fi
  done
) &

# 4. 前端入口：前台运行，交给平台守护
log "starting web gateway on 3000 (foreground)"
exec python3 "$ROOT/web/serve.py" 3000
