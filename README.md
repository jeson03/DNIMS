# 日用品库存管理系统（DNIMS）

> 课程：MySQL《数据库原理与应用》综合实践  
> 选题：题目 7——日用品库存管理系统（单仓库日用品场景）  
> 技术路线：Java 21 + Spring Boot 3.3.5 + Thymeleaf + JdbcTemplate/HikariCP + MySQL 8.0.46  
> 说明：本目录已于 2026-12-26 按课程阶段与交付类别完成归类、统一命名，原有内容与技术结论未变。

---

## 1. 目录结构

```text
DNIMS/
├── README.md                                 项目总览、目录说明与快速命令
├── 01_需求分析/
│   ├── 01_需求分析文档.md
│   └── 02_设计说明.md
├── 02_总体模块设计/
│   └── 01_总体模块设计.md
├── 03_详细设计/
│   └── 01_详细设计.md
├── 04_数据库实施/
│   ├── 01_数据库实施说明.md
│   ├── 02_数据库实施步骤与实现细节.md
│   └── sql/
│       ├── 01_schema.sql
│       ├── 02_seed_data.sql
│       ├── 03_demo_transactions.sql
│       ├── 04_queries.sql
│       ├── 05_verification.sql
│       ├── 06_constraint_tests.sql
│       ├── run_all.sh
│       └── 验证输出.txt
├── 05_程序实现与测试/
│   ├── 01_JavaWeb程序开发与实现说明.md
│   ├── 02_测试报告.md
│   ├── 03_用户操作手册.md
│   ├── screenshots/                          20 张 1440px 运行截图（01-login.png ～ 20-404.png）
│   └── test-evidence/
│       ├── functional_test.py
│       ├── functional_results.json / .md
│       ├── browser_e2e.py
│       └── browser_e2e_results.json / .md
├── 06_答辩材料/
│   ├── 01_答辩文档_第二三阶段设计说明.docx
│   ├── 02_答辩文档_完整版.docx
│   ├── 03_程序实现与测试答辩稿.md
│   └── 04_程序实现与测试答辩稿.docx
├── 07_源代码/
│   └── dnims-web/                            Java Web 工程（源码、模板、静态资源、target/dnims-web.jar）
└── 08_原始资料与交接/
    ├── MySQL《数据库原理与应用》综合实践--题目及要求.doc
    ├── 项目上下文与交接说明.md
    └── Full_Session.json                     原始会话记录（归档）
```

### 命名规则

- 顶层目录使用 `两位序号_类别名称`，按课程阶段与用途排序。
- 文档使用 `两位序号_名称`，同一目录内序号连续；正式名称去掉“_改”“临时”等历史后缀。
- SQL 脚本沿用 `01_`～`06_` 顺序编号；截图沿用 `序号-页面名.png`；测试脚本与结果按 `模块_results.json/.md` 对应。
- 历史文件已建立新旧路径对照，见第 4 节。

---

## 2. 当前运行状态（整理后已复核）

| 项目 | 状态 |
| --- | --- |
| MySQL 8.0.46 | 临时实例 `127.0.0.1:3307`，socket `/tmp/dnims_mysql/mysql.sock`，运行中 |
| Web 应用 | `http://127.0.0.1:8080`，`/login` 返回 200，运行中 |
| 应用启动目录 | `/home/jeson/DNIMS/07_源代码/dnims-web` |
| 数据库状态 | 保持整理前“测试后丰富状态”，未重置、未重跑测试 |
| 测试结果 | 数据库 24/24 正向 + 10/10 负向拒绝；功能 106/106；E2E 44/44；20 张截图 |

**演示账号**：`admin / Admin@123`（管理员）、`operator / Operator@123`（库存操作员）、`viewer / Viewer@123`（查询人员）。

> 答辩前如无特殊需要，不要重置数据库或重跑自动化脚本；否则会改变当前与截图一致的演示数据。

---

## 3. 常用命令

