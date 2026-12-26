#!/usr/bin/env bash
# ============================================================
# 日用品库存管理系统 第四阶段数据库一键执行脚本
# 功能：依次执行建库建表、初始化数据、事务演示、业务查询、验证脚本
# 警告：01_schema.sql 会重建 7 张业务表，请勿在生产或有重要数据的环境执行
#
# 用法示例：
#   MYSQL_USER=root MYSQL_PWD=123456 bash 04_数据库实施/sql/run_all.sh
#   使用本地 socket：
#   MYSQL_SOCKET=/var/run/mysqld/mysqld.sock MYSQL_USER=root bash 04_数据库实施/sql/run_all.sh
# ============================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_SOCKET="${MYSQL_SOCKET:-}"

if [[ -n "${MYSQL_PWD:-}" ]]; then
  export MYSQL_PWD
fi

MYSQL_ARGS=(--default-character-set=utf8mb4 --table -u"${MYSQL_USER}")
if [[ -n "${MYSQL_SOCKET}" ]]; then
  MYSQL_ARGS+=(--socket="${MYSQL_SOCKET}")
else
  MYSQL_ARGS+=(--host="${MYSQL_HOST}" --port="${MYSQL_PORT}")
fi

for file in 01_schema.sql 02_seed_data.sql 03_demo_transactions.sql 04_queries.sql 05_verification.sql; do
  echo "==================== 执行 ${file} ===================="
  mysql "${MYSQL_ARGS[@]}" < "${SCRIPT_DIR}/${file}"
done

echo "==================== 执行完成 ===================="
echo "可选：执行负向约束测试（预期出现 10 条约束拒绝错误）："
echo "mysql ${MYSQL_ARGS[*]} --force < \"${SCRIPT_DIR}/06_constraint_tests.sql\""
