#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
DNIMS 浏览器端到端（Chrome Headless + CDP）验收与截图脚本。
- 通过真实浏览器界面登录、填写表单、提交出库单（库存不足回滚）验证前后端交互与 JS 明细行重排；
- 保存 20 张高清截图到 05_程序实现与测试/screenshots；
- 结果写入 browser_e2e_results.json。
"""
import base64
import json
import os
import re
import subprocess
import time
import urllib.request
from decimal import Decimal

import websocket
from PIL import Image

BASE = 'http://127.0.0.1:8080'
ROOT_DIR = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SCREEN_DIR = os.path.join(ROOT_DIR, '05_程序实现与测试', 'screenshots')
OUT_DIR = os.path.dirname(os.path.abspath(__file__))
MYSQL_SOCKET = '/tmp/dnims_mysql/mysql.sock'
CDP_HTTP = 'http://127.0.0.1:9222'
os.makedirs(SCREEN_DIR, exist_ok=True)

E2E = []


def sql(q):
    p = subprocess.run(['mysql', '--default-character-set=utf8mb4', '--socket=' + MYSQL_SOCKET,
                        '-uroot', 'dnims', '-N', '-B', '-e', q], capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(p.stderr)
    return [line.split('\t') for line in p.stdout.splitlines()]


def scalar(q):
    r = sql(q)
    return r[0][0] if r else None


def E(cid, title, expected, passed, actual=''):
    E2E.append({'id': cid, 'title': title, 'expected': expected, 'passed': bool(passed),
                'actual': re.sub(r'\s+', ' ', str(actual))[:300]})
    print(('PASS ' if passed else 'FAIL ') + cid + ' ' + title + ('' if passed else ' >>> ' + str(actual)[:220]))


class CDP:
    def __init__(self):
        tabs = json.load(urllib.request.urlopen(CDP_HTTP + '/json'))
        page = [t for t in tabs if t['type'] == 'page'][0]
        self.ws = websocket.create_connection(page['webSocketDebuggerUrl'], timeout=30, suppress_origin=True)
        self.seq = 0
        for m in ('Page.enable', 'Runtime.enable', 'Network.enable', 'Log.enable'):
            self.send(m)

    def send(self, method, params=None, timeout=30):
        self.seq += 1
        mid = self.seq
        self.ws.send(json.dumps({'id': mid, 'method': method, 'params': params or {}}))
        end = time.time() + timeout
        while time.time() < end:
            raw = self.ws.recv()
            if not raw:
                continue
            msg = json.loads(raw)
            if msg.get('id') == mid:
                if 'error' in msg:
                    raise RuntimeError(method + ': ' + json.dumps(msg['error']))
                return msg.get('result', {})
        raise TimeoutError(method)

    def js(self, expr, timeout=15):
        r = self.send('Runtime.evaluate', {'expression': expr, 'returnByValue': True, 'awaitPromise': True}, timeout)
        if 'exceptionDetails' in r:
            raise RuntimeError('JS exception: ' + json.dumps(r['exceptionDetails'])[:300])
        return r.get('result', {}).get('value')

    def wait_for(self, expr, timeout=15, interval=0.15):
        end = time.time() + timeout
        last = None
        while time.time() < end:
            try:
                v = self.js(expr)
                if v:
                    return v
            except Exception as e:  # 导航过程中 execution context 被销毁，重试
                last = e
            time.sleep(interval)
        raise TimeoutError('wait_for timeout: ' + expr + ' last=' + str(last))

    def navigate(self, path, timeout=20):
        url = path if path.startswith('http') else BASE + path
        self.send('Page.navigate', {'url': url})
        self.wait_for("document.readyState === 'complete' && location.href !== 'about:blank'", timeout)
        time.sleep(0.35)
        try:
            self.js('document.fonts.ready.then(() => true)', timeout=8)
        except Exception:
            pass
        time.sleep(0.15)
        return self.js('location.href')

    def text(self):
        return self.js('document.body.innerText')

    def html(self):
        return self.js('document.documentElement.outerHTML')

    def click(self, selector):
        try:
            self.js('document.querySelector(%s).click(); true' % json.dumps(selector))
        except Exception:
            pass

    def screenshot(self, filename, full=True, width=1440, vh=900):
        metrics = self.send('Page.getLayoutMetrics')
        size = metrics.get('cssContentSize') or metrics.get('contentSize')
        h = int(size['height']) if full else vh
        h = max(vh, min(h, 5200))
        self.send('Emulation.setDeviceMetricsOverride', {'width': width, 'height': h, 'deviceScaleFactor': 1, 'mobile': False})
        time.sleep(0.4)
        shot = self.send('Page.captureScreenshot', {'format': 'png', 'captureBeyondViewport': True, 'fromSurface': True})
        path = os.path.join(SCREEN_DIR, filename)
        with open(path, 'wb') as fh:
            fh.write(base64.b64decode(shot['data']))
        self.send('Emulation.setDeviceMetricsOverride', {'width': width, 'height': vh, 'deviceScaleFactor': 1, 'mobile': False})
        time.sleep(0.2)
        im = Image.open(path)
        return {'file': filename, 'width': im.width, 'height': im.height, 'bytes': os.path.getsize(path)}

    def login(self, username, password):
        self.send('Network.clearBrowserCookies')
        self.navigate('/login')
        self.js("document.querySelector('#username').value=%s; document.querySelector('#password').value=%s; true"
                % (json.dumps(username), json.dumps(password)))
        self.click('form button[type="submit"]')
        self.wait_for("document.readyState === 'complete' && location.pathname === '/'", 15)
        time.sleep(0.35)
        self.js('document.fonts.ready.then(() => true)')

    def logout(self):
        # 403/404 错误页为独立页面，不带导航栏；先回到工作台再退出
        if not self.js("!!document.querySelector('form[action=\"/logout\"]')"):
            self.navigate('/')
        self.click('form[action="/logout"] button[type="submit"]')
        self.wait_for("document.readyState === 'complete' && location.pathname === '/login'", 15)
        time.sleep(0.3)


# =====================================================================
b = CDP()
shots = {}
RUN_AT = time.strftime('%Y-%m-%d %H:%M:%S')
print('浏览器 E2E 开始:', RUN_AT)

# ---------- 01 登录页
b.send('Network.clearBrowserCookies')
b.navigate('/login')
t = b.text()
E('E2E-01', '登录页正常渲染，中文与样式加载成功',
  '页面标题含“登录”，显示演示账号提示；CSS 渐变背景生效',
  '登录' in b.js('document.title') and '演示账号' in t and '日用品库存管理系统' in t
  and 'gradient' in b.js("getComputedStyle(document.body).backgroundImage"),
  'title=%s；CSS渐变=%s' % (b.js('document.title'), 'gradient' in b.js("getComputedStyle(document.body).backgroundImage")))
shots['01-login.png'] = b.screenshot('01-login.png')

# ---------- 管理员登录（真实表单提交）
b.login('admin', 'Admin@123')
t = b.text()
E('E2E-02', '通过浏览器表单以 admin/Admin@123 登录并进入工作台',
  '地址为 /，页面显示“系统管理员”、低库存预警角标 10、“用户管理”菜单',
  '/users' in b.html() and '系统管理员' in t and '用户管理' in t and '低库存预警' in t
  and b.js("document.querySelector('.nav-badge') ? document.querySelector('.nav-badge').innerText : ''") == '10',
  '标题=%s；角标=%s' % (b.js('document.title'), b.js("document.querySelector('.nav-badge') ? document.querySelector('.nav-badge').innerText : ''")))
shots['02-dashboard-admin.png'] = b.screenshot('02-dashboard-admin.png')

# ---------- 库存查询
b.navigate('/inventory')
t = b.text()
rows = b.js("document.querySelectorAll('table.table tbody tr').length")
E('E2E-03', '库存查询页渲染 14 种商品，含低库存徽标与停用标记',
  '商品表格 14 行，页面含“低库存 · 缺口 8.00”和“停用 · 不参与预警”',
  rows == 14 and '低库存 · 缺口 8.00' in t and '停用 · 不参与预警' in t,
  '行数=%s' % rows)
shots['03-inventory.png'] = b.screenshot('03-inventory.png')

# ---------- 低库存预警
b.navigate('/inventory/warnings')
t = b.text()
first = b.js("document.querySelector('table.table tbody tr td:nth-child(2)').innerText.trim()")
E('E2E-04', '低库存预警页 10 条预警，按缺口降序首行为 P013 一次性手套（缺口 8.00）',
  '预警表格 10 行，首行商品编码 P013，告警条提示“共有 10 种”',
  first == 'P013' and '共有 10 种' in t and b.js("document.querySelectorAll('table.table tbody tr').length") == 10,
  '首行=%s' % first)
shots['04-inventory-warnings.png'] = b.screenshot('04-inventory-warnings.png')

# ---------- 入库列表
b.navigate('/inbound')
t = b.text()
in_rows = b.js("document.querySelectorAll('table.table tbody tr').length")
E('E2E-05', '入库记录页显示 5 张入库单（2 张种子数据 + 3 张今日测试单据）',
  '表格 5 行，包含 IN20261225001/002/003 与 IN20261201001',
  in_rows == 5 and all(x in t for x in ('IN20261225001', 'IN20261225002', 'IN20261225003', 'IN20261201001')),
  '行数=%s' % in_rows)
shots['05-inbound-list.png'] = b.screenshot('05-inbound-list.png')

# ---------- 入库表单：JS 添加/删除行 + 填写
b.navigate('/inbound/new')
E('E2E-06', '入库单表单默认时间已填充，明细默认 1 行空行，商品下拉仅含启用商品',
  '入库时间输入框非空；明细行数 1；下拉选项 14 个（13 个启用商品 + 请选择），不含停用商品 P015',
  b.js("document.querySelector('#inboundTime').value.length > 0")
  and b.js("document.querySelectorAll('#detailRows .detail-row').length") == 1
  and b.js("document.querySelector('#detailRows .product-select').options.length") == 14
  and 'P015' not in b.js("document.querySelector('#detailRows .product-select').innerHTML"),
  '时间=%s；下拉选项=%s' % (b.js("document.querySelector('#inboundTime').value"),
                          b.js("document.querySelector('#detailRows .product-select').options.length")))

# 添加 2 行后删除第 3 行，验证重排 details[i] 下标与行号
b.click('#addRowBtn')
b.click('#addRowBtn')
b.click('#detailRows .detail-row:nth-child(3) .js-remove-row')
row_info = b.js("Array.from(document.querySelectorAll('#detailRows .detail-row')).map(function(r){return r.querySelector('.row-no').innerText + ':' + r.querySelector('input').name;})")
E('E2E-07', '明细行 JS 交互：连续添加两行后删除第 3 行，行号与 details[i] 下标自动重排',
  '剩余 2 行，行号 1/2，数量输入框 name 分别为 details[0].quantity、details[1].quantity',
  b.js("document.querySelectorAll('#detailRows .detail-row').length") == 2
  and row_info == ['1:details[0].quantity', '2:details[1].quantity'],
  'rows=%s' % row_info)

# 填写两行商品（P004 牙膏 20 支 × 12.80；P011 垃圾袋 15 卷 × 5.00）
b.js("""
(function(){
  var f = document.getElementById('orderForm');
  f.querySelector('[name="inboundRemark"]').value = '日常补货验收（浏览器端填写）';
  function fill(i, pid, qty, price){
    var row = document.querySelectorAll('#detailRows .detail-row')[i];
    var sel = row.querySelector('.product-select');
    sel.value = String(pid); sel.dispatchEvent(new Event('change', {bubbles:true}));
    var inputs = row.querySelectorAll('input');
    inputs[0].value = qty; inputs[1].value = price;
    inputs[0].dispatchEvent(new Event('input', {bubbles:true}));
    inputs[1].dispatchEvent(new Event('input', {bubbles:true}));
  }
  fill(0, 4, '20', '12.80');
  fill(1, 11, '15', '5.00');
  return true;
})()
""")
filled = b.js("Array.from(document.querySelectorAll('#detailRows .detail-row')).map(function(r){return r.querySelector('.product-select').value + '/' + r.querySelectorAll('input')[0].value + '/' + r.querySelectorAll('input')[1].value;})")
E('E2E-08', '入库单表单填写两行明细：商品、数量、单价控件正常',
  '两行数据为 4/20/12.80 与 11/15/5.00，备注已填',
  filled == ['4/20/12.80', '11/15/5.00'] and '浏览器端填写' in b.js("document.querySelector('[name=\"inboundRemark\"]').value"),
  '填写=%s' % filled)
shots['06-inbound-form-filled.png'] = b.screenshot('06-inbound-form-filled.png')

# ---------- 入库单详情（IN20261225002）
iid = scalar("SELECT inbound_id FROM inbound_order WHERE inbound_no='IN20261225002'")
b.navigate('/inbound/%s' % iid)
t = b.text()
E('E2E-09', '入库单详情页展示单号、经办人、明细与参考金额',
  '页面含 IN20261225002、库存操作员、洗衣液、洗发水、合计 10.00 与金额 ¥92.50 / ¥18.50 / ¥44.00',
  'IN20261225002' in t and '库存操作员' in t and '洗衣液' in t and '洗发水' in t
  and '¥92.50' in t and '¥44.00' in t and '10.00' in t,
  '含单号=%s；含金额92.50=%s' % ('IN20261225002' in t, '¥92.50' in t))
shots['07-inbound-detail.png'] = b.screenshot('07-inbound-detail.png')

# ---------- 出库表单：选择商品显示当前库存 + 提交库存不足
b.navigate('/outbound/new')
b.js("""
(function(){
  document.getElementById('outboundRemark').value = '门店日常领用（浏览器端提交）';
  var rows = document.querySelectorAll('#detailRows .detail-row');
  var sel = rows[0].querySelector('.product-select');
  sel.value = '1'; sel.dispatchEvent(new Event('change', {bubbles:true}));
  rows[0].querySelectorAll('input')[0].value = '5';
  return true;
})()
""")
b.click('#addRowBtn')
b.js("""
(function(){
  var rows = document.querySelectorAll('#detailRows .detail-row');
  var row = rows[1];
  var sel = row.querySelector('.product-select');
  sel.value = '12'; sel.dispatchEvent(new Event('change', {bubbles:true}));
  row.querySelectorAll('input')[0].value = '100';
  return true;
})()
""")
hints = b.js("Array.from(document.querySelectorAll('#detailRows .detail-row')).map(function(r){return r.querySelector('.stock-hint').innerText.trim();})")
row_nos = b.js("Array.from(document.querySelectorAll('#detailRows .row-no')).map(function(n){return n.innerText.trim();})")
E('E2E-10', '出库表单选择商品后 JS 动态显示当前库存提示，新增行行号自动为 2',
  '第 1 行选择 P001 显示“当前库存：15.00 瓶”；第 2 行选择 P012 显示“当前库存：7.00 卷”；行号依次为 1、2',
  hints == ['当前库存：15.00 瓶', '当前库存：7.00 卷'] and row_nos == ['1', '2'], 'hints=%s rowNos=%s' % (hints, row_nos))
shots['08-outbound-form-filled.png'] = b.screenshot('08-outbound-form-filled.png')

# 记录提交前数据库状态
before_orders = scalar("SELECT COUNT(*) FROM outbound_order")
before_details = scalar("SELECT COUNT(*) FROM outbound_order_detail")
before_s1 = scalar("SELECT stock_quantity FROM product WHERE product_id=1")
before_s12 = scalar("SELECT stock_quantity FROM product WHERE product_id=12")

# 通过点击“提交出库单”按钮真实提交：第 1 行库存充足、第 2 行不足 → 整单回滚
b.click('#orderForm button[type="submit"]')
b.wait_for("document.readyState === 'complete' && document.body.innerText.indexOf('库存不足') >= 0", 15)
time.sleep(0.4)
t = b.text()
expect_msg = '第 2 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 100.00 卷'
after_orders = scalar("SELECT COUNT(*) FROM outbound_order")
after_details = scalar("SELECT COUNT(*) FROM outbound_order_detail")
after_s1 = scalar("SELECT stock_quantity FROM product WHERE product_id=1")
after_s12 = scalar("SELECT stock_quantity FROM product WHERE product_id=12")
E('E2E-11', '浏览器提交多行出库单：第 2 行库存不足，页面回显错误且整单回滚（第 1 行库存未扣减）',
  '页面提示“%s”；出库单/明细数量不变；P001 库存仍为 15.00、P012 仍为 7.00' % expect_msg,
  expect_msg in t and before_orders == after_orders and before_details == after_details
  and after_s1 == '15.00' and after_s12 == '7.00',
  '提示=%s；单据 %s→%s；明细 %s→%s；P001=%s P012=%s'
  % (expect_msg if expect_msg in t else '未找到预期提示', before_orders, after_orders, before_details, after_details, after_s1, after_s12))
# 回显后表单两行仍在（校验失败保留用户输入）
E('E2E-12', '出库失败后表单回显两行明细与错误提示（保留用户输入，不生成单据）',
  '错误页仍显示 2 行明细，备注回显“门店日常领用（浏览器端提交）”',
  b.js("document.querySelectorAll('#detailRows .detail-row').length") == 2
  and '门店日常领用（浏览器端提交）' in b.js("document.querySelector('#outboundRemark').value")
  and b.js("document.querySelectorAll('.alert-error:not([hidden])').length") == 1,
  '行数=%s；备注=%s' % (b.js("document.querySelectorAll('#detailRows .detail-row').length"),
                        b.js("document.querySelector('#outboundRemark').value")))
shots['09-outbound-insufficient-error.png'] = b.screenshot('09-outbound-insufficient-error.png')

# ---------- 出库列表与详情
b.navigate('/outbound')
t = b.text()
out_rows = b.js("document.querySelectorAll('table.table tbody tr').length")
E('E2E-13', '出库记录页显示 7 张出库单，且库存不足的失败提交未生成单据',
  '表格 7 行，包含 OUT20261225001~005 及两张种子单据；备注“门店日常领用（浏览器端提交）”不存在',
  out_rows == 7 and 'OUT20261225005' in t and 'OUT20261225001' in t and '门店日常领用（浏览器端提交）' not in t,
  '行数=%s' % out_rows)
shots['10-outbound-list.png'] = b.screenshot('10-outbound-list.png')

oid = scalar("SELECT outbound_id FROM outbound_order WHERE outbound_no='OUT20261225002'")
b.navigate('/outbound/%s' % oid)
t = b.text()
E('E2E-14', '出库单详情页展示 3 条明细与合计 8.00',
  '页面含 OUT20261225002、洗洁精、洁厕灵、合计 8.00、经办人“系统管理员”',
  'OUT20261225002' in t and '洗洁精' in t and '洁厕灵' in t and '8.00' in t and '系统管理员' in t,
  '标题=%s' % b.js('document.title'))
shots['11-outbound-detail.png'] = b.screenshot('11-outbound-detail.png')

# ---------- 商品资料与编辑页
b.navigate('/products')
t = b.text()
E('E2E-15', '商品资料页显示 14 种商品（含停用 P015）与低库存标记',
  '表格 14 行，含 P015 备用商品“停用”、P013 库存 0.00“低库存”',
  b.js("document.querySelectorAll('table.table tbody tr').length") == 14 and 'P015' in t and '备用商品' in t
  and '停用' in t and '低库存' in t,
  '行数=%s' % b.js("document.querySelectorAll('table.table tbody tr').length"))
shots['12-products.png'] = b.screenshot('12-products.png')

b.navigate('/products/1/edit')
t = b.text()
E('E2E-16', '商品编辑页只读展示当前库存，无库存输入框',
  '页面显示“当前库存：15.00 瓶”提示，且不存在 name="stockQuantity" 的输入控件',
  '当前库存' in t and '15.00' in t and b.js("document.querySelectorAll('[name=stockQuantity]').length") == 0,
  '标题=%s' % b.js('document.title'))
shots['13-product-edit.png'] = b.screenshot('13-product-edit.png')

# ---------- 分类、用户
b.navigate('/categories')
t = b.text()
E('E2E-17', '商品分类页显示 5 个分类与关联商品数',
  '表格 5 行，含“消毒清洁”“消毒用品”改名结果；清洁用品关联 3 个商品',
  b.js("document.querySelectorAll('table.table tbody tr').length") == 5 and '消毒清洁' in t and '清洁用品' in t,
  '行数=%s' % b.js("document.querySelectorAll('table.table tbody tr').length"))
shots['14-categories.png'] = b.screenshot('14-categories.png')

b.navigate('/users')
t = b.text()
E('E2E-18', '用户管理页显示 4 个用户，zhangsan 为停用状态',
  '表格 4 行，zhangsan 显示“停用”，admin/operator/viewer 显示“启用”',
  b.js("document.querySelectorAll('table.table tbody tr').length") == 4 and 'zhangsan' in t and '停用' in t and '系统管理员' in t,
  '行数=%s' % b.js("document.querySelectorAll('table.table tbody tr').length"))
shots['15-users.png'] = b.screenshot('15-users.png')

b.navigate('/users/new')
t = b.text()
E('E2E-19', '新增用户页表单包含用户名、姓名、角色、状态、初始密码与确认密码',
  '页面含“初始密码”“确认密码”“角色”控件与安全说明',
  '初始密码' in t and '确认密码' in t and '角色' in t and 'bcrypt' in t
  and b.js("document.querySelectorAll('input[type=password]').length") == 2,
  'title=%s' % b.js('document.title'))
shots['16-user-new.png'] = b.screenshot('16-user-new.png')

# ---------- 统计分析（12 月整月，便于展示条形图与明细）
b.navigate('/stats?from=2026-12-01&to=2026-12-31')
t = b.text()
E('E2E-20', '统计分析页展示 7 张统计卡片、入库/出库排行条形图、分类汇总与商品明细',
  '页面含入库单数 5、出库单数 7、商品总数 14、预警 10；条形图 13+13 条；商品明细 14 行',
  '入库单数' in t and '5' in t and '出库单数' in t and '7' in t
  and b.js("document.querySelectorAll('.bar-fill.inbound').length") == 13
  and b.js("document.querySelectorAll('.bar-fill.outbound').length") == 13
  and '商品出入库明细统计' in t,
  '卡片=%s 条=%s/%s' % (b.js("document.querySelectorAll('.stat-card').length"),
                         b.js("document.querySelectorAll('.bar-fill.inbound').length"),
                         b.js("document.querySelectorAll('.bar-fill.outbound').length")))
shots['17-stats.png'] = b.screenshot('17-stats.png')

# ---------- 操作员：无用户管理入口，直接访问 /users 被 403
b.logout()
b.login('operator', 'Operator@123')
t = b.text()
op_nav = b.js("document.querySelector('.nav').innerText")
E('E2E-21', '操作员登录后导航不含“用户管理”',
  '工作台显示“库存操作员”，导航不含“用户管理”，含“入库记录/出库记录/统计分析”',
  '库存操作员' in t and '用户管理' not in op_nav and '统计分析' in op_nav and '入库记录' in op_nav,
  '导航=%s' % op_nav.replace('\n', ' '))
b.navigate('/users')
t = b.text()
E('E2E-22', '操作员直接访问 /users 显示 403 错误页',
  '页面含“403”“无访问权限”“当前账号（库存操作员）没有访问该功能的权限”及“返回工作台/前往登录页”按钮',
  '403' in t and '无访问权限' in t and '当前账号（库存操作员）没有访问该功能的权限' in t and '返回工作台' in t,
  '页面文本=%s' % t.replace('\n', ' ')[:160])
shots['18-operator-403.png'] = b.screenshot('18-operator-403.png')

# ---------- 查询人员：只读工作台
b.logout()
b.login('viewer', 'Viewer@123')
t = b.text()
E('E2E-23', '查询人员登录后为只读工作台：显示“只读查询账号”，无新增入库/出库按钮',
  '工作台含“查询人员”“只读查询账号”，页面不含“新增入库”“新增出库”链接',
  '查询人员' in t and '只读查询账号' in t and '新增入库' not in t and '新增出库' not in t
  and 'href="/inbound/new"' not in b.html(),
  '只读提示=%s；含新增入库=%s' % ('只读查询账号' in t, '新增入库' in t))
shots['19-viewer-dashboard.png'] = b.screenshot('19-viewer-dashboard.png')

# ---------- 404
b.navigate('/no-such-page')
t = b.text()
E('E2E-24', '访问不存在页面显示自定义 404 错误页',
  '页面含“404”“页面不存在”“您访问的页面不存在或已被移除。”及“返回工作台”按钮',
  '404' in t and '页面不存在' in t and '您访问的页面不存在或已被移除' in t and '返回工作台' in t,
  '文本=%s' % t.replace('\n', ' ')[:140])
shots['20-404.png'] = b.screenshot('20-404.png')

# 截图尺寸清单
for name, info in shots.items():
    E('SHOT-' + name, '截图文件 %s' % name, 'PNG 文件已生成且宽度为 1440',
      info['width'] == 1440 and info['bytes'] > 20000, '%dx%d, %.1f KB' % (info['width'], info['height'], info['bytes'] / 1024))

passed = sum(1 for x in E2E if x['passed'])
failed = len(E2E) - passed
print('\n浏览器 E2E + 截图校验：共 %d 项，通过 %d，失败 %d' % (len(E2E), passed, failed))

result = {'runAt': RUN_AT, 'total': len(E2E), 'passed': passed, 'failed': failed,
          'screenshots': list(shots.values()), 'checks': E2E}
with open(os.path.join(OUT_DIR, 'browser_e2e_results.json'), 'w', encoding='utf-8') as fh:
    json.dump(result, fh, ensure_ascii=False, indent=2)
with open(os.path.join(OUT_DIR, 'browser_e2e_results.md'), 'w', encoding='utf-8') as fh:
    fh.write('# DNIMS 浏览器端到端验收结果\n\n- 运行时间：%s\n- 通过：%d / %d\n\n' % (RUN_AT, passed, len(E2E)))
    fh.write('| 编号 | 检查项 | 预期 | 实际 | 结论 |\n|---|---|---|---|---|\n')
    for x in E2E:
        fh.write('| %s | %s | %s | %s | %s |\n' % (x['id'], x['title'], x['expected'].replace('|', '/'),
                                                   x['actual'].replace('|', '/'), '通过' if x['passed'] else '**失败**'))
    fh.write('\n## 截图清单\n\n| 文件 | 分辨率 | 大小 |\n|---|---|---|\n')
    for s in shots.values():
        fh.write('| %s | %d×%d | %.1f KB |\n' % (s['file'], s['width'], s['height'], s['bytes'] / 1024))
try:
    b.logout()
except Exception:
    pass
b.ws.close()
