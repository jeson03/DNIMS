#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
DNIMS 日用品库存管理系统 —— Java Web 功能/权限/事务/统计自动化验收脚本
通过真实 HTTP 请求访问运行中的应用，并用 mysql 客户端核对数据库结果。
运行前请重置数据库基线（01_schema.sql + 02_seed_data.sql）并启动应用。
结果写入 functional_results.json 与 functional_results.md。
"""
import html as html_lib
import json
import os
import re
import subprocess
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor
from decimal import Decimal, ROUND_HALF_UP
from urllib.parse import urlparse

import requests

BASE = os.environ.get('DNIMS_BASE', 'http://127.0.0.1:8080')
MYSQL_SOCKET = os.environ.get('MYSQL_SOCKET', '/tmp/dnims_mysql/mysql.sock')
MYSQL_USER = os.environ.get('MYSQL_USER', 'root')
ROOT_DIR = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SQL_DIR = os.path.join(ROOT_DIR, '04_数据库实施', 'sql')
OUT_DIR = os.path.dirname(os.path.abspath(__file__))

RESULTS = []
RUN_AT = time.strftime('%Y-%m-%d %H:%M:%S')


# ------------------------------------------------------------------ 工具函数
def sql(query):
    p = subprocess.run(
        ['mysql', '--default-character-set=utf8mb4', '--socket=' + MYSQL_SOCKET,
         '-u' + MYSQL_USER, 'dnims', '-N', '-B', '-e', query],
        capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError('SQL 失败: ' + p.stderr + '\n' + query)
    return [line.split('\t') for line in p.stdout.splitlines()]


def scalar(query):
    rows = sql(query)
    return rows[0][0] if rows else None


def reset_db():
    for name in ('01_schema.sql', '02_seed_data.sql'):
        with open(os.path.join(SQL_DIR, name), 'rb') as fh:
            p = subprocess.run(
                ['mysql', '--default-character-set=utf8mb4', '--socket=' + MYSQL_SOCKET,
                 '-u' + MYSQL_USER],
                stdin=fh, capture_output=True)
            if p.returncode != 0:
                raise RuntimeError('导入 %s 失败: %s' % (name, p.stderr.decode('utf-8', 'ignore')))


def T(cid, module, title, expected, passed, actual=''):
    actual = re.sub(r'\s+', ' ', str(actual)).strip()
    if len(actual) > 260:
        actual = actual[:257] + '...'
    RESULTS.append({
        'id': cid, 'module': module, 'title': title, 'expected': expected,
        'actual': actual, 'passed': bool(passed)
    })
    print(('PASS ' if passed else 'FAIL ') + cid + ' ' + title + ('' if passed else '  >>> ' + actual))
    return bool(passed)


def txt(resp):
    resp.encoding = 'utf-8'
    return resp.text


def plain(fragment):
    s = re.sub(r'<script.*?</script>', ' ', fragment, flags=re.S)
    s = re.sub(r'<style.*?</style>', ' ', s, flags=re.S)
    s = re.sub(r'<[^>]+>', ' ', s)
    s = html_lib.unescape(s)
    return re.sub(r'\s+', ' ', s).strip()


def main_text(resp):
    m = re.search(r'<main[^>]*>(.*?)</main>', txt(resp), re.S)
    return plain(m.group(1) if m else txt(resp))


def page_text(resp):
    return plain(txt(resp))


def loc_path(resp):
    loc = resp.headers.get('Location', '')
    u = urlparse(loc)
    return u.path + (('?' + u.query) if u.query else '')


def has(resp, s):
    return s in txt(resp)


def fmt(dec):
    return str(Decimal(str(dec)).quantize(Decimal('0.01'), rounding=ROUND_HALF_UP))


def login(username, password):
    s = requests.Session()
    r = s.post(BASE + '/login', data={'username': username, 'password': password},
               allow_redirects=False, timeout=20)
    ok = r.status_code == 302 and not loc_path(r).startswith('/login')
    return s, ok, r


def get(s, path, **kw):
    kw.setdefault('timeout', 25)
    return s.get(BASE + path, **kw)


def post(s, path, data=None, follow=True):
    r = s.post(BASE + path, data=data or {}, allow_redirects=follow, timeout=25)
    r.encoding = 'utf-8'
    return r


def error_msg(resp):
    """从错误页或表单页取出 .alert-error 文本（失败返回较短片段）。"""
    m = re.search(r'class="alert alert-error"[^>]*>(.*?)</div>', txt(resp), re.S)
    if m:
        return plain(m.group(1))
    m = re.search(r'class="alert alert-success"[^>]*>(.*?)</div>', txt(resp), re.S)
    if m:
        return plain(m.group(1))
    return main_text(resp)[:220]


def success_msg(resp):
    m = re.search(r'class="alert alert-success"[^>]*>(.*?)</div>', txt(resp), re.S)
    return plain(m.group(1)) if m else ''


def flash_error(resp):
    m = re.search(r'class="alert alert-error"[^>]*>(.*?)</div>', txt(resp), re.S)
    return plain(m.group(1)) if m else ''


def badge_count(resp):
    m = re.search(r'class="nav-badge"[^>]*>(\d+)<', txt(resp))
    return int(m.group(1)) if m else 0


def stat_cards(resp):
    """把统计分析页 main 中的统计卡片拆成 {label: (value, hint)}。"""
    html = txt(resp)
    m = re.search(r'<main[^>]*>(.*?)</main>', html, re.S)
    main = m.group(1) if m else html
    parts = main.split('<div class="stat-card')
    cards = {}
    for part in parts[1:]:
        ml = re.search(r'class="stat-label"[^>]*>(.*?)</div>', part, re.S)
        mb = re.search(r'class="stat-value"[^>]*>(.*?)</div>', part, re.S)
        mh = re.search(r'class="stat-hint"[^>]*>(.*?)</div>', part, re.S)
        if ml and mb:
            cards[plain(ml.group(1))] = (plain(mb.group(1)), plain(mh.group(1)) if mh else '')
    return cards


def warning_rows(resp):
    """解析低库存预警页的预警行（表格单元格文本）。"""
    rows = []
    for tr in re.findall(r'<tr[^>]*class="row-warning[^"]*"[^>]*>(.*?)</tr>', txt(resp), re.S):
        cells = [plain(td) for td in re.findall(r'<td[^>]*>(.*?)</td>', tr, re.S)]
        if len(cells) >= 9:
            rows.append(cells)
    return rows


def num_in(text):
    m = re.search(r'-?\d+(?:\.\d+)?', text.replace(',', ''))
    return m.group(0) if m else None


def table_rows(section_html):
    """解析 section 内所有 tbody 的 tr，返回每个 tr 的单元格文本列表。"""
    rows = []
    for tr in re.findall(r'<tr[^>]*>(.*?)</tr>', section_html, re.S):
        cells = [plain(td) for td in re.findall(r'<td[^>]*>(.*?)</td>', tr, re.S)]
        if cells:
            rows.append(cells)
    return rows


# ------------------------------------------------------------------ 开始
print('重置数据库基线...')
reset_db()
print('运行时间:', RUN_AT)
mode = 'unset'

# ================================================================== T1 登录认证与权限
print('\n===== T1 登录认证与访问控制 =====')

# T1-01 未登录重定向
s_anon = requests.Session()
r = get(s_anon, '/inventory', allow_redirects=False)
T('T1-01', 'T1 登录与权限', '未登录访问受保护页面重定向到登录页',
  'HTTP 302，Location=/login',
  r.status_code == 302 and loc_path(r) == '/login',
  'HTTP %s Location=%s' % (r.status_code, loc_path(r)))

# T1-02 错误密码
s = requests.Session()
r = post(s, '/login', {'username': 'admin', 'password': 'wrongpass'}, follow=False)
r2 = get(s, '/login?x=1')
T('T1-02', 'T1 登录与权限', '密码错误时登录失败并显示统一提示',
  '302 回 /login，页面显示“用户名或密码错误”',
  r.status_code == 302 and loc_path(r) == '/login' and '用户名或密码错误' in txt(r2),
  'Location=%s 提示=%s' % (loc_path(r), error_msg(r2)))

# T1-03 不存在用户
s = requests.Session()
r = post(s, '/login', {'username': 'nosuchuser', 'password': 'Whatever@123'}, follow=False)
r2 = get(s, '/login')
T('T1-03', 'T1 登录与权限', '用户名不存在返回与密码错误相同的提示',
  '页面仅显示“用户名或密码错误”，不泄露账号是否存在',
  r.status_code == 302 and '用户名或密码错误' in txt(r2) and '不存在' not in txt(r2),
  '提示=%s' % error_msg(r2))

# T1-04 管理员登录
s_admin, ok, r = login('admin', 'Admin@123')
dash = get(s_admin, '/')
dt = txt(dash)
T('T1-04', 'T1 登录与权限', '管理员 admin 登录成功并进入工作台',
  '登录 302 到 /；工作台显示“系统管理员”、导航含“用户管理”',
  ok and dash.status_code == 200 and '系统管理员' in dt and 'href="/users"' in dt and '工作台' in dt,
  'login=%s HTTP %s；导航含用户管理=%s' % (ok, dash.status_code, 'href="/users"' in dt))

# T1-05 操作员登录与用户管理拦截
s_op, ok, r = login('operator', 'Operator@123')
dash_op = get(s_op, '/')
r = get(s_op, '/users')
T('T1-05', 'T1 登录与权限', '库存操作员登录后无“用户管理”入口，直接访问 /users 被拒绝',
  '工作台不含 /users 链接；GET /users 返回 HTTP 403“无访问权限”',
  ok and 'href="/users"' not in txt(dash_op) and r.status_code == 403
  and '当前账号（库存操作员）没有访问该功能的权限' in txt(r),
  'HTTP %s 提示=%s' % (r.status_code, error_msg(r) if r.status_code != 200 else ''))

# T1-06 查询人员只读：GET/POST 新增业务都被 403
s_vw, ok, r = login('viewer', 'Viewer@123')
vw_results = []
for path, data in [
    ('/inbound/new', None), ('/outbound/new', None),
    ('/inbound', {'inboundTime': '2026-12-25T10:00', 'details[0].productId': '1', 'details[0].quantity': '1'}),
    ('/outbound', {'outboundTime': '2026-12-25T10:00', 'details[0].productId': '1', 'details[0].quantity': '1'}),
    ('/categories/save', {'categoryName': '越权分类'}),
    ('/products/save', {'productCode': 'HACK1', 'productName': '越权商品', 'categoryId': '1', 'unit': '个', 'unitPrice': '1', 'safetyStock': '1', 'productStatus': '1'}),
    ('/users/save', {'username': 'hacker', 'realName': '越权', 'role': 'ADMIN', 'userStatus': '1', 'password': 'Hacker@123', 'confirmPassword': 'Hacker@123'}),
]:
    resp = get(s_vw, path) if data is None else post(s_vw, path, data, follow=False)
    vw_results.append((path, resp.status_code))
orders_after = scalar("SELECT (SELECT COUNT(*) FROM inbound_order)+(SELECT COUNT(*) FROM outbound_order)")
products_after = scalar("SELECT COUNT(*) FROM product")
users_after = scalar("SELECT COUNT(*) FROM sys_user")
T('T1-06', 'T1 登录与权限', '查询人员 viewer 的新增页面与写操作 POST 全部被服务端拦截（403）',
  'GET /inbound/new、/outbound/new 及 5 个写接口均 HTTP 403；数据库无任何新增',
  ok and all(code == 403 for _, code in vw_results)
  and orders_after == '4' and products_after == '13' and users_after == '3',
  '状态=%s；单据=%s 商品=%s 用户=%s' % (vw_results, orders_after, products_after, users_after))

# T1-07 操作员的越权写操作
op_results = []
for path, data in [
    ('/categories/new', None),
    ('/products/new', None),
    ('/products/save', {'productCode': 'HACK2'}),
    ('/categories/save', {'categoryName': '越权分类'}),
    ('/categories/1/delete', {}),
    ('/users/new', None),
    ('/users/2/reset-password', {'password': 'Hacked@123', 'confirmPassword': 'Hacked@123'}),
]:
    resp = get(s_op, path) if data is None else post(s_op, path, data, follow=False)
    op_results.append((path, resp.status_code))
T('T1-07', 'T1 登录与权限', '库存操作员越权访问管理员功能全部被拒绝',
  '分类/商品/用户写接口及管理员页面均 HTTP 403',
  all(code == 403 for _, code in op_results),
  '状态=%s' % op_results)

# T1-08 登录前保存目标地址
s = requests.Session()
r = get(s, '/stats?from=2026-12-01&to=2026-12-31', allow_redirects=False)
r2 = post(s, '/login', {'username': 'admin', 'password': 'Admin@123'}, follow=False)
saved_path = loc_path(r2)
r3 = get(s, saved_path)
T('T1-08', 'T1 登录与权限', '未登录访问目标页面，登录后自动跳回原地址',
  '登录 302 Location 为 /stats?from=2026-12-01&to=2026-12-31，随后可正常打开',
  r.status_code == 302 and saved_path == '/stats?from=2026-12-01&to=2026-12-31' and r3.status_code == 200,
  'Location=%s；目标页 HTTP %s' % (saved_path, r3.status_code))

# T1-09 退出登录
r = post(s, '/logout', {}, follow=False)
r2 = get(s, '/login?logout=1')
r3 = get(s, '/', allow_redirects=False)
T('T1-09', 'T1 登录与权限', '退出登录后会话失效',
  'POST /logout 302 到 /login?logout=1 并提示已退出；再访问 / 302 回 /login',
  r.status_code == 302 and loc_path(r) == '/login?logout=1'
  and '您已安全退出系统' in txt(r2) and r3.status_code == 302 and loc_path(r3) == '/login',
  'logout→%s；提示=%s；再访问/→%s %s' % (loc_path(r), plain(r2.text)[:40], r3.status_code, loc_path(r3)))

# T1-10 会话固定防护
s = requests.Session()
get(s, '/login')
before = s.cookies.get('JSESSIONID')
r = post(s, '/login', {'username': 'admin', 'password': 'Admin@123'}, follow=False)
after = s.cookies.get('JSESSIONID')
T('T1-10', 'T1 登录与权限', '登录成功后更换会话标识，防止会话固定攻击',
  '登录前后 JSESSIONID 不同',
  bool(before) and bool(after) and before != after,
  'before=%s... after=%s...' % (str(before)[:8], str(after)[:8]))

# ================================================================== T2 用户管理
print('\n===== T2 用户管理 =====')
pw_ok = 'Zhangsan@2026'
r = post(s_admin, '/users/save', {
    'userId': '', 'username': 'zhangsan', 'realName': '张三', 'role': 'OPERATOR',
    'userStatus': '1', 'password': pw_ok, 'confirmPassword': pw_ok})
row = sql("SELECT user_id, username, real_name, role, user_status, password_hash FROM sys_user WHERE username='zhangsan'")
row = row[0] if row else None
uid = int(row[0]) if row else -1
hash1 = row[5] if row else ''
T('T2-01', 'T2 用户管理', '管理员新增用户 zhangsan（库存操作员）',
  '提示“用户【zhangsan】创建成功”；数据库角色 OPERATOR、状态 1，密码保存为 bcrypt 哈希',
  '用户【zhangsan】创建成功' in txt(r) and row and row[3] == 'OPERATOR' and row[4] == '1'
  and hash1.startswith('$2') and len(hash1) == 60 and pw_ok not in hash1,
  '提示=%s；role=%s status=%s hash前缀=%s len=%s' % (success_msg(r), row[3] if row else '无', row[4] if row else '', hash1[:7], len(hash1)))

# T2-02 用户名重复
r = post(s_admin, '/users/save', {
    'userId': '', 'username': 'zhangsan', 'realName': '重复用户', 'role': 'VIEWER',
    'userStatus': '1', 'password': 'Other@2026', 'confirmPassword': 'Other@2026'})
dup_cnt = scalar("SELECT COUNT(*) FROM sys_user WHERE username='zhangsan'")
T('T2-02', 'T2 用户管理', '新增重复用户名被拒绝，且不向页面回显密码',
  '表单页提示“用户名【zhangsan】已存在”；库中仅 1 条；页面不含提交的密码',
  '用户名【zhangsan】已存在' in txt(r) and dup_cnt == '1' and 'Other@2026' not in txt(r),
  '提示=%s；重复数=%s；密码回显=%s' % (error_msg(r), dup_cnt, 'Other@2026' in txt(r)))

# T2-03~05 密码策略
cases = [
    ('T2-03', 'weakling', 'abc123', 'abc123', '密码长度需为 8-64 位', '密码长度不足 8 位'),
    ('T2-04', 'nodigit1', 'abcdefgh', 'abcdefgh', '密码必须同时包含字母和数字', '密码不含数字'),
    ('T2-05', 'mismatch1', 'Abcd1234', 'Abcd12345', '两次输入的密码不一致', '两次密码不一致'),
]
for cid, uname, p1, p2, expect, desc in cases:
    r = post(s_admin, '/users/save', {
        'userId': '', 'username': uname, 'realName': '测试用户', 'role': 'VIEWER',
        'userStatus': '1', 'password': p1, 'confirmPassword': p2})
    cnt = scalar("SELECT COUNT(*) FROM sys_user WHERE username='%s'" % uname)
    T(cid, 'T2 用户管理', '新增用户密码策略校验：' + desc,
      '提示“%s”，用户未写入数据库' % expect,
      expect in txt(r) and cnt == '0', '提示=%s；入库条数=%s' % (error_msg(r), cnt))

# T2-06 用户名格式
r = post(s_admin, '/users/save', {
    'userId': '', 'username': 'bad name', 'realName': '格式测试', 'role': 'VIEWER',
    'userStatus': '1', 'password': 'Abcd1234', 'confirmPassword': 'Abcd1234'})
cnt = scalar("SELECT COUNT(*) FROM sys_user WHERE username='bad name'")
T('T2-06', 'T2 用户管理', '用户名格式非法被服务端校验拒绝',
  '提示“用户名只能包含字母、数字、下划线，长度 2-30 位”，未入库',
  '用户名只能包含字母、数字、下划线，长度 2-30 位' in txt(r) and cnt == '0',
  '提示=%s；入库条数=%s' % (error_msg(r), cnt))

# T2-07 姓名必填
r = post(s_admin, '/users/save', {
    'userId': '', 'username': 'noname1', 'realName': '   ', 'role': 'VIEWER',
    'userStatus': '1', 'password': 'Abcd1234', 'confirmPassword': 'Abcd1234'})
cnt = scalar("SELECT COUNT(*) FROM sys_user WHERE username='noname1'")
T('T2-07', 'T2 用户管理', '姓名为空白被服务端校验拒绝',
  '提示“姓名不能为空”，未入库',
  '姓名不能为空' in txt(r) and cnt == '0', '提示=%s；入库条数=%s' % (error_msg(r), cnt))

# T2-08 修改用户资料（用户名只读，篡改 username 无效）
r = post(s_admin, '/users/save', {
    'userId': str(uid), 'username': 'hacked', 'realName': '张三丰', 'role': 'VIEWER', 'userStatus': '1'})
row = sql("SELECT username, real_name, role, user_status FROM sys_user WHERE user_id=%d" % uid)[0]
T('T2-08', 'T2 用户管理', '编辑用户资料：姓名、角色、状态生效，用户名不可篡改',
  '提示“用户资料已更新”；数据库 username 仍为 zhangsan，姓名=张三丰，角色=VIEWER',
  '用户资料已更新' in txt(r) and row == ['zhangsan', '张三丰', 'VIEWER', '1'],
  '提示=%s；数据库=%s' % (success_msg(r), row))

# T2-09/10 当前管理员不能停用/降级
r1 = post(s_admin, '/users/save', {
    'userId': '1', 'username': 'admin', 'realName': '系统管理员', 'role': 'ADMIN', 'userStatus': '0'})
a1 = sql("SELECT role, user_status FROM sys_user WHERE user_id=1")[0]
r2 = post(s_admin, '/users/save', {
    'userId': '1', 'username': 'admin', 'realName': '系统管理员', 'role': 'OPERATOR', 'userStatus': '1'})
a2 = sql("SELECT role, user_status FROM sys_user WHERE user_id=1")[0]
T('T2-09', 'T2 用户管理', '管理员不能停用或降级当前登录的账号',
  '两种提交均提示“不能停用或降级当前登录的管理员账号”，数据库仍为 ADMIN/启用；当前会话仍可用',
  '不能停用或降级当前登录的管理员账号' in txt(r1)
  and '不能停用或降级当前登录的管理员账号' in txt(r2)
  and a1 == ['ADMIN', '1'] and a2 == ['ADMIN', '1'] and get(s_admin, '/users').status_code == 200,
  '停用提示=%s；降级提示=%s；数据库=%s/%s' % (error_msg(r1), error_msg(r2), a1, a2))

# T2-11 重置密码（两次不一致）
old_hash = scalar("SELECT password_hash FROM sys_user WHERE user_id=%d" % uid)
r = post(s_admin, '/users/%d/reset-password' % uid,
         {'password': 'NewZhangsan@2026', 'confirmPassword': 'Different@2026'})
same_hash = scalar("SELECT password_hash FROM sys_user WHERE user_id=%d" % uid)
T('T2-11', 'T2 用户管理', '重置密码时两次输入不一致被拒绝',
  '提示“两次输入的密码不一致”，数据库密码哈希未变化',
  '两次输入的密码不一致' in txt(r) and same_hash == old_hash,
  '提示=%s；哈希未变=%s' % (flash_error(r), same_hash == old_hash))

# T2-12 重置密码（成功）+ 新密码生效
r = post(s_admin, '/users/%d/reset-password' % uid,
         {'password': 'NewZhangsan@2026', 'confirmPassword': 'NewZhangsan@2026'})
new_hash = scalar("SELECT password_hash FROM sys_user WHERE user_id=%d" % uid)
s_bad, ok_old, _ = login('zhangsan', 'Zhangsan@2026')
s_zs, ok_new, _ = login('zhangsan', 'NewZhangsan@2026')
zs_dash = get(s_zs, '/')
T('T2-12', 'T2 用户管理', '管理员重置密码后仅新密码可登录',
  '提示“密码已重置”；哈希变化；旧密码登录失败，新密码登录成功且工作台为“查询人员”',
  '密码已重置' in txt(r) and new_hash != old_hash and not ok_old and ok_new
  and '查询人员' in txt(zs_dash) and '只读查询账号' in txt(zs_dash),
  '提示=%s；哈希变化=%s；旧密码登录=%s；新密码登录=%s' % (success_msg(r), new_hash != old_hash, ok_old, ok_new))

# T2-13 停用用户
r = post(s_admin, '/users/save', {
    'userId': str(uid), 'username': 'zhangsan', 'realName': '张三丰', 'role': 'VIEWER', 'userStatus': '0'})
st = scalar("SELECT user_status FROM sys_user WHERE user_id=%d" % uid)
T('T2-13', 'T2 用户管理', '管理员停用用户 zhangsan',
  '提示“用户资料已更新”，数据库 user_status=0',
  '用户资料已更新' in txt(r) and st == '0', '提示=%s；user_status=%s' % (success_msg(r), st))

# T2-14 已登录会话立即失效
r = get(s_zs, '/inventory', allow_redirects=False)
r2 = get(s_zs, '/login?disabled=1')
T('T2-14', 'T2 用户管理', '用户被停用后已有会话下一次请求立即失效',
  'GET /inventory 返回 302 到 /login?disabled=1，登录页提示“账号已停用或已被删除，登录状态已失效”',
  r.status_code == 302 and loc_path(r) == '/login?disabled=1'
  and '账号已停用或已被删除，登录状态已失效' in txt(r2),
  'HTTP %s Location=%s；提示=%s' % (r.status_code, loc_path(r), error_msg(r2)))

# T2-15 停用用户无法再次登录
s = requests.Session()
r = post(s, '/login', {'username': 'zhangsan', 'password': 'NewZhangsan@2026'}, follow=False)
r2 = get(s, '/login')
T('T2-15', 'T2 用户管理', '已停用用户无法登录',
  '登录 302 回 /login，页面提示“账号已停用，请联系管理员”',
  r.status_code == 302 and loc_path(r) == '/login' and '账号已停用，请联系管理员' in txt(r2),
  'Location=%s；提示=%s' % (loc_path(r), error_msg(r2)))

# T2-16 不存在的用户
r = get(s_admin, '/users/9999/edit')
r2 = post(s_admin, '/users/9999/reset-password', {'password': 'Abcd1234', 'confirmPassword': 'Abcd1234'})
T('T2-16', 'T2 用户管理', '访问/重置不存在的用户返回 404 错误页',
  '两请求均 HTTP 404，页面显示“资源不存在”“用户不存在（编号 9999）”',
  r.status_code == 404 and '用户不存在（编号 9999）' in txt(r)
  and r2.status_code == 404 and '用户不存在（编号 9999）' in txt(r2),
  'GET HTTP %s；POST HTTP %s' % (r.status_code, r2.status_code))

# T2-17 数据库所有密码均为 bcrypt
hashes = [x[0] for x in sql("SELECT password_hash FROM sys_user")]
plaintexts = ['Admin@123', 'Operator@123', 'Viewer@123', 'NewZhangsan@2026']
T('T2-17', 'T2 用户管理', '数据库所有用户密码均以 bcrypt 哈希保存',
  '全部哈希为 bcrypt（$2a$ 或 $2b$，成本因子 12）且长度 60，不包含任何明文密码',
  len(hashes) == 4 and all(re.match(r'^\$2[aby]\$\d\d\$', h) and len(h) == 60 for h in hashes)
  and all(p not in h for h in hashes for p in plaintexts),
  '用户数=%d 哈希前缀=%s' % (len(hashes), [h[:7] for h in hashes]))

# ================================================================== T3 商品分类
print('\n===== T3 商品分类管理 =====')
r = post(s_admin, '/categories/save', {'categoryId': '', 'categoryName': '消毒用品', 'categoryDesc': '消毒液、酒精等'})
cid = int(scalar("SELECT category_id FROM product_category WHERE category_name='消毒用品'"))
T('T3-01', 'T3 商品分类', '新增商品分类“消毒用品”',
  '提示“商品分类【消毒用品】创建成功”；数据库新增 1 条分类',
  '商品分类【消毒用品】创建成功' in txt(r) and cid > 0, '提示=%s；category_id=%s' % (success_msg(r), cid))

r = post(s_admin, '/categories/save', {'categoryId': '', 'categoryName': '消毒用品', 'categoryDesc': '重复'})
cnt = scalar("SELECT COUNT(*) FROM product_category WHERE category_name='消毒用品'")
T('T3-02', 'T3 商品分类', '分类名称重复被拒绝',
  '提示“分类名称【消毒用品】已存在”；库中仅 1 条',
  '分类名称【消毒用品】已存在' in txt(r) and cnt == '1', '提示=%s；条数=%s' % (error_msg(r), cnt))

r = post(s_admin, '/categories/save', {'categoryId': str(cid), 'categoryName': '消毒清洁', 'categoryDesc': '消毒液、酒精、洗手凝胶等'})
row = sql("SELECT category_name, category_desc FROM product_category WHERE category_id=%d" % cid)[0]
T('T3-03', 'T3 商品分类', '编辑分类名称与说明',
  '提示“商品分类已更新”；数据库 name=消毒清洁、desc 已更新',
  '商品分类已更新' in txt(r) and row[0] == '消毒清洁' and row[1] == '消毒液、酒精、洗手凝胶等',
  '提示=%s；数据库=%s' % (success_msg(r), row))

# T3-04 删除空分类
post(s_admin, '/categories/save', {'categoryId': '', 'categoryName': '临时分类', 'categoryDesc': ''})
temp_id = int(scalar("SELECT category_id FROM product_category WHERE category_name='临时分类'"))
r = post(s_admin, '/categories/%d/delete' % temp_id, {})
cnt = scalar("SELECT COUNT(*) FROM product_category WHERE category_name='临时分类'")
T('T3-04', 'T3 商品分类', '删除未被商品引用的空分类',
  '提示“商品分类已删除”；数据库记录已删除',
  '商品分类已删除' in txt(r) and cnt == '0', '提示=%s；剩余条数=%s' % (success_msg(r), cnt))

# T3-05 删除被引用的分类
prod_in_cat1 = scalar("SELECT COUNT(*) FROM product WHERE category_id=1")
r = post(s_admin, '/categories/1/delete', {})
exists = scalar("SELECT COUNT(*) FROM product_category WHERE category_id=1")
expect = '该分类下还有 %s 个商品，不能删除；请先调整这些商品的分类' % prod_in_cat1
T('T3-05', 'T3 商品分类', '删除已被商品引用的分类被业务校验拒绝',
  '提示“%s”；分类仍存在' % expect,
  expect in txt(r) and exists == '1', '提示=%s；存在=%s' % (flash_error(r), exists))

# T3-06 分类名称为空
r = post(s_admin, '/categories/save', {'categoryId': '', 'categoryName': '   ', 'categoryDesc': 'x'})
T('T3-06', 'T3 商品分类', '分类名称为空白被服务端拒绝',
  '提示“分类名称不能为空”', '分类名称不能为空' in txt(r), '提示=%s' % error_msg(r))

# T3-07 分类说明超长
r = post(s_admin, '/categories/save', {'categoryId': '', 'categoryName': '超长说明分类', 'categoryDesc': '说' * 256})
cnt = scalar("SELECT COUNT(*) FROM product_category WHERE category_name='超长说明分类'")
T('T3-07', 'T3 商品分类', '分类说明超过 255 字符被拒绝',
  '提示“分类说明长度不能超过 255 个字符”，未入库',
  '分类说明长度不能超过 255 个字符' in txt(r) and cnt == '0', '提示=%s；入库=%s' % (error_msg(r), cnt))

# T3-08 列表展示 + 不存在分类
lst = get(s_admin, '/categories')
r = get(s_admin, '/categories/9999/edit')
T('T3-08', 'T3 商品分类', '分类列表展示关联商品数；访问不存在分类返回 404',
  '列表包含“消毒清洁”与关联商品数；/categories/9999/edit 返回 404“商品分类不存在（编号 9999）”',
  '消毒清洁' in txt(lst) and '关联商品数' in txt(lst) and r.status_code == 404
  and '商品分类不存在（编号 9999）' in txt(r),
  '列表含分类=%s；HTTP %s 提示=%s' % ('消毒清洁' in txt(lst), r.status_code, error_msg(r)))

# ================================================================== T4 商品资料
print('\n===== T4 商品资料管理 =====')
r = post(s_admin, '/products/save', {
    'productId': '', 'productCode': 'P014', 'productName': '洗手液', 'categoryId': '1',
    'specification': '500ml/瓶', 'unit': '瓶', 'unitPrice': '12.50', 'safetyStock': '10',
    'productStatus': '1', 'stockQuantity': '999'})
row = sql("SELECT product_id, stock_quantity, unit_price, safety_stock, product_status FROM product WHERE product_code='P014'")
row = row[0] if row else None
pid14 = int(row[0]) if row else -1
T('T4-01', 'T4 商品资料', '新增商品 P014 洗手液，初始库存强制为 0.00（忽略页面传入的 stockQuantity）',
  '提示创建成功；数据库 stock_quantity=0.00，unit_price=12.50，safety_stock=10.00，status=1',
  '商品【洗手液】创建成功' in txt(r) and row and row[1] == '0.00' and row[2] == '12.50'
  and row[3] == '10.00' and row[4] == '1',
  '提示=%s；数据库=%s' % (success_msg(r), row))

r = post(s_admin, '/products/save', {
    'productId': '', 'productCode': 'P014', 'productName': '重复编码', 'categoryId': '1',
    'unit': '瓶', 'unitPrice': '1', 'safetyStock': '1', 'productStatus': '1'})
cnt = scalar("SELECT COUNT(*) FROM product WHERE product_code='P014'")
T('T4-02', 'T4 商品资料', '商品编码重复被拒绝',
  '提示“商品编码【P014】已存在”；库中仅 1 条',
  '商品编码【P014】已存在' in txt(r) and cnt == '1', '提示=%s；条数=%s' % (error_msg(r), cnt))

prod_cases = [
    ('T4-03', 'P 014!', '合法名称', '1', '瓶', '10', '1', '1', '商品编码只能包含字母、数字、短横线和下划线', '商品编码含空格和特殊字符'),
    ('T4-04', 'P901', '   ', '1', '瓶', '10', '1', '1', '商品名称不能为空', '商品名称为空白'),
    ('T4-05', 'P902', '负单价商品', '1', '瓶', '-1', '1', '1', '参考单价不能小于 0', '参考单价为负数'),
    ('T4-06', 'P903', '三位小数安全库存', '1', '瓶', '10', '1.234', '1', '安全库存最多保留两位小数', '安全库存三位小数'),
    ('T4-07', 'P904', '分类不存在商品', '999', '瓶', '10', '1', '1', '所选商品分类不存在', '分类编号不存在'),
]
for cid_, code, name, cat, unit, price, safety, status, expect, desc in prod_cases:
    r = post(s_admin, '/products/save', {
        'productId': '', 'productCode': code, 'productName': name, 'categoryId': cat,
        'specification': '', 'unit': unit, 'unitPrice': price, 'safetyStock': safety, 'productStatus': status})
    cnt = scalar("SELECT COUNT(*) FROM product WHERE product_code='%s'" % code)
    T(cid_, 'T4 商品资料', '商品资料校验：' + desc,
      '提示“%s”，未入库' % expect,
      expect in txt(r) and cnt == '0', '提示=%s；入库=%s' % (error_msg(r), cnt))

# T4-08 编辑商品：篡改 stockQuantity 不生效
r = post(s_admin, '/products/save', {
    'productId': str(pid14), 'productCode': 'P014', 'productName': '抑菌洗手液', 'categoryId': '1',
    'specification': '500ml/瓶', 'unit': '瓶', 'unitPrice': '13.80', 'safetyStock': '12.00',
    'productStatus': '1', 'stockQuantity': '500'})
row = sql("SELECT product_name, unit_price, safety_stock, stock_quantity FROM product WHERE product_id=%d" % pid14)[0]
T('T4-08', 'T4 商品资料', '编辑商品资料后属性更新，但库存字段不可通过该接口修改',
  '提示“商品资料已更新”；name=抑菌洗手液，price=13.80，safety=12.00，stock 仍为 0.00',
  '商品资料已更新' in txt(r) and row == ['抑菌洗手液', '13.80', '12.00', '0.00'],
  '提示=%s；数据库=%s' % (success_msg(r), row))

# T4-09 删除有业务记录/库存的商品
r = post(s_admin, '/products/1/delete', {})
exists = scalar("SELECT COUNT(*) FROM product WHERE product_id=1")
T('T4-09', 'T4 商品资料', '删除已有入库/出库记录的商品被拒绝',
  '提示“商品【洗衣液】已有入库或出库业务记录，不能删除；如不再使用请改为停用”；商品仍存在',
  '商品【洗衣液】已有入库或出库业务记录，不能删除；如不再使用请改为停用' in txt(r) and exists == '1',
  '提示=%s；存在=%s' % (flash_error(r), exists))

# T4-10 删除无业务、库存为 0 的新商品
r = post(s_admin, '/products/%d/delete' % pid14, {})
exists = scalar("SELECT COUNT(*) FROM product WHERE product_id=%d" % pid14)
T('T4-10', 'T4 商品资料', '删除无业务记录且库存为 0 的商品成功',
  '提示“商品已删除”；数据库记录已删除',
  '商品已删除' in txt(r) and exists == '0', '提示=%s；剩余=%s' % (success_msg(r), exists))

# T4-11 新增停用商品 P015
r = post(s_admin, '/products/save', {
    'productId': '', 'productCode': 'P015', 'productName': '备用商品', 'categoryId': '4',
    'specification': '50个/包', 'unit': '包', 'unitPrice': '2.00', 'safetyStock': '10', 'productStatus': '0'})
row = sql("SELECT product_id, stock_quantity, product_status FROM product WHERE product_code='P015'")
row = row[0] if row else None
pid15 = int(row[0]) if row else -1
T('T4-11', 'T4 商品资料', '新增停用状态商品 P015 备用商品',
  '创建成功；数据库 product_status=0，stock_quantity=0.00',
  '商品【备用商品】创建成功' in txt(r) and row and row[1] == '0.00' and row[2] == '0',
  '提示=%s；数据库=%s' % (success_msg(r), row))

# T4-12 停用商品不出现在入库下拉
form = get(s_admin, '/inbound/new')
flt = get(s_admin, '/products?status=0')
T('T4-12', 'T4 商品资料', '停用商品不出现在入库单商品下拉中，可按状态筛选',
  '入库表单不含 P015/备用商品；/products?status=0 仅显示 P015 不含 P001',
  'P015' not in txt(form) and '备用商品' not in txt(form)
  and 'P015' in txt(flt) and 'P001' not in txt(flt),
  '入库表单含P015=%s；停用筛选含P015=%s、含P001=%s' % ('P015' in txt(form), 'P015' in txt(flt), 'P001' in txt(flt)))

# T4-13 商品查询
r1 = get(s_admin, '/products?keyword=洗衣')
r2 = get(s_admin, '/products?categoryId=1')
r3 = get(s_admin, '/products?keyword=不存在的商品')
T('T4-13', 'T4 商品资料', '商品列表按关键词、分类筛选',
  'keyword=洗衣 仅含 P001 不含 P002；categoryId=1 含 P003 不含 P005；无结果时显示空状态',
  'P001' in txt(r1) and 'P002' not in txt(r1)
  and 'P003' in txt(r2) and 'P005' not in txt(r2) and '没有符合条件的商品' in txt(r3),
  '关键词查询 P001=%s P002=%s；分类查询 P003=%s P005=%s；空状态=%s'
  % ('P001' in txt(r1), 'P002' in txt(r1), 'P003' in txt(r2), 'P005' in txt(r2), '没有符合条件的商品' in txt(r3)))

# T4-14 不存在商品
r = get(s_admin, '/products/9999/edit')
T('T4-14', 'T4 商品资料', '访问不存在商品返回 404',
  'HTTP 404，页面显示“商品不存在（编号 9999）”',
  r.status_code == 404 and '商品不存在（编号 9999）' in txt(r), 'HTTP %s 提示=%s' % (r.status_code, error_msg(r)))

# T4-15 编辑页不提供库存输入
r = get(s_admin, '/products/1/edit')
T('T4-15', 'T4 商品资料', '商品编辑页只读展示当前库存，不提供库存输入框',
  '页面无 name="stockQuantity" 输入框，显示“当前库存”提示条',
  'name="stockQuantity"' not in txt(r) and '当前库存' in txt(r),
  '存在库存输入框=%s；含当前库存提示=%s' % ('name="stockQuantity"' in txt(r), '当前库存' in txt(r)))

# 保存前置数据供后续使用
ID = {}
for code in ('P001', 'P002', 'P003', 'P005', 'P006', 'P007', 'P010', 'P012', 'P013', 'P015'):
    ID[code] = int(scalar("SELECT product_id FROM product WHERE product_code='%s'" % code))

# ================================================================== T5 入库业务
print('\n===== T5 入库业务 =====')
inbound_before = int(scalar("SELECT COUNT(*) FROM inbound_order"))
r = post(s_admin, '/inbound', {
    'inboundTime': '2026-12-25T10:00', 'inboundRemark': '补货验收',
    'details[0].productId': str(ID['P005']), 'details[0].quantity': '10', 'details[0].unitPrice': '6.50'})
row = sql("SELECT inbound_id, inbound_no, inbound_user_id, inbound_remark FROM inbound_order WHERE inbound_no='IN20261225001'")
row = row[0] if row else None
iid1 = int(row[0]) if row else -1
det = sql("SELECT inbound_quantity, unit_price FROM inbound_order_detail WHERE inbound_id=%d" % iid1)
stock5 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P005'])
T('T5-01', 'T5 入库业务', '新增单行入库单：主表、明细写入且库存增加（同一事务）',
  '跳转 /inbound/3（种子数据占 1、2 号）并提示“入库登记成功，入库单号 IN20261225001…”；明细 10.00/6.50；牙刷库存 38.00→48.00',
  r.url.endswith('/inbound/%d' % iid1) and '入库登记成功，入库单号 IN20261225001' in txt(r)
  and row and row[2] == '1' and row[3] == '补货验收' and det == [['10.00', '6.50']] and stock5 == '48.00'
  and '¥65.00' in txt(r),
  'URL=%s；提示=%s；明细=%s；库存=%s' % (r.url.replace(BASE, ''), success_msg(r), det, stock5))

# T5-02 操作员多行入库（同商品重复行 + 空行 + 空单价）
r = post(s_op, '/inbound', {
    'inboundTime': '2026-12-25T10:30', 'inboundRemark': '',
    'details[0].productId': str(ID['P001']), 'details[0].quantity': '5', 'details[0].unitPrice': '18.50',
    'details[1].productId': str(ID['P001']), 'details[1].quantity': '3', 'details[1].unitPrice': '',
    'details[2].productId': str(ID['P006']), 'details[2].quantity': '2', 'details[2].unitPrice': '22.00',
    'details[3].productId': '', 'details[3].quantity': '', 'details[3].unitPrice': ''})
row = sql("SELECT inbound_id, inbound_user_id, inbound_remark FROM inbound_order WHERE inbound_no='IN20261225002'")
row = row[0] if row else None
iid2 = int(row[0]) if row else -1
dets = sql("SELECT product_id, inbound_quantity, unit_price FROM inbound_order_detail WHERE inbound_id=%d ORDER BY inbound_detail_id" % iid2)
s1, s6 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P001']), scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P006'])
T('T5-02', 'T5 入库业务', '操作员多行入库：同一商品拆两行、空单价、忽略整行空白，经办人取登录用户',
  '生成 IN20261225002，经办人=2，备注=NULL；3 条明细（第二行 unit_price=NULL）；P001 15→23，P006 15→17',
  '入库登记成功，入库单号 IN20261225002' in txt(r) and row and row[1] == '2' and row[2] == 'NULL'
  and dets == [[str(ID['P001']), '5.00', '18.50'], [str(ID['P001']), '3.00', 'NULL'], [str(ID['P006']), '2.00', '22.00']]
  and s1 == '23.00' and s6 == '17.00',
  '提示=%s；主表=%s；明细=%s；P001=%s P006=%s' % (success_msg(r), row, dets, s1, s6))

# 入库后预警自动移除
warn = get(s_admin, '/inventory/warnings')
warn_codes = re.findall(r'<td class="mono">(P\d+)</td>', txt(warn))
expect_warn = [x[0] for x in sql("SELECT product_code FROM product WHERE product_status=1 AND stock_quantity <= safety_stock ORDER BY (safety_stock - stock_quantity) DESC, product_code ASC")]
T('T5-03', 'T4/T5 入库与预警', '入库补货后低于安全库存的商品自动移出预警',
  'P001(23>20)、P006(17>15) 不再出现在预警列表；预警页与 SQL 实时结果（7 条）一致，导航角标同步',
  'P001' not in warn_codes and 'P006' not in warn_codes and warn_codes == expect_warn
  and len(expect_warn) == 7 and badge_count(warn) == 7,
  '预警列表=%s；SQL=%s；角标=%s' % (warn_codes, expect_warn, badge_count(warn)))

inbound_fail_cases = [
    ('T5-04', 'inboundQtyZero', '入库数量为 0', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '0'}, '第 1 行入库数量必须大于 0'),
    ('T5-05', 'inboundQtyScale', '入库数量三位小数', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1.234'}, '第 1 行入库数量最多保留两位小数'),
    ('T5-06', 'inboundNoProduct', '入库明细未选择商品', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': '', 'details[0].quantity': '5', 'details[0].unitPrice': ''}, '第 1 行：请选择入库商品'),
    ('T5-07', 'inboundNoQty', '入库明细选择商品但数量为空', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '', 'details[0].unitPrice': ''}, '第 1 行：请输入入库数量'),
    ('T5-08', 'inboundAllEmpty', '入库明细全部为空行', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': '', 'details[0].quantity': '', 'details[0].unitPrice': ''}, '请至少添加一条入库商品明细'),
    ('T5-09', 'inboundDisabled', '向停用商品入库', {'inboundTime': '2026-12-25T10:40', 'details[0].productId': str(ID['P015']), 'details[0].quantity': '1'}, '第 1 行：商品【备用商品】已停用，不能入库'),
    ('T5-10', 'inboundBadTime', '入库时间格式非法', {'inboundTime': 'not-a-date', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1'}, '输入格式不正确，请检查入库时间和明细数量后重试'),
]
for cid_, key, desc, data, expect in inbound_fail_cases:
    before = int(scalar("SELECT COUNT(*) FROM inbound_order"))
    r = post(s_admin, '/inbound', data)
    after = int(scalar("SELECT COUNT(*) FROM inbound_order"))
    T(cid_, 'T5 入库业务', '入库校验失败回滚：' + desc,
      '表单页提示“%s”；未新增入库单/明细，库存不变' % expect,
      expect in txt(r) and before == after, '提示=%s；单据数 %d→%d' % (error_msg(r), before, after))

# T5-11 入库时间缺失（允许绑定错误或业务提示两种合理实现）
before = int(scalar("SELECT COUNT(*) FROM inbound_order"))
r = post(s_admin, '/inbound', {'inboundTime': '', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1'})
after = int(scalar("SELECT COUNT(*) FROM inbound_order"))
msg = error_msg(r)
T('T5-11', 'T5 入库业务', '入库时间为空被拒绝',
  '提示“请选择入库时间”（或格式错误提示）；未新增入库单',
  ('请选择入库时间' in msg or '输入格式不正确，请检查入库时间' in msg) and before == after,
  '提示=%s；单据数 %d→%d' % (msg, before, after))

# T5-12 备注超长
before = int(scalar("SELECT COUNT(*) FROM inbound_order"))
r = post(s_admin, '/inbound', {'inboundTime': '2026-12-25T10:50', 'inboundRemark': '备' * 256,
                               'details[0].productId': str(ID['P001']), 'details[0].quantity': '1'})
after = int(scalar("SELECT COUNT(*) FROM inbound_order"))
T('T5-12', 'T5 入库业务', '入库备注超过 255 字符被拒绝',
  '提示“入库备注长度不能超过 255 个字符”；未新增入库单',
  '入库备注长度不能超过 255 个字符' in txt(r) and before == after,
  '提示=%s；单据数 %d→%d' % (error_msg(r), before, after))

# T5-13 入库单列表查询
r1 = get(s_admin, '/inbound?no=IN20261225')
r2 = get(s_admin, '/inbound?from=2026-12-25&to=2026-12-25')
r3 = get(s_admin, '/inbound?from=2026-12-01&to=2026-12-01')
r4 = get(s_admin, '/inbound?from=2026-12-26&to=2026-12-25')
T('T5-13', 'T5 入库业务', '入库单列表按单号前缀、日期范围查询，日期倒置给出提示',
  '前缀/当日查询含 IN20261225001、002 不含 IN20261201001；12-01 仅含 IN20261201001；倒置时提示“开始日期不能晚于结束日期”并显示空列表',
  'IN20261225001' in txt(r1) and 'IN20261225002' in txt(r1) and 'IN20261201001' not in txt(r1)
  and 'IN20261225001' in txt(r2) and 'IN20261201001' in txt(r3) and 'IN20261205001' not in txt(r3)
  and '开始日期不能晚于结束日期' in txt(r4) and '没有符合条件的入库单' in txt(r4),
  '前缀查询=%s；单日查询=%s；倒置提示=%s' % ('IN20261225002' in txt(r1), 'IN20261225001' in txt(r2), error_msg(r4)))

# T5-14 不存在的入库单
r = get(s_admin, '/inbound/9999')
T('T5-14', 'T5 入库业务', '访问不存在入库单返回 404',
  'HTTP 404，页面显示“入库单不存在（编号 9999）”',
  r.status_code == 404 and '入库单不存在（编号 9999）' in txt(r), 'HTTP %s 提示=%s' % (r.status_code, error_msg(r)))

# T5-15 第三张入库单：空备注存 NULL、自动流水号 003
r = post(s_admin, '/inbound', {
    'inboundTime': '2026-12-25T11:00', 'inboundRemark': '',
    'details[0].productId': str(ID['P010']), 'details[0].quantity': '30', 'details[0].unitPrice': '8.00'})
row = sql("SELECT inbound_id, inbound_remark FROM inbound_order WHERE inbound_no='IN20261225003'")
row = row[0] if row else None
s10 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P010'])
T('T5-15', 'T5 入库业务', '同日第三张入库单流水号自动递增为 003，空备注写入 NULL',
  '生成 IN20261225003；inbound_remark=NULL；P010 库存 20→50，明细参考金额 ¥240.00',
  '入库登记成功，入库单号 IN20261225003' in txt(r) and row and row[1] == 'NULL'
  and s10 == '50.00' and '¥240.00' in txt(r),
  '提示=%s；备注=%s；P010库存=%s' % (success_msg(r), row[1] if row else '无', s10))

warn = get(s_admin, '/inventory/warnings')
expect_warn = [x[0] for x in sql("SELECT product_code FROM product WHERE product_status=1 AND stock_quantity <= safety_stock ORDER BY (safety_stock - stock_quantity) DESC, product_code ASC")]
warn_codes = re.findall(r'<td class="mono">(P\d+)</td>', txt(warn))
T('T5-16', 'T4/T5 入库与预警', '继续入库后 P010(50>25) 自动移出预警',
  '预警列表与 SQL 一致（6 条），不含 P010，角标=6',
  'P010' not in warn_codes and warn_codes == expect_warn and len(expect_warn) == 6 and badge_count(warn) == 6,
  '预警=%s；角标=%s' % (warn_codes, badge_count(warn)))

# ================================================================== T6 出库业务
print('\n===== T6 出库业务 =====')
r = post(s_op, '/outbound', {
    'outboundTime': '2026-12-25T11:30', 'outboundRemark': '部门领用',
    'details[0].productId': str(ID['P001']), 'details[0].quantity': '7.50'})
row = sql("SELECT outbound_id, outbound_user_id, outbound_remark FROM outbound_order WHERE outbound_no='OUT20261225001'")
row = row[0] if row else None
oid1 = int(row[0]) if row else -1
det = sql("SELECT outbound_quantity FROM outbound_order_detail WHERE outbound_id=%d" % oid1)
s1 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P001'])
T('T6-01', 'T6 出库业务', '操作员新增出库单：库存原子扣减并写入单据与明细',
  '跳转 /outbound/{id}，提示“出库登记成功，出库单号 OUT20261225001…”；P001 库存 23.00→15.50，明细 7.50，经办人=2',
  r.url.endswith('/outbound/%d' % oid1) and '出库登记成功，出库单号 OUT20261225001' in txt(r)
  and row and row[1] == '2' and row[2] == '部门领用' and det == [['7.50']] and s1 == '15.50',
  'URL=%s；提示=%s；明细=%s；库存=%s' % (r.url.replace(BASE, ''), success_msg(r), det, s1))

# T6-02 多行出库（同一商品重复行）
r = post(s_admin, '/outbound', {
    'outboundTime': '2026-12-25T12:00', 'outboundRemark': '日常领用',
    'details[0].productId': str(ID['P002']), 'details[0].quantity': '5',
    'details[1].productId': str(ID['P003']), 'details[1].quantity': '2',
    'details[2].productId': str(ID['P002']), 'details[2].quantity': '1'})
row = sql("SELECT outbound_id FROM outbound_order WHERE outbound_no='OUT20261225002'")
oid2 = int(row[0][0]) if row else -1
dets = sql("SELECT product_id, outbound_quantity FROM outbound_order_detail WHERE outbound_id=%d ORDER BY outbound_detail_id" % oid2)
s2, s3 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P002']), scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P003'])
T('T6-02', 'T6 出库业务', '多行出库：同一商品拆两行按行累计扣减',
  '生成 OUT20261225002，3 条明细；P002 20→14.00（5+1），P003 15→13.00',
  '出库登记成功，出库单号 OUT20261225002' in txt(r) and len(dets) == 3 and s2 == '14.00' and s3 == '13.00'
  and dets[0] == [str(ID['P002']), '5.00'] and dets[1] == [str(ID['P003']), '2.00'] and dets[2] == [str(ID['P002']), '1.00'],
  '提示=%s；明细=%s；P002=%s P003=%s' % (success_msg(r), dets, s2, s3))

# T6-03 单行库存不足
before_orders = int(scalar("SELECT COUNT(*) FROM outbound_order"))
before_details = int(scalar("SELECT COUNT(*) FROM outbound_order_detail"))
r = post(s_admin, '/outbound', {'outboundTime': '2026-12-25T12:10', 'details[0].productId': str(ID['P012']), 'details[0].quantity': '7.01'})
after_orders = int(scalar("SELECT COUNT(*) FROM outbound_order"))
after_details = int(scalar("SELECT COUNT(*) FROM outbound_order_detail"))
s12 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P012'])
T('T6-03', 'T6 出库业务', '出库数量超过库存被拒绝（库存不足回滚）',
  '表单提示“第 1 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 7.01 卷”；不生成单据/明细，库存仍 7.00',
  '第 1 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 7.01 卷' in txt(r)
  and before_orders == after_orders and before_details == after_details and s12 == '7.00',
  '提示=%s；单据 %d→%d；明细 %d→%d；库存=%s' % (error_msg(r), before_orders, after_orders, before_details, after_details, s12))

# T6-04 边界值：出库数量等于全部库存
r = post(s_admin, '/outbound', {'outboundTime': '2026-12-25T12:30', 'outboundRemark': '清零测试',
                                'details[0].productId': str(ID['P013']), 'details[0].quantity': '8.00'})
row = sql("SELECT outbound_id FROM outbound_order WHERE outbound_no='OUT20261225003'")
oid3 = int(row[0][0]) if row else -1
s13 = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P013'])
T('T6-04', 'T6 出库业务', '出库数量等于当前库存时允许（库存扣减为 0，不出现负库存）',
  '生成 OUT20261225003；P013 一次性手套库存 8.00→0.00',
  '出库登记成功，出库单号 OUT20261225003' in txt(r) and s13 == '0.00',
  '提示=%s；库存=%s' % (success_msg(r), s13))

# T6-05 多行中部分库存不足 → 整单回滚（第一行已扣减也恢复）
before_orders = int(scalar("SELECT COUNT(*) FROM outbound_order"))
r = post(s_admin, '/outbound', {
    'outboundTime': '2026-12-25T12:40', 'outboundRemark': '回滚测试',
    'details[0].productId': str(ID['P002']), 'details[0].quantity': '5',
    'details[1].productId': str(ID['P012']), 'details[1].quantity': '100'})
after_orders = int(scalar("SELECT COUNT(*) FROM outbound_order"))
s2b, s12b = scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P002']), scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % ID['P012'])
T('T6-05', 'T6 出库业务', '多行出库第 2 行库存不足：第 1 行已扣减的库存随事务回滚恢复，整单不生成',
  '提示“第 2 行：商品【保鲜膜】库存不足…”；P002 仍为 14.00、P012 仍为 7.00；出库单数不变',
  '第 2 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 100.00 卷' in txt(r)
  and before_orders == after_orders and s2b == '14.00' and s12b == '7.00',
  '提示=%s；单据 %d→%d；P002=%s P012=%s' % (error_msg(r), before_orders, after_orders, s2b, s12b))

outbound_fail_cases = [
    ('T6-06', 'outboundDisabled', '向停用商品出库', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': str(ID['P015']), 'details[0].quantity': '1'}, '第 1 行：商品【备用商品】已停用，不能出库'),
    ('T6-07', 'outboundQtyZero', '出库数量为 0', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '0'}, '第 1 行出库数量必须大于 0'),
    ('T6-08', 'outboundQtyScale', '出库数量三位小数', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1.234'}, '第 1 行出库数量最多保留两位小数'),
    ('T6-09', 'outboundNoProduct', '出库明细未选择商品', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': '', 'details[0].quantity': '1'}, '第 1 行：请选择出库商品'),
    ('T6-10', 'outboundNoQty', '出库明细选择商品但数量为空', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': str(ID['P001']), 'details[0].quantity': ''}, '第 1 行：请输入出库数量'),
    ('T6-11', 'outboundAllEmpty', '出库明细全部为空行', {'outboundTime': '2026-12-25T12:50', 'details[0].productId': '', 'details[0].quantity': ''}, '请至少添加一条出库商品明细'),
    ('T6-12', 'outboundBadTime', '出库时间格式非法', {'outboundTime': 'not-a-date', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1'}, '输入格式不正确，请检查出库时间和明细数量后重试'),
]
for cid_, key, desc, data, expect in outbound_fail_cases:
    before = int(scalar("SELECT COUNT(*) FROM outbound_order"))
    r = post(s_admin, '/outbound', data)
    after = int(scalar("SELECT COUNT(*) FROM outbound_order"))
    T(cid_, 'T6 出库业务', '出库校验失败：' + desc,
      '表单页提示“%s”；不新增出库单，库存不变' % expect,
      expect in txt(r) and before == after, '提示=%s；单据数 %d→%d' % (error_msg(r), before, after))

# T6-13 出库时间为空
before = int(scalar("SELECT COUNT(*) FROM outbound_order"))
r = post(s_admin, '/outbound', {'outboundTime': '', 'details[0].productId': str(ID['P001']), 'details[0].quantity': '1'})
after = int(scalar("SELECT COUNT(*) FROM outbound_order"))
msg = error_msg(r)
T('T6-13', 'T6 出库业务', '出库时间为空被拒绝',
  '提示“请选择出库时间”（或格式错误提示）；未新增出库单',
  ('请选择出库时间' in msg or '输入格式不正确，请检查出库时间' in msg) and before == after,
  '提示=%s；单据数 %d→%d' % (msg, before, after))

# T6-14 出库单列表查询
r1 = get(s_admin, '/outbound?no=OUT20261225')
r2 = get(s_admin, '/outbound?from=2026-12-10&to=2026-12-10')
r3 = get(s_admin, '/outbound?from=2026-12-26&to=2026-12-25')
T('T6-14', 'T6 出库业务', '出库单列表按单号前缀、日期范围查询，日期倒置给出提示',
  '前缀/当日查询含 OUT20261225001~003 不含 OUT20261210001；12-10 仅含 OUT20261210001；倒置时提示“开始日期不能晚于结束日期”并显示空列表',
  'OUT20261225001' in txt(r1) and 'OUT20261225003' in txt(r1) and 'OUT20261210001' not in txt(r1)
  and 'OUT20261210001' in txt(r2) and 'OUT20261215001' not in txt(r2)
  and '开始日期不能晚于结束日期' in txt(r3) and '没有符合条件的出库单' in txt(r3),
  '前缀查询=%s；单日查询=%s；倒置提示=%s' % ('OUT20261225003' in txt(r1), 'OUT20261210001' in txt(r2), error_msg(r3)))

r = get(s_admin, '/outbound/9999')
T('T6-15', 'T6 出库业务', '访问不存在出库单返回 404',
  'HTTP 404，页面显示“出库单不存在（编号 9999）”',
  r.status_code == 404 and '出库单不存在（编号 9999）' in txt(r), 'HTTP %s 提示=%s' % (r.status_code, error_msg(r)))

# T6-16 并发出库（条件原子更新防止超卖）
def concurrent_outbound(pid, qty, out_time, sessions):
    barrier = threading.Barrier(2)
    def worker(sess):
        try:
            barrier.wait(timeout=5)
        except Exception:
            pass
        resp = sess.post(BASE + '/outbound', data={
            'outboundTime': out_time, 'outboundRemark': '并发扣减测试',
            'details[0].productId': str(pid), 'details[0].quantity': str(qty)},
            allow_redirects=True, timeout=30)
        resp.encoding = 'utf-8'
        return resp
    with ThreadPoolExecutor(max_workers=2) as ex:
        f1 = ex.submit(worker, sessions[0])
        f2 = ex.submit(worker, sessions[1])
        return [f1.result(), f2.result()]


for cid_, code, out_time in [('T6-16', 'P007', '2026-12-25T13:00'), ('T6-17', 'P010', '2026-12-25T13:10')]:
    pid = ID[code]
    stock_before = Decimal(scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % pid))
    qty = Decimal('20') if code == 'P007' else Decimal('30')
    order_cnt_before = int(scalar("SELECT COUNT(*) FROM outbound_order"))
    detail_cnt_before = int(scalar("SELECT COUNT(*) FROM outbound_order_detail"))
    r1, r2 = concurrent_outbound(pid, qty, out_time, [s_admin, s_op])
    rs = [r1, r2]
    ok_list = [x for x in rs if '/outbound/' in x.url and 'outbound/' in urlparse(x.url).path and '出库登记成功' in txt(x)]
    fail_list = [x for x in rs if '库存不足' in txt(x)]
    stock_after = Decimal(scalar("SELECT stock_quantity FROM product WHERE product_id=%d" % pid))
    order_cnt_after = int(scalar("SELECT COUNT(*) FROM outbound_order"))
    detail_cnt_after = int(scalar("SELECT COUNT(*) FROM outbound_order_detail"))
    T(cid_, 'T6 出库业务', '并发出库竞争：%s 库存 %s，两个请求同时各出库 %s（条件原子更新）' % (code, fmt(stock_before), fmt(qty)),
      '恰好 1 个成功、1 个提示“库存不足”；最终库存=%s；出库单 +1、明细 +1' % fmt(stock_before - qty),
      len(ok_list) == 1 and len(fail_list) == 1 and stock_after == stock_before - qty
      and order_cnt_after == order_cnt_before + 1 and detail_cnt_after == detail_cnt_before + 1,
      '成功=%d 库存不足=%d；库存 %s→%s；单据 %d→%d；失败提示=%s'
      % (len(ok_list), len(fail_list), fmt(stock_before), fmt(stock_after), order_cnt_before, order_cnt_after,
         error_msg(fail_list[0]) if fail_list else '无'))

# 出库后预警动态变化
warn = get(s_admin, '/inventory/warnings')
warn_codes = re.findall(r'<td class="mono">(P\d+)</td>', txt(warn))
wrows = warning_rows(warn)
expect_warn = [x[0] for x in sql("SELECT product_code FROM product WHERE product_status=1 AND stock_quantity <= safety_stock ORDER BY (safety_stock - stock_quantity) DESC, product_code ASC")]
T('T6-18', 'T4/T6 出库与预警', '出库扣减后低库存预警实时更新：P013 库存清零缺口 8.00 排第一',
  '预警总数=SQL 结果=10 且不含停用商品 P015；P013 缺口最大排第一（缺口 8.00）；包含出库后新进入预警的 P001、P002、P007、P010',
  warn_codes == expect_warn and len(expect_warn) == 10 and 'P015' not in warn_codes
  and warn_codes[0] == 'P013' and len(wrows) == 10 and wrows[0][1] == 'P013' and wrows[0][8] == '8.00'
  and all(x in warn_codes for x in ('P001', 'P002', 'P007', 'P010'))
  and badge_count(warn) == 10,
  '预警=%s；首行=%s；角标=%s' % (warn_codes, wrows[0] if wrows else None, badge_count(warn)))

# ================================================================== T7 库存查询与预警
print('\n===== T7 库存查询与预警 =====')
r = get(s_admin, '/inventory')
codes_on_page = re.findall(r'<td class="mono">(P\d+)</td>', txt(r))
expected_codes = [x[0] for x in sql("SELECT product_code FROM product ORDER BY product_code")]
T('T7-01', 'T7 库存查询', '库存查询默认按商品编码列出全部 14 种商品（含 1 种停用），导航角标=10',
  '页面商品编码顺序与 SQL 一致（14 种），角标显示 10',
  codes_on_page == expected_codes and len(expected_codes) == 14 and badge_count(r) == 10,
  '页面=%s' % codes_on_page)

r = get(s_admin, '/inventory?keyword=抽纸')
r2 = get(s_admin, '/inventory?keyword=P01')
T('T7-02', 'T7 库存查询', '库存查询按商品名称/编码前缀匹配关键词',
  'keyword=抽纸 仅返回 P008；keyword=P01 返回 P010~P013、P015 共 5 条且不含 P002',
  re.findall(r'<td class="mono">(P\d+)</td>', txt(r)) == ['P008']
  and re.findall(r'<td class="mono">(P\d+)</td>', txt(r2)) == ['P010', 'P011', 'P012', 'P013', 'P015'],
  '抽纸=%s；P01=%s' % (re.findall(r'<td class="mono">(P\d+)</td>', txt(r)), re.findall(r'<td class="mono">(P\d+)</td>', txt(r2))))

r = get(s_admin, '/inventory?categoryId=1')
r2 = get(s_admin, '/inventory?status=0')
T('T7-03', 'T7 库存查询', '库存查询按分类、商品状态筛选',
  'categoryId=1 返回 P001~P003；status=0 仅返回停用商品 P015',
  re.findall(r'<td class="mono">(P\d+)</td>', txt(r)) == ['P001', 'P002', 'P003']
  and re.findall(r'<td class="mono">(P\d+)</td>', txt(r2)) == ['P015'],
  '分类1=%s；停用=%s' % (re.findall(r'<td class="mono">(P\d+)</td>', txt(r)), re.findall(r'<td class="mono">(P\d+)</td>', txt(r2))))

r = get(s_admin, '/inventory?warning=1')
codes_warn = re.findall(r'<td class="mono">(P\d+)</td>', txt(r))
T('T7-04', 'T7 库存查询', '“仅看低库存”筛选等于启用且当前库存 ≤ 安全库存',
  '筛选结果与 SQL 预警商品集合一致（10 条，按编码排序），不含正常商品 P003/P005/P006 与停用商品 P015',
  sorted(codes_warn) == sorted(expect_warn) and len(codes_warn) == 10
  and 'P003' not in codes_warn and 'P005' not in codes_warn and 'P006' not in codes_warn and 'P015' not in codes_warn,
  '筛选结果=%s' % codes_warn)

r1 = get(s_admin, '/inventory?sort=stockAsc')
r2 = get(s_admin, '/inventory?sort=stockDesc')
first_asc = re.findall(r'<td class="mono">(P\d+)</td>', txt(r1))[0]
first_desc = re.findall(r'<td class="mono">(P\d+)</td>', txt(r2))[0]
exp_asc = scalar("SELECT product_code FROM product ORDER BY stock_quantity ASC, product_code ASC LIMIT 1")
exp_desc = scalar("SELECT product_code FROM product ORDER BY stock_quantity DESC, product_code ASC LIMIT 1")
T('T7-05', 'T7 库存查询', '库存查询按库存升序/降序排序（排序键采用白名单映射）',
  'stockAsc 首行=%s，stockDesc 首行=%s；非法排序值 sort=evil 回退默认按编码排序' % (exp_asc, exp_desc),
  first_asc == exp_asc and first_desc == exp_desc
  and get(s_admin, '/inventory?sort=evil').status_code == 200
  and re.findall(r'<td class="mono">(P\d+)</td>', txt(get(s_admin, '/inventory?sort=evil')))[0] == 'P001',
  'asc首行=%s desc首行=%s 期望=%s/%s' % (first_asc, first_desc, exp_asc, exp_desc))

warn = get(s_admin, '/inventory/warnings')
warn_codes = re.findall(r'<td class="mono">(P\d+)</td>', txt(warn))
wrows = warning_rows(warn)
exp_warn_full = [x[0] for x in sql("SELECT product_code FROM product WHERE product_status=1 AND stock_quantity <= safety_stock ORDER BY (safety_stock - stock_quantity) DESC, product_code ASC")]
T('T7-06', 'T7 库存查询', '低库存预警页按缺口从大到小排序，与 SQL 实时结果一致',
  '预警顺序=%s；首行 P013 缺口 8.00；角标=10' % exp_warn_full,
  warn_codes == exp_warn_full and len(wrows) == 10 and wrows[0][1] == 'P013' and wrows[0][8] == '8.00' and badge_count(warn) == 10,
  '顺序=%s；首行=%s；角标=%s' % (warn_codes, wrows[0] if wrows else None, badge_count(warn)))

inv = get(s_admin, '/inventory')
inv_text = main_text(inv)
T('T7-07', 'T7 库存查询', '停用商品不参与预警，库存页显示“停用 · 不参与预警”；P013 显示 0.00 低库存',
  '库存页 P015 行显示“停用 · 不参与预警”，预警页不含 P015；P013 显示“低库存 · 缺口 8.00”且库存 0.00',
  '停用 · 不参与预警' in inv_text and 'P015' not in warn_codes
  and '低库存 · 缺口 8.00' in inv_text and 'P013' in inv_text,
  '含停用提示=%s；预警页含P015=%s' % ('停用 · 不参与预警' in inv_text, 'P015' in warn_codes))

# ================================================================== T8 统计分析
print('\n===== T8 统计分析 =====')

def sql_inbound(start, end):
    row = sql("SELECT COUNT(DISTINCT o.inbound_id), COALESCE(SUM(d.inbound_quantity),0), "
              "COALESCE(SUM(d.inbound_quantity * COALESCE(d.unit_price, p.unit_price)),0) "
              "FROM inbound_order o JOIN inbound_order_detail d ON d.inbound_id=o.inbound_id "
              "JOIN product p ON p.product_id=d.product_id "
              "WHERE o.inbound_time >= '%s 00:00:00' AND o.inbound_time < '%s 00:00:00' + INTERVAL 1 DAY" % (start, end))[0]
    return int(row[0]), Decimal(row[1]), Decimal(row[2])


def sql_outbound(start, end):
    row = sql("SELECT COUNT(DISTINCT o.outbound_id), COALESCE(SUM(d.outbound_quantity),0) "
              "FROM outbound_order o JOIN outbound_order_detail d ON d.outbound_id=o.outbound_id "
              "WHERE o.outbound_time >= '%s 00:00:00' AND o.outbound_time < '%s 00:00:00' + INTERVAL 1 DAY" % (start, end))[0]
    return int(row[0]), Decimal(row[1])


# 页面默认统计卡片解析
r = get(s_admin, '/stats')
html = txt(r)
m_from = re.search(r'id="from"[^>]*value="([^"]*)"', html)
m_to = re.search(r'id="to"[^>]*value="([^"]*)"', html)
today = time.strftime('%Y-%m-%d')
T('T8-01', 'T8 统计分析', '统计页默认时间范围为本月 1 日至今天',
  'from=2026-12-01，to=%s（今天）' % today,
  m_from and m_to and m_from.group(1) == '2026-12-01' and m_to.group(1) == today,
  'from=%s to=%s' % (m_from.group(1) if m_from else None, m_to.group(1) if m_to else None))


def check_summary(resp, start, end, cid_, title, extra_ok=True, extra_note=''):
    cards = stat_cards(resp)
    in_cnt, in_qty, in_amt = sql_inbound(start, end)
    out_cnt, out_qty = sql_outbound(start, end)
    net = in_qty - out_qty
    prod_total = int(scalar("SELECT COUNT(*) FROM product"))
    prod_active = int(scalar("SELECT COUNT(*) FROM product WHERE product_status=1"))
    low = int(scalar("SELECT COUNT(*) FROM product WHERE product_status=1 AND stock_quantity <= safety_stock"))
    try:
        page_in_cnt = num_in(cards['入库单数'][0])
        page_out_cnt = num_in(cards['出库单数'][0])
        page_in_qty = num_in(cards['入库单数'][1])
        page_out_qty = num_in(cards['出库单数'][1])
        page_net = num_in(cards['期间净入库量'][0])
        page_amt = num_in(cards['参考入库金额'][0])
        page_total = num_in(cards['商品总数 实时'][0])
        page_active = num_in(cards['启用商品 实时'][0])
        page_low = num_in(cards['低库存预警 实时'][0])
    except KeyError as e:
        return T(cid_, 'T8 统计分析', title, '页面统计卡片可解析', False, '卡片缺失: %s 现有=%s' % (e, list(cards.keys())))
    ok = (page_in_cnt == str(in_cnt) and page_out_cnt == str(out_cnt)
          and page_in_qty == fmt(in_qty) and page_out_qty == fmt(out_qty)
          and page_net == fmt(net) and page_amt == fmt(in_amt)
          and page_total == str(prod_total) and page_active == str(prod_active) and page_low == str(low)
          and extra_ok)
    actual = ('页面: 入库%s单/%s，出库%s单/%s，净%s，金额¥%s，商品%s/%s，预警%s；SQL: 入库%d单/%s/¥%s，出库%d单/%s，净%s，商品%d/%d，预警%d %s'
              % (page_in_cnt, page_in_qty, page_out_cnt, page_out_qty, page_net, page_amt,
                 page_total, page_active, page_low, in_cnt, fmt(in_qty), fmt(in_amt), out_cnt, fmt(out_qty),
                 fmt(net), prod_total, prod_active, low, extra_note))
    return T(cid_, 'T8 统计分析', title,
             '页面汇总与 SQL 完全一致：入库 %d 单/%s、出库 %d 单/%s、净 %s、参考金额 ¥%s、商品 %d/%d、预警 %d%s'
             % (in_cnt, fmt(in_qty), out_cnt, fmt(out_qty), fmt(net), fmt(in_amt), prod_total, prod_active, low, extra_note),
             ok, actual)


r = get(s_admin, '/stats?from=2026-12-01&to=2026-12-31')
check_summary(r, '2026-12-01', '2026-12-31', 'T8-02', '指定 12 月整月区间：业务量汇总、参考入库金额与实时库存指标与 SQL 一致')

r = get(s_admin, '/stats?from=2026-12-25&to=2026-12-25')
check_summary(r, '2026-12-25', '2026-12-25', 'T8-03', '指定今天单日区间（2026-12-25）：仅统计当日单据，实时指标不变')

r = get(s_admin, '/stats?from=2026-11-01&to=2026-11-30')
check_summary(r, '2026-11-01', '2026-11-30', 'T8-04', '无业务区间（2026-11）：业务量为 0，页面显示“暂无入库数据/暂无出库数据”，实时指标仍展示',
              extra_ok='暂无入库数据' in txt(r) and '暂无出库数据' in txt(r))

r = get(s_admin, '/stats')
default_cards = stat_cards(r)
r = get(s_admin, '/stats?from=2026-12-31&to=2026-12-01')
m_from = re.search(r'id="from"[^>]*value="([^"]*)"', txt(r))
m_to = re.search(r'id="to"[^>]*value="([^"]*)"', txt(r))
T('T8-05', 'T8 统计分析', '开始日期晚于结束日期时给出提示并恢复默认本月区间',
  '页面提示“开始日期不能晚于结束日期，已恢复显示本月数据”，日期输入恢复 2026-12-01~今天，汇总与默认一致',
  '开始日期不能晚于结束日期，已恢复显示本月数据' in txt(r) and m_from and m_to
  and m_from.group(1) == '2026-12-01' and m_to.group(1) == today
  and stat_cards(r) == default_cards,
  '提示=%s；恢复=%s~%s' % ('已恢复' if '已恢复显示本月数据' in txt(r) else '无', m_from.group(1) if m_from else None, m_to.group(1) if m_to else None))

r = get(s_admin, '/stats?from=abc&to=2026-12-25')
T('T8-06', 'T8 统计分析', '统计区间日期格式非法返回 400 错误页',
  'HTTP 400，页面显示“请求参数有误”“请求参数格式不正确，请返回上一页检查后重试。”',
  r.status_code == 400 and '请求参数有误' in txt(r) and '请求参数格式不正确' in txt(r),
  'HTTP %s；%s / %s' % (r.status_code, error_msg(r)[:40], '请求参数格式不正确' in txt(r)))

# T8-07 商品统计明细行
def stats_product_rows(resp):
    html = txt(resp)
    idx = html.find('商品出入库明细统计')
    part = html[idx:] if idx >= 0 else html
    rows = {}
    for tr in re.findall(r'<tr[^>]*>(.*?)</tr>', part, re.S):
        cells = [plain(td) for td in re.findall(r'<td[^>]*>(.*?)</td>', tr, re.S)]
        if len(cells) >= 9 and re.match(r'^P\d+$', cells[0]):
            rows[cells[0]] = cells
    return rows


r = get(s_admin, '/stats?from=2026-12-01&to=2026-12-31')
rows = stats_product_rows(r)
checks = []
for code in ('P001', 'P005', 'P013', 'P010'):
    pid = ID[code]
    q = sql("SELECT COALESCE((SELECT SUM(d.inbound_quantity) FROM inbound_order_detail d JOIN inbound_order o ON d.inbound_id=o.inbound_id "
            "WHERE d.product_id=%d AND o.inbound_time >= '2026-12-01' AND o.inbound_time < '2027-01-01'),0) AS in_qty, "
            "COALESCE((SELECT SUM(d.inbound_quantity * COALESCE(d.unit_price, p2.unit_price)) FROM inbound_order_detail d JOIN inbound_order o ON d.inbound_id=o.inbound_id JOIN product p2 ON p2.product_id=d.product_id "
            "WHERE d.product_id=%d AND o.inbound_time >= '2026-12-01' AND o.inbound_time < '2027-01-01'),0) AS in_amt, "
            "COALESCE((SELECT SUM(d.outbound_quantity) FROM outbound_order_detail d JOIN outbound_order o ON d.outbound_id=o.outbound_id "
            "WHERE d.product_id=%d AND o.outbound_time >= '2026-12-01' AND o.outbound_time < '2027-01-01'),0) AS out_qty, "
            "(SELECT stock_quantity FROM product WHERE product_id=%d) AS stock" % (pid, pid, pid, pid))[0]
    cells = rows.get(code)
    exp = [fmt(q[0]), '¥' + fmt(q[1]), fmt(q[2]), fmt(q[3])]
    got = [cells[4], cells[5], cells[6], cells[7]] if cells else None
    checks.append((code, exp, got, exp == got))
T('T8-07', 'T8 统计分析', '商品出入库明细统计表：各商品期间入库量、参考金额、出库量、当前库存与 SQL 一致',
  'P001/P005/P013/P010 的入库量、参考金额、出库量、当前库存四列均与 SQL 计算一致；表内共 14 种商品',
  len(rows) == 14 and all(c[3] for c in checks),
  '商品行数=%d；核对=%s' % (len(rows), [(c[0], c[3], c[1], c[2]) for c in checks]))

# T8-08 分类汇总表
def stats_category_rows(resp):
    html = txt(resp)
    idx = html.find('分类出入库汇总')
    end = html.find('商品出入库明细统计')
    part = html[idx:end] if idx >= 0 and end > idx else html
    rows = {}
    for tr in re.findall(r'<tr[^>]*>(.*?)</tr>', part, re.S):
        cells = [plain(td) for td in re.findall(r'<td[^>]*>(.*?)</td>', tr, re.S)]
        if len(cells) == 4:
            rows[cells[0]] = cells
    return rows


cat_rows = stats_category_rows(r)
cat_sql = sql("SELECT c.category_name, "
              "COALESCE((SELECT SUM(d.inbound_quantity) FROM inbound_order_detail d JOIN inbound_order io ON d.inbound_id=io.inbound_id JOIN product p ON p.product_id=d.product_id "
              "WHERE p.category_id=c.category_id AND io.inbound_time >= '2026-12-01' AND io.inbound_time < '2027-01-01'),0), "
              "COALESCE((SELECT SUM(d.outbound_quantity) FROM outbound_order_detail d JOIN outbound_order oo ON d.outbound_id=oo.outbound_id JOIN product p ON p.product_id=d.product_id "
              "WHERE p.category_id=c.category_id AND oo.outbound_time >= '2026-12-01' AND oo.outbound_time < '2027-01-01'),0) "
              "FROM product_category c ORDER BY c.category_id")
cat_ok = len(cat_rows) == len(cat_sql)
cat_detail = []
for name, inq, outq in cat_sql:
    exp = [fmt(inq), fmt(outq), fmt(Decimal(inq) - Decimal(outq))]
    got = cat_rows.get(name, [None, None, None, None])[1:]
    cat_ok = cat_ok and exp == got
    cat_detail.append((name, exp, got))
T('T8-08', 'T8 统计分析', '分类出入库汇总表：每个分类的入库量、出库量、净变化量与 SQL 一致',
  '5 个分类的入库量、出库量、净变化量均与 SQL 分组汇总一致（入库与出库分别聚合后再按分类关联）',
  cat_ok, '分类数=%d；核对=%s' % (len(cat_rows), cat_detail))

# T8-09 条形图宽度
in_widths = [int(x) for x in re.findall(r'class="bar-fill inbound" style="width: (\d+)%"', txt(r))]
out_widths = [int(x) for x in re.findall(r'class="bar-fill outbound" style="width: (\d+)%"', txt(r))]
exp_in_bars = int(scalar("SELECT COUNT(DISTINCT d.product_id) FROM inbound_order_detail d JOIN inbound_order o ON d.inbound_id=o.inbound_id "
                         "WHERE o.inbound_time >= '2026-12-01' AND o.inbound_time < '2027-01-01'"))
exp_out_bars = int(scalar("SELECT COUNT(DISTINCT d.product_id) FROM outbound_order_detail d JOIN outbound_order o ON d.outbound_id=o.outbound_id "
                          "WHERE o.outbound_time >= '2026-12-01' AND o.outbound_time < '2027-01-01'"))
T('T8-09', 'T8 统计分析', '入库/出库排行条形图按比例计算条宽：最大项 100%，正数最小 1%',
  '入库条数=%d、出库条数=%d；两图最大项均为 100%%，所有宽度 1%%~100%%；入库图按入库量降序故宽度非递增' % (exp_in_bars, exp_out_bars),
  len(in_widths) == exp_in_bars and len(out_widths) == exp_out_bars and len(in_widths) > 0 and len(out_widths) > 0
  and in_widths[0] == 100 and max(out_widths) == 100 and max(in_widths) == 100
  and all(1 <= w <= 100 for w in in_widths + out_widths)
  and all(in_widths[i] >= in_widths[i + 1] for i in range(len(in_widths) - 1))
  and all(out_widths[i] >= out_widths[i + 1] for i in range(len(out_widths) - 1)),
  '入库宽度=%s；出库宽度=%s；期望条数=%d/%d' % (in_widths, out_widths, exp_in_bars, exp_out_bars))

# T8-10 只有出库的日期（2026-12-10，种子出库单）
r = get(s_admin, '/stats?from=2026-12-10&to=2026-12-10')
ok_extra = '暂无入库数据' in txt(r) and '暂无出库数据' not in txt(r)
check_summary(r, '2026-12-10', '2026-12-10', 'T8-10', '仅出库无入库的日期：入库区显示“暂无入库数据”，出库区正常展示',
              extra_ok=ok_extra, extra_note='；暂无入库数据=True，出库区有数据')

# T8-11 仅入库的日期（2026-12-05，种子入库单）
r = get(s_admin, '/stats?from=2026-12-05&to=2026-12-05')
ok_extra = '暂无出库数据' in txt(r) and '暂无入库数据' not in txt(r)
check_summary(r, '2026-12-05', '2026-12-05', 'T8-11', '仅入库无出库的日期：出库区显示“暂无出库数据”，入库区正常展示',
              extra_ok=ok_extra, extra_note='；暂无出库数据=True，入库区有数据')

# T8-12 全部时间快捷
r = get(s_admin, '/stats?from=2000-01-01&to=2099-12-31')
check_summary(r, '2000-01-01', '2099-12-31', 'T8-12', '“全部时间”快捷区间（2000-01-01~2099-12-31）：累计全部单据与 SQL 一致')

# T8-13 viewer 可访问统计页
r = get(s_vw, '/stats')
T('T8-13', 'T8 统计分析', '查询人员 viewer 可访问统计分析页（只读）',
  'HTTP 200，页面标题“统计分析”，显示统计卡片',
  r.status_code == 200 and '统计分析' in txt(r) and '入库单数' in txt(r),
  'HTTP %s' % r.status_code)

# ================================================================== T9 业务一致性与存储
print('\n===== T9 数据一致性 =====')
mismatch = scalar("""
SELECT COUNT(*) FROM product p
LEFT JOIN (SELECT product_id, SUM(inbound_quantity) q FROM inbound_order_detail GROUP BY product_id) i ON i.product_id=p.product_id
LEFT JOIN (SELECT product_id, SUM(outbound_quantity) q FROM outbound_order_detail GROUP BY product_id) o ON o.product_id=p.product_id
WHERE p.stock_quantity <> COALESCE(i.q,0) - COALESCE(o.q,0)""")
T('T9-01', 'T9 数据一致性', '全部业务操作完成后，每种商品库存 = 入库合计 − 出库合计',
  '对账不一致的商品数 = 0（库存只由入库/出库事务修改）',
  mismatch == '0', '不一致商品数=%s' % mismatch)

neg = scalar("SELECT COUNT(*) FROM product WHERE stock_quantity < 0")
orphan = scalar("SELECT COUNT(*) FROM outbound_order_detail d LEFT JOIN outbound_order o ON d.outbound_id=o.outbound_id WHERE o.outbound_id IS NULL")
hdr_mismatch = scalar("""SELECT COUNT(*) FROM (
  SELECT o.inbound_id, o.inbound_no FROM inbound_order o
  LEFT JOIN (SELECT inbound_id, COUNT(*) c FROM inbound_order_detail GROUP BY inbound_id) d ON d.inbound_id=o.inbound_id
  WHERE COALESCE(d.c,0) = 0) x""")
T('T9-02', 'T9 数据一致性', '数据库完整性抽样：无负库存、无孤立出库明细、无空入库单',
  '负库存商品数=0，孤立出库明细=0，无明细的入库单=0',
  neg == '0' and orphan == '0' and hdr_mismatch == '0',
  '负库存=%s 孤立明细=%s 空入库单=%s' % (neg, orphan, hdr_mismatch))

counts = sql("SELECT (SELECT COUNT(*) FROM sys_user), (SELECT COUNT(*) FROM product_category), (SELECT COUNT(*) FROM product), "
             "(SELECT COUNT(*) FROM inbound_order), (SELECT COUNT(*) FROM inbound_order_detail), "
             "(SELECT COUNT(*) FROM outbound_order), (SELECT COUNT(*) FROM outbound_order_detail)")[0]
T('T9-03', 'T9 数据一致性', '最终数据规模统计（供测试报告使用）',
  '输出当前 7 张表的记录数',
  True, 'sys_user=%s product_category=%s product=%s inbound_order=%s inbound_order_detail=%s outbound_order=%s outbound_order_detail=%s' % tuple(counts))

# ================================================================== 汇总与输出
passed = sum(1 for x in RESULTS if x['passed'])
failed = len(RESULTS) - passed
print('\n总计 %d 项，通过 %d 项，失败 %d 项' % (len(RESULTS), passed, failed))

summary = {
    'runAt': RUN_AT, 'base': BASE, 'total': len(RESULTS), 'passed': passed, 'failed': failed,
    'finalCounts': {
        'sys_user': int(counts[0]), 'product_category': int(counts[1]), 'product': int(counts[2]),
        'inbound_order': int(counts[3]), 'inbound_order_detail': int(counts[4]),
        'outbound_order': int(counts[5]), 'outbound_order_detail': int(counts[6]),
    },
    'results': RESULTS,
}
with open(os.path.join(OUT_DIR, 'functional_results.json'), 'w', encoding='utf-8') as fh:
    json.dump(summary, fh, ensure_ascii=False, indent=2)

with open(os.path.join(OUT_DIR, 'functional_results.md'), 'w', encoding='utf-8') as fh:
    fh.write('# DNIMS Java Web 功能验收结果\n\n')
    fh.write('- 运行时间：%s\n- 被测地址：%s\n- 用例总数：%d，通过：%d，失败：%d\n\n' % (RUN_AT, BASE, len(RESULTS), passed, failed))
    fh.write('| 用例编号 | 模块 | 测试项 | 预期结果 | 实际结果 | 结论 |\n|---|---|---|---|---|---|\n')
    for x in RESULTS:
        fh.write('| %s | %s | %s | %s | %s | %s |\n' % (
            x['id'], x['module'], x['title'].replace('|', '/'),
            x['expected'].replace('|', '/'), x['actual'].replace('|', '/'),
            '通过' if x['passed'] else '**失败**'))

sys.exit(0 if failed == 0 else 1)