```bash
# 查看应用状态
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/login

# 停止应用（按 PID 文件，不要用 pkill -f dnims-web.jar）
kill $(cat /tmp/dnims_app.pid)

# 构建
cd /home/jeson/DNIMS/07_源代码/dnims-web
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 /tmp/apache-maven-3.9.9/bin/mvn -B -DskipTests package

# 启动（先确认 MySQL 3307 运行中）
cd /home/jeson/DNIMS/07_源代码/dnims-web
setsid env JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 \
  DNIMS_DB_URL='jdbc:mysql://127.0.0.1:3307/dnims?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true' \
  DNIMS_DB_USER=root DNIMS_DB_PASSWORD= DNIMS_PORT=8080 \
  /usr/lib/jvm/java-21-openjdk-amd64/bin/java -jar target/dnims-web.jar > /tmp/dnims_app.log 2>&1 < /dev/null &
echo $! > /tmp/dnims_app.pid

# 数据库脚本（注意：会重建 7 张业务表）
cd /home/jeson/DNIMS
mysql --default-character-set=utf8mb4 --socket=/tmp/dnims_mysql/mysql.sock -uroot < 04_数据库实施/sql/01_schema.sql
mysql --default-character-set=utf8mb4 --socket=/tmp/dnims_mysql/mysql.sock -uroot < 04_数据库实施/sql/02_seed_data.sql

# 自动化回归（会重置数据库并重写测试证据/截图）
cd /home/jeson/DNIMS/05_程序实现与测试/test-evidence
python3 functional_test.py     # 预期 106/106
python3 browser_e2e.py         # 预期 44/44，依赖 Chrome 9222
```

更多部署、页面操作、常见问题见 `05_程序实现与测试/03_用户操作手册.md`；完整交接说明见 `08_原始资料与交接/项目上下文与交接说明.md`。

---

## 4. 整理前后文件名对照

| 原文件 / 目录 | 整理后位置 |
| --- | --- |
| `日用品库存管理系统_需求分析文档_改.md` | `01_需求分析/01_需求分析文档.md` |
| `日用品库存管理系统_设计说明.md` | `01_需求分析/02_设计说明.md` |
| `日用品库存管理系统_总体模块设计.md` | `02_总体模块设计/01_总体模块设计.md` |
| `详细设计.md` | `03_详细设计/01_详细设计.md` |
| `第四阶段_数据库实施.md` | `04_数据库实施/01_数据库实施说明.md` |
| `实训四_数据库实施步骤与实现细节.md` | `04_数据库实施/02_数据库实施步骤与实现细节.md` |
| `sql/` | `04_数据库实施/sql/` |
| `第五阶段_JavaWeb程序开发与实现.md` | `05_程序实现与测试/01_JavaWeb程序开发与实现说明.md` |
| `测试报告.md` | `05_程序实现与测试/02_测试报告.md` |
| `用户操作手册.md` | `05_程序实现与测试/03_用户操作手册.md` |
| `test-evidence/` | `05_程序实现与测试/test-evidence/` |
| `screenshots/` | `05_程序实现与测试/screenshots/` |
| `答辩文档.docx` | `06_答辩材料/01_答辩文档_第二三阶段设计说明.docx` |
| `答辩文档_完整版.docx` | `06_答辩材料/02_答辩文档_完整版.docx` |
| `第五阶段_程序实现与测试答辩稿.md` | `06_答辩材料/03_程序实现与测试答辩稿.md` |
| `第五阶段_程序实现与测试答辩稿.docx` | `06_答辩材料/04_程序实现与测试答辩稿.docx` |
| `dnims-web/` | `07_源代码/dnims-web/` |
| `上下文.md` | `08_原始资料与交接/项目上下文与交接说明.md` |
| `MySQL《数据库原理与应用》综合实践--题目及要求.doc` | `08_原始资料与交接/` 下保留原名 |
| `Full_Session.json` | `08_原始资料与交接/Full_Session.json` |

> 文档内的交叉引用、测试脚本的 SQL/截图路径、答辩 Word 文档已同步更新；应用已从新路径重启并通过 `/login` 200 检查。
