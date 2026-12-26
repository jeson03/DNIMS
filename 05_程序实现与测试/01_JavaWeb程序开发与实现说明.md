# 日用品库存管理系统 第五阶段：Java Web 程序开发与实现

> **课程**：MySQL《数据库原理与应用》综合实践\
> **选题**：题目7——日用品库存管理系统（DNIMS）\
> **阶段**：实训五——程序开发与系统实现\
> **文档版本**：V1.0（2026-12-25）\
> **实现依据**：《08_原始资料与交接/项目上下文与交接说明.md》设计基线、《03_详细设计/01_详细设计.md》7 张表与模块处理逻辑、《04_数据库实施/01_数据库实施说明.md》已落地的数据库结构\
> **实现环境**：Java 21（OpenJDK 21）、Maven 3.9.9、Spring Boot 3.3.5、Thymeleaf、Spring JDBC（JdbcTemplate + HikariCP）、MySQL 8.0.46、Chrome 158（自动化验收与截图）\
> **交付程序**：`07_源代码/dnims-web/`（可执行 JAR：`07_源代码/dnims-web/target/dnims-web.jar`）\
> **配套文档**：《05_程序实现与测试/03_用户操作手册.md》《05_程序实现与测试/02_测试报告.md》《06_答辩材料/03_程序实现与测试答辩稿.md》

---

## 1. 阶段目标与成果概览

### 1.1 阶段目标

第四阶段已经完成 `dnims` 数据库 7 张表、约束、索引、种子数据和事务 SQL 的验证。本阶段的目标是把“数据库设计”转化为“可运行的真实系统”，并让前面所有设计决策在代码中有明确落点：

1. 按三层架构实现 M1～M5 五个功能模块，形成可登录、可维护资料、可入库、可出库、可查询预警、可统计的完整 Web 应用。
2. 把第四阶段验证过的事务与条件扣减 SQL 真正放进 Java 业务事务中，而不是只在 SQL 脚本中演示。
3. 把服务端权限校验、密码哈希存储、库存单入口修改等安全与一致性要求落实到代码。
4. 用自动化功能测试（真实 HTTP + SQL 核对）和浏览器端到端测试（真实 Chrome 操作 + 截图）验证实现结果。
5. 形成第五阶段实现文档、用户操作手册、测试报告和答辩补充材料，完成课程综合实践闭环。

### 1.2 技术选型与理由

| 层次 | 选用的技术 | 版本 | 选择理由 |
| --- | --- | --- | --- |
| 运行环境 | OpenJDK | 21（LTS） | 课程综合实践要求 Java；JDK 21 为当前 LTS，Spring Boot 3.3.x 原生支持 |
| 构建工具 | Apache Maven | 3.9.9 | 标准依赖管理与可执行 JAR 打包；一条命令完成编译、测试、打包 |
| Web 框架 | Spring Boot + Spring MVC | 3.3.5 | 内嵌 Tomcat 无需单独部署；注解式控制器与拦截器便于实现登录、权限、表单绑定和统一异常处理 |
| 视图技术 | Thymeleaf | Spring Boot 3.3.5 管理版本 | 服务端渲染，页面与后端在同一工程内，适合中小型课程项目和多人协作；模板为合法 HTML，易检查 |
| 数据访问 | Spring JDBC（JdbcTemplate）+ HikariCP | Boot 3.3.5 管理版本 | SQL 直接可见，能精确控制条件更新、事务边界与聚合查询；对于本课程“突出数据库原理”的目标比全自动 ORM 更合适 |
| 数据库 | MySQL + Connector/J | MySQL 8.0.46 | 沿用第四阶段已验收的数据库；Connector/J 由 Boot 管理版本 |
| 密码哈希 | `spring-security-crypto` 的 `BCryptPasswordEncoder` | Boot 3.3.5 管理版本 | 只引入 bcrypt 组件，**不引入整套 Spring Security 过滤器链**，登录、会话和角色校验由项目自己实现，逻辑透明、便于答辩讲解 |
| 前端交互 | 原生 HTML/CSS/JavaScript | — | 只有一个动态明细行交互（增删行、重编号、库存提示），用原生 JS（116 行）即可完成，不引入前端框架和 Node 构建链 |

**为什么不直接用整套 Spring Security？**
本项目的权限模型很简单（三种角色 + 少量管理员功能），如果引入完整过滤器链，登录页、403 处理、会话失效和 Thymeleaf 导航控制会被框架配置“包办”，不利于展示“服务端权限校验是如何实现的”。采用轻量 `spring-security-crypto` 只解决“密码不能明文保存”的问题，权限控制由 `AuthInterceptor` + `@RequireRole` + `GlobalExceptionHandler` 自己实现，代码可见、行为可测。

**为什么用 JdbcTemplate 而不是 MyBatis/JPA？**
出库的核心是带条件的原子更新（`UPDATE ... WHERE stock_quantity >= ?`）并检查受影响行数，统计模块需要精确编写“先聚合再关联”的子查询 SQL。JdbcTemplate 可以直接执行并检查这些 SQL，避免 ORM 自动生成的 SQL 掩盖事务与并发细节，也符合数据库课程强调 SQL 能力的目标。

### 1.3 交付文件清单

| 路径 | 说明 |
| --- | --- |
| `07_源代码/dnims-web/` | 完整 Java Web 工程源码（Maven 标准目录结构） |
| `07_源代码/dnims-web/pom.xml` | 依赖与构建配置（最终产物 `target/dnims-web.jar`，约 25.3 MB） |
| `07_源代码/dnims-web/src/main/java/com/dnims/` | 53 个 Java 源文件：启动类、common、config、controller、service、repository、model |
| `07_源代码/dnims-web/src/main/resources/templates/` | 19 个 Thymeleaf 页面模板 |
| `07_源代码/dnims-web/src/main/resources/static/` | `css/app.css`（509 行）、`js/order-form.js`（116 行） |
| `07_源代码/dnims-web/src/main/resources/application.properties` | 数据源、端口、Thymeleaf 等配置，支持环境变量覆盖 |
| `04_数据库实施/sql/` | 第四阶段数据库脚本（建库建表、种子数据、事务演示、查询、验证、负向测试） |
| `05_程序实现与测试/test-evidence/functional_test.py` 与 `functional_results.md/.json` | 106 项 HTTP 功能/权限/事务/统计自动化验收脚本与结果 |
| `05_程序实现与测试/test-evidence/browser_e2e.py` 与 `browser_e2e_results.md/.json` | 44 项 Chrome 真实浏览器端到端验收与 20 张截图生成脚本及结果 |
| `05_程序实现与测试/screenshots/01-login.png` ～ `20-404.png` | 20 张 1440 像素宽高清运行截图（真实页面、真实数据） |
| `05_程序实现与测试/01_JavaWeb程序开发与实现说明.md` | 本文件：技术选型、代码结构、关键实现与实现过程 |
| `05_程序实现与测试/03_用户操作手册.md` | 环境准备、部署运行、各页面操作、角色权限与常见问题 |
| `05_程序实现与测试/02_测试报告.md` | 测试策略、用例汇总、缺陷记录、结果数据与结论 |
| `06_答辩材料/03_程序实现与测试答辩稿.md/.docx` | 答辩讲解稿与常见问答补充 |
| `08_原始资料与交接/项目上下文与交接说明.md` | 更新后的项目交接说明（含最终状态） |

### 1.4 工程规模统计

| 项目 | 数量 |
| --- | --- |
| Java 源文件 | 53 个，共 4436 行 |
| ├─ common（异常、角色常量、权限注解、校验工具） | 6 个，183 行 |
| ├─ config（拦截器、异常处理、全局模型、Web 与安全配置） | 5 个，218 行 |
| ├─ controller（9 个控制器） | 9 个，841 行 |
| ├─ service（9 个业务服务） | 9 个，911 行 |
| ├─ repository（6 个数据访问类） | 6 个，861 行 |
| ├─ model（表单、实体、视图行、汇总） | 17 个，1407 行 |
| └─ 启动类 `DnimsApplication` | 1 个，15 行 |
| Thymeleaf 模板 | 19 个，1834 行 |
| CSS / JS | 509 行 / 116 行 |
| 最终可执行 JAR | 25,267,650 字节（约 25.3 MB） |
| 自动化功能验收用例 | 106 项（全部通过） |
| 浏览器端到端验收项 / 截图 | 44 项（全部通过）/ 20 张 |

---

## 2. 工程结构与分层实现

### 2.1 目录结构

```text
07_源代码/dnims-web/
├── pom.xml
└── src/main/
    ├── java/com/dnims/
    │   ├── DnimsApplication.java          启动类（@SpringBootApplication）
    │   ├── common/                        公共异常、角色、权限注解、校验工具
    │   │   ├── BusinessException.java     可预期业务校验失败（消息直接展示给用户）
    │   │   ├── ForbiddenException.java    403 越权
    │   │   ├── NotFoundException.java     404 资源不存在
    │   │   ├── RequireRole.java           服务端角色注解
    │   │   ├── Roles.java                 ADMIN / OPERATOR / VIEWER 常量与中文名
    │   │   └── Validators.java            必填文本、可选文本、DECIMAL(10,2)、密码策略
    │   ├── config/
    │   │   ├── AuthInterceptor.java       登录校验 + 每次请求刷新用户 + @RequireRole 检查
    │   │   ├── GlobalExceptionHandler.java 403/404/400/500 统一渲染 error.html
    │   │   ├── GlobalModelAdvice.java     所有页面注入 loginUser 与低库存角标数量
    │   │   ├── SecurityBeansConfig.java   仅注册 BCryptPasswordEncoder(12)
    │   │   └── WebConfig.java             注册 AuthInterceptor 与放行路径
    │   ├── controller/                    Auth / Dashboard / User / Category / Product / Inbound / Outbound / Inventory / Stats
    │   ├── service/                       Auth / User / Category / Product / Inventory / OrderNo / Inbound / Outbound / Stats
    │   ├── repository/                    User / Category / Product / Inbound / Outbound / Stats
    │   └── model/                         SysUser、ProductCategory、Product、InboundOrder、InboundDetail、OutboundOrder、OutboundDetail、
    │                                      UserForm、CategoryForm、ProductForm、InboundForm、InboundDetailForm、OutboundForm、
    │                                      OutboundDetailForm、ProductStatRow、CategoryStatRow、StatsSummary
    └── resources/
        ├── application.properties
        ├── static/css/app.css
        ├── static/js/order-form.js
        └── templates/
            ├── fragments.html             公共 head、顶部导航、页脚、脚本引用
            ├── login.html、dashboard.html、error.html
            ├── users/list.html、users/form.html
            ├── categories/list.html、categories/form.html
            ├── products/list.html、products/form.html
            ├── inbound/list.html、inbound/form.html、inbound/detail.html
            ├── outbound/list.html、outbound/form.html、outbound/detail.html
            ├── inventory/list.html、inventory/warnings.html
            └── stats/index.html
```

### 2.2 三层架构与代码包的对应关系

| 逻辑层 | 对应包 | 职责 | 不允许做的事 |
| --- | --- | --- | --- |
| 表示层 Presentation | `controller`、`templates`、`static` | 接收请求参数、绑定表单、准备页面模型、渲染 Thymeleaf、展示校验结果；前端 JS 负责明细行增删和库存提示 | 不直接拼接 SQL，不信任页面传入的库存、经办人、角色等敏感字段 |
| 业务逻辑层 Business | `service`、`common`、`config` | 登录认证、角色校验、输入校验、业务规则判断、事务边界、单号生成、统计口径 | 不直接输出 HTML；不把出库判断只放在“先查后减”的非原子逻辑里 |
| 数据访问层 Data Access | `repository` | 用 JdbcTemplate 执行参数化 SQL、读写 7 张表、聚合统计查询 | 不决定业务规则（例如是否允许删除分类由 Service 判断，数据库约束兜底） |
| 数据库 | MySQL `dnims` | 持久化、主键/外键/唯一/CHECK 约束、行锁与事务 | — |

一次典型请求的链路（以“提交出库单”为例）：

```text
浏览器 POST /outbound（details[0].productId=1&details[0].quantity=5 ...）
  → AuthInterceptor：Session 中是否有 loginUser？→ 从数据库重新读取用户并检查启用状态
  → @RequireRole({ADMIN, OPERATOR})：当前角色是否允许？
  → OutboundController.create：@ModelAttribute 绑定 OutboundForm；经办人从 Session 取，不读页面参数
  → OutboundService.create：@Transactional 开启事务 → 校验明细 → 逐行调用 ProductRepository.decreaseStock（条件 UPDATE）
  → 任一行受影响行数≠1 → 抛 BusinessException → Spring 回滚已扣减库存 → Controller 捕获并回显表单
  → 全部扣减成功 → OrderNoService 生成 OUT 单号 → insertOrder → insertDetail×N → 提交事务
  → redirect:/outbound/{id}（PRG 模式）→ GET 详情页显示成功提示
```

### 2.3 配置说明

`application.properties` 的关键项：

```properties
server.port=${DNIMS_PORT:8080}

spring.datasource.url=${DNIMS_DB_URL:jdbc:mysql://127.0.0.1:3306/dnims?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true}
spring.datasource.username=${DNIMS_DB_USER:root}
spring.datasource.password=${DNIMS_DB_PASSWORD:}
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=2

spring.thymeleaf.cache=false
spring.mvc.format.date=iso
spring.mvc.format.date-time=iso
server.error.whitelabel.enabled=false
```

- 通过环境变量 `DNIMS_DB_URL`、`DNIMS_DB_USER`、`DNIMS_DB_PASSWORD`、`DNIMS_PORT` 覆盖默认配置，**换机器或换 MySQL 端口不需要改源码**。
- 本机验收时 MySQL 运行在 `127.0.0.1:3307`（临时数据目录 `/tmp/dnims_mysql`），因此启动命令显式传入 `DNIMS_DB_URL`。
- `server.error.whitelabel.enabled=false` 关闭 Spring Boot 默认白页，所有错误统一走自定义 `error.html`。
- 页面不缓存（`spring.thymeleaf.cache=false`），开发调试阶段修改模板刷新即可生效。

---

## 3. 功能模块实现

### 3.1 M1 用户与权限管理

涉及代码：`AuthController`、`AuthService`、`UserController`、`UserService`、`UserRepository`、`AuthInterceptor`、`RequireRole`、`Roles`、`SecurityBeansConfig`、`users/list.html`、`users/form.html`、`login.html`。

#### 3.1.1 登录认证（bcrypt）

- 数据库 `sys_user.password_hash` 只保存 60 字符 bcrypt 哈希（成本因子 12），不保存明文：种子数据中 3 个演示账号的哈希为 `$2b$12$` 前缀（预先生成，经验证可正常登录），程序新增用户或重置密码由 `BCryptPasswordEncoder.encode(...)` 生成 `$2a$12$` 前缀哈希；两种前缀均能被 `matches()` 正常校验（T2-17 实际核对到 3 个 `$2b$12$` + 1 个 `$2a$12$`，见 7.2 节）。
- 登录时 `passwordEncoder.matches(明文, 哈希)` 校验；用户不存在与密码错误统一提示“用户名或密码错误”，不泄露账号是否存在；停用账号提示“账号已停用，请联系管理员”。
- 登录成功后将 `SysUser`（已清空 `passwordHash`）放入 Session 的 `loginUser`；**先取出登录前保存的目标地址，再 `invalidate()` 旧会话并 `request.getSession(true)` 新建会话**，防止会话固定攻击。

`AuthController` 核心代码（节选）：

```java
SysUser user = authService.login(username, password);

HttpSession oldSession = request.getSession(false);
String target = null;
if (oldSession != null) {
    Object saved = oldSession.getAttribute(AuthInterceptor.SESSION_REDIRECT);
    if (saved instanceof String s && s.startsWith("/") && !s.startsWith("//") && !s.startsWith("/login")) {
        target = s;
    }
    oldSession.invalidate();                 // 更换会话标识，防会话固定
}
HttpSession newSession = request.getSession(true);
newSession.setAttribute(AuthInterceptor.SESSION_USER, user);

if (target != null) {
    return "redirect:" + target;             // 登录后回到原先想访问的页面
}
return "redirect:/";
```

#### 3.1.2 服务端权限校验（拦截器 + 自定义注解）

`WebConfig` 把 `AuthInterceptor` 注册到 `/**`，放行 `/login`、`/css/**`、`/js/**`、`/error`、`/favicon.ico`。拦截器 `preHandle` 做三件事：

1. 未登录：GET 请求把“当前 URI+查询串”存入 Session 的 `redirectAfterLogin`，然后 302 到 `/login`；POST 请求不保存地址（避免登录后重放写请求）。
2. 已登录：**每次请求按 `user_id` 重新查库**，若用户被删除或被停用，立即 `invalidate()` 并 302 到 `/login?disabled=1`；否则刷新 Session 中的用户对象（角色调整立即生效）。
3. 权限：读取 HandlerMethod 方法上或类上的 `@RequireRole`，如果当前角色不在允许列表，抛出 `ForbiddenException("当前账号（角色中文名）没有访问该功能的权限")`，由 `GlobalExceptionHandler` 渲染 403 页面。

```java
SysUser fresh = userRepository.findById(sessionUser.getUserId()).orElse(null);
if (fresh == null || !fresh.isEnabled()) {
    session.invalidate();
    response.sendRedirect(request.getContextPath() + "/login?disabled=1");
    return false;
}
fresh.setPasswordHash(null);
session.setAttribute(SESSION_USER, fresh);

RequireRole required = handlerMethod.getMethodAnnotation(RequireRole.class);
if (required == null) {
    required = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
}
if (required != null && !Arrays.asList(required.value()).contains(fresh.getRole())) {
    throw new ForbiddenException("当前账号（" + fresh.getRoleLabel() + "）没有访问该功能的权限");
}
```

权限矩阵（既是设计也是测试依据）：

| 功能 / 路由 | ADMIN 管理员 | OPERATOR 库存操作员 | VIEWER 查询人员 | 实现位置 |
| --- | --- | --- | --- | --- |
| 登录 / 退出 | ✔ | ✔ | ✔ | `AuthController` |
| 工作台 `/`、库存查询 `/inventory`、预警 `/inventory/warnings`、入库/出库列表与详情 | ✔ | ✔ | 只读 ✔ | 只需登录 |
| 统计分析 `/stats` | ✔ | ✔ | ✔（只读） | 只需登录 |
| 新增/编辑/删除商品分类 `/categories/new|edit|save|delete` | ✔ | ✘ 403 | ✘ 403 | `CategoryController` 管理员方法 `@RequireRole(ADMIN)` |
| 新增/编辑/删除商品资料 `/products/new|edit|save|delete` | ✔ | ✘ 403 | ✘ 403 | `ProductController` |
| 新增入库单 `/inbound/new`、提交 `/inbound` | ✔ | ✔ | ✘ 403 | `InboundController` `@RequireRole({ADMIN, OPERATOR})` |
| 新增出库单 `/outbound/new`、提交 `/outbound` | ✔ | ✔ | ✘ 403 | `OutboundController` `@RequireRole({ADMIN, OPERATOR})` |
| 用户管理 `/users/**`（含重置密码） | ✔ | ✘ 403 | ✘ 403 | `UserController` 类级 `@RequireRole(ADMIN)` |

> 说明：导航栏会根据 `loginUser.role` 隐藏无权限菜单，但**隐藏菜单只是体验优化，真正的访问控制由拦截器和 `@RequireRole` 在服务端完成**。测试 T1-05/06/07、E2E-21/22 验证了“直接输入 URL 或伪造 POST 都会被 403 拦截”。

#### 3.1.3 用户管理业务规则

`UserService` 实现的规则：

- 用户名格式 `[A-Za-z0-9_]{2,30}`，不能重复（业务校验 + `uk_username` 唯一索引兜底）。
- 新增用户必须输入初始密码与确认密码：长度 8–64 位、同时包含字母和数字、两次一致（`Validators.validatePassword`）；密码只以 bcrypt 哈希入库；表单校验失败回显时**不回显密码**。
- 编辑用户时**用户名只读**：`UserService.update` 只更新 `real_name / role / user_status`，页面即使篡改 `username` 参数也不生效（测试 T2-08）。
- 安全护栏：
  - 不能停用或降级当前登录的管理员账号：“不能停用或降级当前登录的管理员账号”；
  - 系统至少保留一个启用状态的管理员：“系统至少需要保留一个启用状态的管理员账号”。
- 管理员可重置任意用户密码；重置后旧密码立即失效。
- 停用用户后：其已有 Session 在下一次请求时被拦截器判定失效；重新登录提示“账号已停用，请联系管理员”。

### 3.2 M2 基础资料管理

涉及代码：`CategoryController`、`CategoryService`、`CategoryRepository`，`ProductController`、`ProductService`、`ProductRepository`，`categories/*.html`、`products/*.html`。

#### 3.2.1 商品分类

- 分类名称必填、≤50 字符、唯一；分类说明选填、≤255 字符，空白转 `NULL`。
- 列表页显示每个分类下的关联商品数（`LEFT JOIN product` 聚合）。
- 删除分类前检查关联商品数：`该分类下还有 N 个商品，不能删除；请先调整这些商品的分类`；数据库外键 `fk_product_category ... ON DELETE RESTRICT` 做最终保护。
- 分类不存在返回 404 错误页（`商品分类不存在（编号 X）`），由 `NotFoundException` + `GlobalExceptionHandler` 统一处理。

#### 3.2.2 商品资料

商品资料维护与库存修改彻底分离，是本模块最重要的设计点：

| 规则 | 实现 |
| --- | --- |
| 商品编码必填、≤40，格式 `[A-Za-z0-9_-]{1,40}`，唯一 | `ProductService.validateAndBuild` + `uk_product_code` 唯一索引 |
| 商品名称必填 ≤100；规格选填 ≤100；单位必填 ≤20 | `Validators.requireText / optionalText` |
| 参考单价、安全库存为 `DECIMAL(10,2)`，允许 0（安全库存可为 0），不允许负数、超过两位小数 | `Validators.requireDecimal(..., ZERO, MAX_DECIMAL_10_2, false)` |
| 所选分类必须存在 | `categoryRepository.findById(...)` 为空则报“所选商品分类不存在” |
| **新增商品初始库存固定为 0.00**，页面多传 `stockQuantity=999` 也被忽略 | `ProductForm` 不接收库存；`ProductRepository.insert` 的 INSERT 语句把 `stock_quantity` 写死为常量 `0.00`，不读取任何页面参数 |
| **编辑商品不修改库存**，页面只读展示“当前库存”提示，无库存输入框 | `ProductRepository.update` 的 UPDATE SET 只包含资料字段，不含 `stock_quantity` |
| 删除商品前检查：有入库/出库明细记录 → 拒绝；当前库存不为 0 → 拒绝；否则才允许物理删除 | `ProductService.delete` 先查 `countStockRecords` 与库存，再删除；外键 RESTRICT 与异常兜底 |
| 停用商品不参与入库/出库和预警 | 入库/出库下拉只列出启用商品；服务层再校验启用状态；预警 SQL 限定 `product_status = 1` |

`ProductRepository.update` 的 SQL（节选）可以看到 SET 中**没有** `stock_quantity`：

```sql
UPDATE product
   SET product_code = ?, product_name = ?, category_id = ?, specification = ?,
       unit = ?, unit_price = ?, safety_stock = ?, product_status = ?
 WHERE product_id = ?
```

界面上，商品列表可按关键词（编码或名称前缀）、分类、状态筛选；低库存标记由 `Product.isLowStock()`（启用且库存 ≤ 安全库存）实时计算，不在数据库中存冗余标记。

### 3.3 M3 库存业务管理（核心事务模块）

涉及代码：`InboundController/InboundService/InboundRepository`、`OutboundController/OutboundService/OutboundRepository`、`OrderNoService`、`ProductRepository.increaseStock / decreaseStock`，`inbound/*.html`、`outbound/*.html`、`order-form.js`。

#### 3.3.1 表单与校验

- 表单字段：入库/出库时间（必填，`yyyy-MM-ddTHH:mm`）、经办人（只读，取登录用户）、备注（选填 ≤255，空白转 `NULL`）、明细列表 `details[i].productId / quantity / unitPrice`（出库无单价）。
- 同一单据允许同一商品拆成多行；整行为空的空行被忽略；至少要有 1 条有效明细。
- 数量：必填、>0、最多两位小数、最多 8 位整数（`DECIMAL(10,2)` 范围）；单价（入库可选）：若填写则 ≥0、最多两位小数。
- 错误信息包含行号，例如：
  - `第 1 行：请选择入库商品`、`第 1 行：请输入出库数量`
  - `第 1 行入库数量必须大于 0`、`第 1 行出库数量最多保留两位小数`
  - `请至少添加一条出库商品明细`
  - `入库备注长度不能超过 255 个字符`
- 入库/出库失败的校验异常被 Controller 捕获后，通过 `model.addAttribute("error", ...)` 回显到原表单，并**保留用户已填写的明细与备注**，不生成单据。

#### 3.3.2 入库事务

`InboundService.create` 使用 `@Transactional`，流程与详细设计 10.1 完全对应：

1. 校验时间、备注、明细格式（至少一条、数量 >0、最多两位小数、单价可选）。
2. 预检查每个商品存在且为启用状态（停用商品提示 `第 N 行：商品【名称】已停用，不能入库`）。
3. 在事务内生成入库单号（`INyyyyMMddNNN`），插入 `inbound_order` 主表并取回自增 `inbound_id`。
4. 逐条插入 `inbound_order_detail`，并执行 `ProductRepository.increaseStock(productId, quantity)`：
   ```sql
   UPDATE product SET stock_quantity = stock_quantity + ?
    WHERE product_id = ? AND product_status = 1
   ```
   若受影响行数 ≠ 1，抛出 `BusinessException` → 运行时异常使 Spring 回滚事务，已写入的主表、明细和库存全部撤销。
5. 全部成功提交，Controller 重定向到 `/inbound/{id}` 并显示“入库登记成功，入库单号 IN...，商品库存已在同一事务中增加”。

#### 3.3.3 出库事务与并发防超卖

`OutboundService.create` 使用 `@Transactional`，流程如下：

1. 校验时间、备注、明细（至少一条、数量 >0、最多两位小数）。
2. **先逐条扣减库存**，每条执行带条件的原子更新并检查受影响行数：
   ```sql
   UPDATE product
      SET stock_quantity = stock_quantity - ?
    WHERE product_id = ?
      AND product_status = 1
      AND stock_quantity >= ?
   ```
   受影响行数为 0 时重新读取商品，区分“商品不存在 / 已停用 / 库存不足”，并给出精确提示：
   `第 1 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 7.01 卷`，然后抛异常回滚。
3. 所有明细扣减都成功后，才生成出库单号（`OUTyyyyMMddNNN`）、写入 `outbound_order` 主表与 `outbound_order_detail` 明细。
4. 任何一步失败（包括明细插入或单号唯一键冲突）都会使整个事务回滚：**前面已经扣减的库存恢复，不产生有效出库单或明细**。
5. 全部成功提交，重定向到 `/outbound/{id}` 显示“出库登记成功，出库单号 OUT...，商品库存已同步扣减”。

出库核心代码（节选）：

```java
for (Item item : items) {
    Product product = productRepository.findById(item.productId())
            .orElseThrow(() -> new BusinessException("第 " + item.line() + " 行：商品不存在（编号 " + item.productId() + "）"));
    if (!product.isEnabled()) {
        throw new BusinessException("第 " + item.line() + " 行：商品【" + product.getProductName() + "】已停用，不能出库");
    }

    int rows = productRepository.decreaseStock(item.productId(), item.quantity());
    if (rows != 1) {
        // 受影响行数为 0：重新读取，给出“不存在 / 已停用 / 库存不足”的准确提示
        Product current = productRepository.findById(item.productId()).orElse(null);
        if (current == null) {
            throw new BusinessException("第 " + item.line() + " 行：商品不存在，出库失败");
        }
        if (!current.isEnabled()) {
            throw new BusinessException("第 " + item.line() + " 行：商品【" + current.getProductName() + "】已停用，不能出库");
        }
        throw new BusinessException("第 " + item.line() + " 行：商品【" + current.getProductName() + "】库存不足，当前库存 "
                + current.getStockText() + " " + current.getUnit() + "，本次出库 "
                + item.quantity().setScale(2, RoundingMode.HALF_UP).toPlainString() + " " + current.getUnit());
    }
}
// 所有明细扣减成功后，才写出库单主表与明细
String orderNo = orderNoService.nextOutboundNo(outboundTime.toLocalDate());
long outboundId = outboundRepository.insertOrder(order);
for (Item item : items) {
    outboundRepository.insertDetail(detail);
}
```

**为什么不能“先查库存再减库存”？**
如果两个并发请求同时读到库存 30、各自准备出库 20，先查后减会让两者都通过检查，最终库存变成 -10。条件更新把“判断库存足够”和“扣减”合并成数据库内的一条原子语句，InnoDB 行锁保证同一行串行更新：第一个请求扣到 10，第二个请求的 `WHERE stock_quantity >= 20` 不满足，受影响行数为 0，于是回滚并提示库存不足。自动化测试 T6-16、T6-17 用两个线程通过同步屏障同时提交（P007 库存 30 各出 20；P010 库存 50 各出 30），结果都是**恰好 1 个成功、1 个库存不足**，最终库存 10 / 20，单据数只 +1。

#### 3.3.4 单号生成

`OrderNoService` 规则：`IN` + `yyyyMMdd` + 3 位流水 / `OUT` + `yyyyMMdd` + 3 位流水，例如 `IN20261225001`、`OUT20261225003`。取当天最大单号后缀 +1，`synchronized` 保证单实例内生成不重复；数据库 `uk_inbound_no / uk_outbound_no` 唯一约束是最终防线，单号冲突时事务回滚并提示重试。若未来多实例部署，可改为号段表或数据库序列（当前课程单实例部署已足够）。

#### 3.3.5 经办人与审计字段

经办人 `inbound_user_id / outbound_user_id` 一律由服务端从 Session 当前登录用户取得（Controller 传入 `operatorUserId`），不接收页面参数；详情页和列表页通过 `JOIN sys_user` 显示经办人姓名。测试 T5-02 验证操作员经办的入库单 `inbound_user_id=2`、T6-01 验证出库单 `outbound_user_id=2`。

### 3.4 M4 库存查询与低库存预警

涉及代码：`InventoryController`、`InventoryService`、`ProductRepository`、`inventory/list.html`、`inventory/warnings.html`、`GlobalModelAdvice`。

- **不单独建预警表**：预警是“启用且 `stock_quantity <= safety_stock`”的实时查询结果，库存一变预警立即变化，不会出现预警表过期问题。数据库设计阶段不建预警表的原因在这里直接得到验证。
- 库存查询页 `/inventory` 支持组合条件：
  - `keyword`：商品编码或名称前缀匹配（`LIKE ?`，参数 `keyword%`；与商品资料页一致，使用前缀匹配以利用名称索引）；
  - `categoryId`：按分类筛选；
  - `status`：按商品状态筛选（1 启用 / 0 停用）；
  - `warning=1`：仅看低库存（启用且库存 ≤ 安全库存）；
  - `sort`：白名单映射 `stockAsc` → `stock_quantity ASC, product_code ASC`、`stockDesc` → `stock_quantity DESC, product_code ASC`，其他值回退默认按编码排序——**排序字段不直接拼接用户输入，避免 SQL 注入**。
- 库存列表每行显示当前库存、安全库存与状态徽标：“低库存 · 缺口 X”（缺口 = 安全库存 − 当前库存）、正常；停用商品显示“停用 · 不参与预警”，不参与预警计数。
- 预警页 `/inventory/warnings` 的 SQL：
  ```sql
  SELECT ... FROM product p JOIN product_category c ON p.category_id = c.category_id
   WHERE p.product_status = 1 AND p.stock_quantity <= p.safety_stock
   ORDER BY (p.safety_stock - p.stock_quantity) DESC, p.product_code ASC
  ```
  按缺口从大到小排序（缺口相同按编码）；页首提示“共有 N 种启用商品处于低库存状态（当前库存 ≤ 安全库存），已按缺口从大到小排序。完成入库补货并使库存大于安全库存后，商品会自动从本列表消失。”
- 顶部导航“低库存预警”旁角标数量由 `GlobalModelAdvice` 在每个页面实时调用 `countLowStock()` 注入；入库补货后角标自动减少，出库后角标自动增加（测试 T5-03/16、T6-18、T7-06 与 SQL 逐一对账）。

### 3.5 M5 统计分析

涉及代码：`StatsController`、`StatsService`、`StatsRepository`、`ProductStatRow`、`CategoryStatRow`、`StatsSummary`、`stats/index.html`。

#### 3.5.1 时间范围规则

- 默认区间：本月 1 日至服务器当天（`LocalDate.now()`）。在 2026-12-25 运行时默认 `2026-12-01 ~ 2026-12-25`。
- 快捷按钮：“本月”和“全部时间”（`2000-01-01 ~ 2099-12-31`）。
- 查询条件为 `from`、`to`（ISO 日期 `yyyy-MM-dd`）。
  - 日期格式非法（如 `from=abc`）：Spring 参数绑定失败 → `GlobalExceptionHandler` 返回 HTTP 400 错误页“请求参数有误 / 请求参数格式不正确，请返回上一页检查后重试。”；
  - `from > to`：页面不报 400，而是提示“开始日期不能晚于结束日期，已恢复显示本月数据”，并自动按默认本月区间重新统计（这是页面级的友好恢复，测试 T8-05）。
- 时间边界统一为半开区间：`业务时间 >= from 00:00:00 AND 业务时间 < (to+1天) 00:00:00`，这样 `to` 当天的所有单据（含 23:59:59）都被包含且不遗漏。

#### 3.5.2 汇总指标与口径

| 页面指标 | 计算方式（SQL） | 说明 |
| --- | --- | --- |
| 入库单数 / 入库总量 | `COUNT(DISTINCT o.inbound_id)`、`SUM(d.inbound_quantity)` | 期间内入库单数、所有商品数量合计 |
| 出库单数 / 出库总量 | 对出库主表、明细表同理 | 同上 |
| 期间净入库量 | 入库总量 − 出库总量 | 可为负数 |
| 参考入库金额 | `SUM(d.inbound_quantity * COALESCE(d.unit_price, p.unit_price))` | 仅作参考，不作财务核算；明细单价为空时回退商品参考单价 |
| 商品总数 / 启用商品 / 低库存预警 | 实时查询 `product`（不按期间过滤） | 页面标注“实时”徽标；低库存口径同 M4 |

> 统计页明确提示：数量列是不同计量单位（瓶/支/包/卷）的数值合计，仅作业务概览；跨商品比较严格来说没有物理意义，因此系统同时提供按商品和按分类的明细统计。

#### 3.5.3 商品明细、分类汇总与排行

- **商品出入库明细统计**：对每个商品分别用独立子查询聚合期间入库量、入库参考金额、出库量，再关联商品表带出当前库存、安全库存、状态；一个商品一行，按 `inbound_qty DESC, outbound_qty DESC, product_code ASC` 排序。当前库存与状态是实时值，与期间无关。
- **分类出入库汇总**：入库、出库各自先在子查询中按 `category_id` 聚合，再与 `product_category` 左连接，每个分类一行；净变化量 = 分类入库量 − 分类出库量。
- **避免行数放大的关键**：如果把入库明细和出库明细直接连接后再 SUM，一个商品在期间内有 m 条入库明细和 n 条出库明细时会产出 m×n 行，入库数量和金额被重复计算 n 倍，出库数量被重复计算 m 倍。因此入库与出库必须各自独立聚合后再按商品/分类关联。商品明细和分类汇总都遵循这一原则；测试 T8-07、T8-08 用 SQL 单独计算核对一致。
- **入库量排行（按商品）**：按商品明细顺序（即入库量降序）展示 `inboundQty > 0` 的商品；条宽 `inboundPct = round(inboundQty / maxInboundQty × 100)`，最大项 100%，正数最小 1%（避免极小值看不见），0 显示 0。
- **出库量排行（按商品）**：出库排行**单独按期间出库量降序排序**（`outboundRanking`，出库量相同按入库量降序、编码升序），条宽同样相对 `maxOutboundQty` 计算，最大项 100%，正数最小 1%。
- 期间没有入库/出库时，对应图表区显示空状态：“暂无入库数据 / 暂无出库数据”。

`StatsController` 中出库排行排序（节选）：

```java
List<ProductStatRow> outboundRanking = productStats.stream()
        .filter(r -> r.getOutboundQty() != null && r.getOutboundQty().signum() > 0)
        .sorted(Comparator.comparing(ProductStatRow::getOutboundQty).reversed()
                .thenComparing(ProductStatRow::getInboundQty, Comparator.reverseOrder())
                .thenComparing(ProductStatRow::getProductCode))
        .toList();
```

---

## 4. 表示层与交互实现

### 4.1 页面结构与模板复用

- `fragments.html` 定义公共 `<head>`、顶部导航栏、页脚与脚本引入片段；除登录页和错误页外，各业务页面通过 `th:replace` 复用导航，导航根据 `loginUser.role` 控制菜单显示。
- 所有页面采用统一的“页头 + 操作按钮 + 信息提示条 + 卡片式表格/表单”风格（`app.css` 中定义 CSS 变量、配色、表格、徽标、条形图、错误/成功提示、打印友好等样式），中文界面，无需联网加载任何外部字体或脚本。
- 登录页显示演示账号（课程实训环境）：`admin / Admin@123`、`operator / Operator@123`、`viewer / Viewer@123`，方便验收。
- 列表页不使用分页（当前数据规模适合一页展示）；商品列表、库存列表和预警页显示记录条数或“没有符合条件的记录”空状态。

### 4.2 表单明细行交互（`order-form.js`）

入库/出库单需要支持“添加一行商品”“删除某行”“重新编号并重排表单字段下标”。实现要点：

- 表单字段命名为 `details[i].productId`、`details[i].quantity`、`details[i].unitPrice`，与 `InboundForm.details` / `OutboundForm.details` 列表绑定。
- 模板行放在 `<template id="detailRowTemplate">` 中，新增行时用 `__INDEX__` 占位替换成当前行下标后插入；每次插入/删除后调用 `reindex()`，把 `.row-no` 行号重写为 `1..n`，并把所有字段名 `details[旧下标]` 改为 `details[当前下标]`，保证 Spring 绑定不出现下标空洞。
- 出库表单的商品 `<option>` 带 `data-stock`、`data-unit` 属性；选择商品后 `updateStockHint(row)` 显示“当前库存：X 单位”提示（仅作辅助，最终以数据库条件更新为准）。
- 提交前再次调用 `reindex()`，防止用户删除中间行后出现 `details[0]`、`details[2]` 的空洞导致后半行丢失绑定。
- 规范提示：即使前端脚本被禁用或用户篡改前端，服务端 `InboundService/OutboundService` 仍会重新校验全部明细并执行事务。

### 4.3 统一异常与错误页

| 场景 | 异常 | HTTP 状态 | 页面标题 / 提示 |
| --- | --- | --- | --- |
| 角色无权限（含直接输入 URL、越权 POST） | `ForbiddenException` | 403 | 无访问权限 / 当前账号（角色名）没有访问该功能的权限 |
| 记录不存在（用户、分类、商品、入库单、出库单） | `NotFoundException` | 404 | 资源不存在 / 对应“XX不存在（编号 X）” |
| URL 不存在 | `NoResourceFoundException` | 404 | 页面不存在 / 您访问的页面不存在或已被移除。 |
| 参数类型错误、缺少必填参数、绑定失败 | 绑定异常 | 400 | 请求参数有误 / 请求参数格式不正确，请返回上一页检查后重试。 |
| 未预期异常 | `Exception` | 500 | 系统内部错误 / 系统处理请求时发生错误，请稍后重试或联系管理员。 |

- 业务校验失败（如库存不足、编码重复、密码太短）**不是** 500：Service 抛 `BusinessException`，Controller 捕获后回到表单/列表并用红色 `.alert-error` 展示，HTTP 状态 200（校验失败重新渲染表单）或 302 + Flash（重定向后提示）。
- 错误页 `error.html` 为独立页面，提供“返回工作台 / 前往登录页”按钮；E2E-22/24、T2-16、T3-08、T4-14、T5-14、T6-15、T8-06 覆盖 403/404/400 各类错误页。

### 4.4 静态资源与可访问性细节

- 页面宽度自适应，截图使用 1440×900 视口；表单控件使用 `<label for>` 与控件 id 关联，按钮有明确文本。
- 不使用任何外部 CDN（离线可用）；表格数字列右对齐，使用等宽字体展示单号与编码。
- 危险操作（删除分类/商品）采用带 `onsubmit="return confirm('...')"` 的表单 POST 提交，避免 GET 请求产生副作用。

---

## 5. 设计基线到代码实现的对照

| 设计基线（详细设计 / 上下文） | 代码落点 | 验证证据 |
| --- | --- | --- |
| 三层架构 | controller（表示）/ service（业务）/ repository（数据访问） | 包结构、请求链路；全部功能测试 |
| 5 个功能模块 M1～M5 | 每个模块一组 Controller+Service+Repository+页面 | 功能测试按 T1～T8 对应 M1～M5 |
| 7 张表；主表与明细分离 | 7 个模型/表映射；`Order` 与 `Detail` 分表读写 | T9-03 最终记录数；T5/T6 详情 |
| 库存只在 `product.stock_quantity` | 全工程只有 `ProductRepository.increaseStock` / `decreaseStock` 两条 SQL 修改库存 | 源码检索；T4-08/T4-15；T9-01 对账 |
| 入库/出库与库存更新同一事务 | `InboundService.create`、`OutboundService.create` 上的 `@Transactional` | T5 失败用例不产生单据；T6-05 多行回滚；E2E-11 |
| 出库条件原子更新 + 检查受影响行数 | `decreaseStock` 的 `WHERE product_status=1 AND stock_quantity >= ?` + `rows != 1` 分支 | T6-03/04/05；T6-16/17 并发出库 |
| 密码不保存明文 | bcrypt 哈希；`sys_user.password_hash` 为 60 字符 `$2b$12$`（种子）/`$2a$12$`（程序生成） | T2-01/T2-12/T2-17；演示账号登录 |
| 角色在服务端校验 | `AuthInterceptor` + `@RequireRole` + `GlobalExceptionHandler` | T1-05/06/07；E2E-21/22；viewer 403 |
| 停用商品不参与业务和预警 | 下拉只列启用；Service 校验；预警 SQL 限定启用 | T4-11/12、T5-09、T6-06、T7-07 |
| 商品有业务记录不物理删除 | `ProductService.delete` 先查明细记录与库存；外键 RESTRICT 兜底 | T4-09/T4-10 |
| 分类有商品时不能删除 | `CategoryService.delete` 计数校验；外键 RESTRICT 兜底 | T3-04/T3-05 |
| 低库存不单独建预警表 | `ProductRepository.findLowStock` 实时查询 + `GlobalModelAdvice` 角标 | T5-03/16、T6-18、T7-06/07 |
| 统计口径：先分别聚合再关联，避免行数放大 | `StatsRepository.productStats / categoryStats` 子查询结构 | T8-07、T8-08 与独立 SQL 核对 |
| 统计默认本月 1 日至今天、全部时间、倒置提示 | `StatsController` 区间处理 + 模板快捷按钮 | T8-01/02/05/06/10/11/12 |
| 经办人由服务端从登录用户取 | `InboundController/OutboundController` 从 Session 取 `userId` 传给 Service | T5-02、T6-01 |
| 错误页统一、友好提示 | `GlobalExceptionHandler` + `error.html`；表单内 `.alert-error` | T1-02/03、T2-11、T6-03、T8-06、E2E-24 |

---

## 6. 开发实施过程

### 6.1 实施步骤

1. **环境准备**：确认 JDK 21、Maven 3.9.9 可用；在当前机器的临时目录启动 MySQL 8.0.46（端口 3307，socket `/tmp/dnims_mysql/mysql.sock`），执行 `04_数据库实施/sql/01_schema.sql` 与 `04_数据库实施/sql/02_seed_data.sql`，保持与第四阶段验收一致的 7 张表和演示数据。
   - 由于 Maven Central 下载速度只有约 85 KB/s，配置 `~/.m2/settings.xml` 使用阿里云镜像源，依赖下载速度提升到约 1 MB/s，构建得以在合理时间完成。
2. **搭建工程骨架**：手工建立 Maven 工程 `07_源代码/dnims-web`，编写 `pom.xml`（Spring Boot 3.3.5 parent；web、thymeleaf、jdbc、mysql-connector-j、spring-security-crypto、test 依赖）和 `application.properties`（HikariCP 连接池、环境变量覆盖、ISO 日期时间绑定、关闭白页）。
3. **公共层与配置层**：先写 `common`（业务/403/404 异常、角色常量、`@RequireRole`、`Validators`）与 `config`（`AuthInterceptor`、`GlobalExceptionHandler`、`GlobalModelAdvice`、`SecurityBeansConfig`、`WebConfig`），把“登录后才能访问、角色不足返回 403、错误统一渲染”定下来。
4. **数据访问层**：逐一实现 6 个 Repository（User、Category、Product、Inbound、Outbound、Stats）。所有 SQL 使用 `?` 占位符传入参数；INSERT 使用 `GeneratedKeyHolder` 取回自增主键；查询通过 `RowMapper` 映射到模型；统计 SQL 按“入库、出库分别聚合再关联”的原则编写。
5. **业务层**：实现 9 个 Service。重点是：
   - `AuthService`：bcrypt 校验、停用判断、统一错误提示；
   - `UserService`：用户名/密码策略、用户名只读、当前管理员与最后管理员保护；
   - `CategoryService` / `ProductService`：唯一性、分类存在性、删除护栏、初始库存与库存隔离；
   - `InboundService` / `OutboundService`：事务、行号提示、条件更新、回滚；
   - `OrderNoService`：按日流水号；
   - `InventoryService` / `StatsService`：查询、预警、时间区间校验、条形图百分比、出库排行排序。
6. **控制器层**：实现 9 个 Controller，负责参数绑定、调用 Service、成功后的 PRG 重定向（`RedirectAttributes` Flash 消息）、失败时的回显与错误提示、从 Session 取当前用户。
7. **页面模板与静态资源**：编写 19 个 Thymeleaf 模板与 `app.css`、`order-form.js`；登录页、工作台、各模块列表/表单/详情、库存查询/预警、统计分析、错误页。
8. **构建与冒烟测试**：`mvn -B -DskipTests package` 生成可执行 JAR；以环境变量指定 3307 数据库启动应用；用 curl/requests 检查登录、20 个 GET 路由（均返回 200 且标题正确）、未知路径 404、三种角色登录与权限拦截、手工验证入库/出库/预警/统计页面。
9. **自动化验收**：编写并运行 `05_程序实现与测试/test-evidence/functional_test.py`（106 项：HTTP 请求 + mysql 客户端核对数据库）和 `05_程序实现与测试/test-evidence/browser_e2e.py`（Chrome Headless + CDP，44 项 + 20 张截图）。执行全量回归。
10. **缺陷修复与复测**：根据浏览器 E2E 截图检查发现 2 个界面问题并修复（见 6.2），重新打包、重启、重跑 106 + 44 项全部通过，再生成最终截图与测试证据。

### 6.2 遇到的问题与解决

| 问题 | 原因 | 解决方法 |
| --- | --- | --- |
| Maven Central 下载依赖极慢（约 85 KB/s），`archive.apache.org` 下载 Maven 发行包卡住 | 到官方源网络慢/不稳定 | 使用已下载的 Maven 3.9.9；在 `~/.m2/settings.xml` 配置阿里云 Maven 镜像，依赖下载约 1 MB/s |
| 本机 3306 的 MySQL 不便改动，无法保证与课程环境一致 | 机器环境限制 | 在 `/tmp/dnims_mysql` 用独立数据目录启动 MySQL 8.0.46 实例（端口 3307、socket 文件）；通过 `DNIMS_DB_URL` 环境变量让应用连接，无需改代码 |
| 统计页“出库量排行（按商品）”条形图不是按出库量降序（抽纸 65 排在湿巾 70 前面，条宽先 93% 后 100%） | 出库排行直接复用按入库量排序的 `productStats` 列表，只按 `outboundQty > 0` 过滤 | `StatsController` 增加 `outboundRanking`：单独按 `outboundQty DESC, inboundQty DESC, productCode ASC` 排序；模板出库图改为遍历 `outboundRanking`；T8-09 增加出库条宽非递增断言；重跑全部测试通过 |
| 出库表单点击“添加一行商品”后，新行行号显示为“1”而不是“2” | `order-form.js` 的 `addRow()` 插入模板行后没有调用 `reindex()`，行号只在删除行时重排 | `addRow()` 插入后立即调用 `reindex()`；浏览器 E2E 增加行号断言（`['1','2']`），截图复核通过 |
| 浏览器 E2E 登录页检查失败，页面实际跳到工作台 | 测试脚本复用了上一轮登录后残留的 Cookie，`/login` 对已登录用户重定向到 `/` | 脚本在登录/退出后和下轮开始前清理浏览器 Cookie（`Network.clearBrowserCookies`）；403/404 独立错误页没有退出按钮，退出前先回工作台——均为测试脚本问题，不是应用缺陷 |
| 校验失败时页面 HTTP 状态与提示位置不统一 | 不同场景有“回显表单（200）”与“重定向后 Flash（302）”两种模式 | 明确约定：表单校验错误由 Controller 捕获并回显（200，保留输入）；删除/编辑/重置等操作结果用 Flash 重定向展示；全局异常统一走 `error.html` |
| 直接访问 `?from=abc` 统计页时若不做处理可能 500 | Spring 日期绑定失败抛 `MethodArgumentTypeMismatchException` | `GlobalExceptionHandler` 将该类绑定异常统一映射为 400“请求参数有误”错误页 |
| 出库/入库时间为空 | 页面 `datetime-local` 可能提交空字符串，`@DateTimeFormat` 绑定得到 `null` | Service 首先判断 `inboundTime/outboundTime == null` 并提示“请选择入库时间/出库时间”；测试同时接受绑定错误或业务提示 |

### 6.3 构建与运行

> 详细的环境准备、数据库初始化和所有页面操作步骤见《05_程序实现与测试/03_用户操作手册.md》，这里仅给出核心命令。

```bash
# 1) 构建可执行 JAR
cd /home/jeson/DNIMS/07_源代码/dnims-web
JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 \
  /tmp/apache-maven-3.9.9/bin/mvn -B -DskipTests package

# 2) 初始化数据库（先确保 MySQL 已启动；会用 01 脚本重建 7 张表）
cd /home/jeson/DNIMS/04_数据库实施/sql
mysql --default-character-set=utf8mb4 --socket=/tmp/dnims_mysql/mysql.sock -uroot < 01_schema.sql
mysql --default-character-set=utf8mb4 --socket=/tmp/dnims_mysql/mysql.sock -uroot < 02_seed_data.sql

# 3) 启动应用（本机验收使用 3307 端口的 MySQL）
cd /home/jeson/DNIMS/07_源代码/dnims-web
nohup env JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 \
  DNIMS_DB_URL='jdbc:mysql://127.0.0.1:3307/dnims?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true' \
  DNIMS_DB_USER=root DNIMS_DB_PASSWORD= DNIMS_PORT=8080 \
  /usr/lib/jvm/java-21-openjdk-amd64/bin/java -jar target/dnims-web.jar > /tmp/dnims_app.log 2>&1 &

# 4) 浏览器访问
# http://127.0.0.1:8080/login
```

> 如果 MySQL 使用默认的 3306 端口，只需在启动时设置 `DNIMS_DB_URL='jdbc:mysql://127.0.0.1:3306/dnims?...'`（或使用 `application.properties` 中的默认值）并确保对应端口和账号密码正确。

---

## 7. 实现结果验证

### 7.1 构建与运行

- `mvn -B -DskipTests package`：**BUILD SUCCESS**，产物 `target/dnims-web.jar` 约 25.3 MB。
- 应用启动日志：HikariCP 连接池连接 `127.0.0.1:3307/dnims` 成功，应用监听 8080 端口。
- 全量验收期间 `/tmp/dnims_app.log` 中 `ERROR`/`Exception` 计数为 **0**（预期业务校验错误不会打印为系统错误）。

### 7.2 自动化功能/权限/事务/统计验收（106 项，全部通过）

脚本：`05_程序实现与测试/test-evidence/functional_test.py`；结果：`05_程序实现与测试/test-evidence/functional_results.md`（全部 106 行预期/实际/结论）、`functional_results.json`。  
执行方式：每次运行先导入 `01_schema.sql` + `02_seed_data.sql` 重置数据库，再通过真实 HTTP 请求访问运行中的应用，并用 mysql 客户端查询数据库核对实际行数、字段值、密码哈希、库存与统计结果。最终运行时间：2026-12-25 23:57:37。

| 测试组 | 模块 | 用例数 | 通过 | 主要验证内容 |
| --- | --- | --- | --- | --- |
| T1 | 登录认证与访问控制 | 10 | 10 | 未登录重定向、错误密码/不存在用户统一提示、三角色登录、操作员/查询人员越权 403、登录前保存目标地址、退出登录、会话固定防护 |
| T2 | 用户管理 | 16 | 16 | 新增用户与 bcrypt 哈希、重复用户名、密码策略、姓名与用户名格式、篡改 username 无效、当前管理员不能停用/降级、重置密码（不一致/成功/旧密码失效）、停用后已有会话立即失效、停用用户无法登录、404、全部密码哈希格式 |
| T3 | 商品分类 | 8 | 8 | 新增、重名拒绝、编辑、删除空分类、删除被引用分类拒绝（提示含商品数）、空白名称、说明超长、列表关联商品数与 404 |
| T4 | 商品资料 | 15 | 15 | 初始库存固定 0（新增 P014 洗手液）、编码重复/非法、名称空白、负单价、三位小数、非法分类被拒、编辑 P014 不改库存（改为抑菌洗手液）、有业务记录商品（洗衣液）删除被拒、删除无业务新商品 P014 成功、新增停用商品 P015、停用商品不出现在入库下拉、按状态/关键词/分类筛选、404、编辑页无库存输入框 |
| T5 | 入库业务 | 16（含 2 项预警联动） | 16 | 单行入库事务、操作员多行（同商品两行、空单价、空行忽略、经办人取登录用户）、自动流水号 001/002/003、空备注 NULL、各类校验失败（数量 0/三位小数/未选商品/未填数量/全空行/停用商品/时间为空/时间格式非法/备注超长）均不生成单据、列表按单号前缀与日期筛选、日期倒置提示、404、入库后预警自动移除 |
| T6 | 出库业务 | 18（含 1 项预警联动） | 18 | 操作员出库单事务、多行同商品拆分、库存不足精确提示且整单回滚、边界“等于全部库存”清零、多行第 2 行不足回滚第 1 行扣减、停用/数量 0/三位小数/未选商品/未填数量/全空行/时间非法/时间缺失均拒绝、列表查询与日期倒置、404、**两组并发出库（30 出 20×2、50 出 30×2）均恰好 1 成功 1 不足**、出库后预警实时更新（P013 缺口 8.00 排第一，预警 10 种） |
| T7 | 库存查询与预警 | 7 | 7 | 默认 14 种商品与角标 10、关键词/分类/状态筛选、仅看低库存集合、库存升降序与非法排序回退、预警顺序与 SQL 一致、停用商品不参与预警且页面显示“停用 · 不参与预警” |
| T8 | 统计分析 | 13 | 13 | 默认本月区间、整月/单日汇总与 SQL 一致、无数据区间空状态、日期倒置提示并恢复默认、非法日期 400、商品明细与分类汇总逐项对账、条形图条数与条宽（最大 100%、正数最小 1%，入库/出库均非递增）、仅出库日/仅入库日/全部时间区间、viewer 可访问统计页 |
| T9 | 数据一致性 | 3 | 3 | 库存对账不一致商品数 = 0、无负库存/无孤立明细/无空入库单、最终 7 张表记录数 |
| **合计** | — | **106** | **106** | 失败 0 |

关键实际结果摘录：

- T5-01：`IN20261225001` 入库 P005 数量 10、单价 6.50，明细 `10.00/6.50`，P005 库存 `38.00 → 48.00`，详情金额 `¥65.00`。
- T5-02：操作员入库单 `IN20261225002` 共 3 条明细（P001 5.00@18.50、P001 3.00@NULL、P006 2.00@22.00），经办人 `user_id=2`，空备注为 `NULL`；P001 `15.00 → 23.00`、P006 `15.00 → 17.00`。
- T6-03：P012 库存 7.00 出库 7.01 → 提示“第 1 行：商品【保鲜膜】库存不足，当前库存 7.00 卷，本次出库 7.01 卷”，单据数、明细数不变，库存仍 7.00。
- T6-05：多行出库第 1 行 P002 出 5、第 2 行 P012 出 100 → 提示第 2 行库存不足，P002 仍 14.00、P012 仍 7.00，出库单数不变（事务回滚恢复第 1 行扣减）。
- T6-16：P007 库存 30.00，两并发各出 20.00 → 成功 1、库存不足 1；库存 `30.00 → 10.00`；出库单 +1。
- T6-17：P010 库存 50.00，两并发各出 30.00 → 成功 1、库存不足 1；库存 `50.00 → 20.00`；出库单 +1。
- T8-02（2026-12-01～2026-12-31）：页面与 SQL 一致——入库 5 单/670.00、出库 7 单/443.50、净 226.50、参考入库金额 ¥7173.20、商品 14/启用 13、低库存预警 10。
- T8-03（2026-12-25 单日）：入库 3 单/50.00、出库 5 单/73.50、净 -23.50、参考入库金额 ¥501.20。
- T8-10（2026-12-10，仅出库无入库）：入库 0 单/¥0.00，出库 1 单/196.00，净 -196.00；入库区显示“暂无入库数据”。
- T8-11（2026-12-05，仅入库无出库）：入库 1 单/320.00、参考金额 ¥3997.00，出库 0 单；出库区显示“暂无出库数据”。
- T8-09 条宽：入库 `[100, 90, 90, 60, 58, 50, 40, 40, 37, 30, 30, 25, 20]`；出库 `[100, 93, 64, 61, 60, 47, 37, 36, 29, 29, 29, 26, 24]`，均非递增、最大 100、最小 20%（>1%）。
- 测试过程中曾新增 P014 洗手液并编辑为“抑菌洗手液”，随后因无业务记录且库存为 0 被删除（T4-10），并新增停用商品 P015“备用商品”（T4-11）；因此最终 14 种商品为 P001～P013 + P015，不含 P014。
- 最终密码哈希核对：用户 4 个，前缀为 `['$2b$12$', '$2b$12$', '$2b$12$', '$2a$12$']`，全部长度 60、不含任何明文密码。
- `T2` 组脚本编号为 T2-01～T2-17（其中 T2-10 与 T2-09 合并验证，共 16 项）。
- 最终数据规模：`sys_user=4`、`product_category=5`、`product=14`、`inbound_order=5`、`inbound_order_detail=18`、`outbound_order=7`、`outbound_order_detail=19`。

### 7.3 浏览器端到端验收（44 项，全部通过）与截图

脚本：`05_程序实现与测试/test-evidence/browser_e2e.py`（Chrome 158 Headless + CDP WebSocket，`Page.navigate`、`Runtime.evaluate`、`Input`/点击提交、`Emulation.setDeviceMetricsOverride`、`Page.captureScreenshot`），结果：`browser_e2e_results.md/.json`。最终运行时间：2026-12-25 23:57:45。

浏览器验收覆盖：

- 24 项 E2E 交互检查：登录页样式；管理员表单登录；库存页 14 行与低库存/停用标记；预警页 10 行且首行 P013；入库列表 5 行；入库表单默认时间、默认 1 行、启用商品下拉 14 项（13 商品 + 请选择，不含 P015）；连续加两行后删第 3 行，行号与 `details[i]` 重排；填写两行后提交（入库表单数据）；入库详情金额；出库表单选商品实时显示“当前库存：15.50 瓶 / 7.00 卷”，新增行行号 1、2；**浏览器提交“P001 出 5 + P012 出 100”两行出库单 → 第 2 行库存不足错误页，整单回滚、P001/P012 库存不变、表单回显两行与备注**；出库列表未新增单据；出库详情；商品列表 14 行含 P015 停用；商品编辑页只读库存无 `stockQuantity` 输入框；分类列表 5 行；用户列表 4 行含 zhangsan 停用；新增用户页控件；统计页 7 张卡片 + 入库/出库各 13 条条形图 + 明细；操作员导航无“用户管理”；操作员直接访问 `/users` 显示 403 错误页；查询人员只读工作台（无新增入库/出库按钮）；404 页面。
- 20 项截图校验：文件存在、宽度 1440 像素、大小 > 20 KB。

| 截图 | 页面/场景 | 尺寸(px) | 说明 |
| --- | --- | --- | --- |
| `01-login.png` | 登录页 | 1440×900 | 演示账号提示、渐变背景 |
| `02-dashboard-admin.png` | 管理员工作台 | 1440×1189 | 商品 14/预警 10、今日入出库、最近单据、预警前 6 项 |
| `03-inventory.png` | 库存查询 | 1440×1225 | 14 行，含低库存与停用标记 |
| `04-inventory-warnings.png` | 低库存预警 | 1440×983 | 10 条，按缺口降序，首行 P013 缺口 8.00 |
| `05-inbound-list.png` | 入库记录 | 1440×900 | 5 张入库单（含 3 张今日测试单） |
| `06-inbound-form-filled.png` | 新增入库单（已填两行） | 1440×900 | 行号 1/2，P004 牙膏 20×12.80、P011 垃圾袋 15×5.00 |
| `07-inbound-detail.png` | 入库单详情 IN20261225002 | 1440×900 | 经办人库存操作员，明细 3 行与金额 |
| `08-outbound-form-filled.png` | 新增出库单（已填两行） | 1440×975 | P001 库存提示 15.50 瓶、P012 提示 7.00 卷，行号 1/2 |
| `09-outbound-insufficient-error.png` | 出库单库存不足回滚 | 1440×1037 | 顶部红色错误条，两行明细与备注回显 |
| `10-outbound-list.png` | 出库记录 | 1440×900 | 7 张出库单，失败提交未生成单据 |
| `11-outbound-detail.png` | 出库单详情 OUT20261225002 | 1440×900 | 3 条明细、合计 8.00、经办人系统管理员 |
| `12-products.png` | 商品资料 | 1440×1240 | 14 种商品（含停用 P015），筛选区与低库存徽标 |
| `13-product-edit.png` | 商品编辑 | 1440×900 | 当前库存只读提示，无库存输入框 |
| `14-categories.png` | 商品分类 | 1440×900 | 5 个分类及关联商品数 |
| `15-users.png` | 用户管理 | 1440×900 | 4 个用户，zhangsan 停用 |
| `16-user-new.png` | 新增用户 | 1440×900 | 初始密码/确认密码/角色/状态控件与 bcrypt 说明 |
| `17-stats.png` | 统计分析（2026-12-01～12-31） | 1440×2393 | 7 张统计卡片、出入库排行条形图、分类汇总、商品明细 |
| `18-operator-403.png` | 操作员访问 `/users` 被拒 | 1440×900 | 自定义 403 页面“当前账号（库存操作员）没有访问该功能的权限” |
| `19-viewer-dashboard.png` | 查询人员只读工作台 | 1440×1189 | 只读查询账号提示，无新增按钮 |
| `20-404.png` | 不存在页面 | 1440×900 | 自定义 404 “页面不存在” |

> 截图与最终测试运行使用同一数据库状态（判分/答辩时可直接按上述顺序展示）。`05_程序实现与测试/test-evidence/functional_results.md` 含全部 106 项实际结果，`browser_e2e_results.md` 含全部 44 项实际结果。

### 7.4 一致性与安全核对（实现层）

- 库存对账（`stock = Σ入库 − Σ出库`）不一致商品数 0；无负库存；bcrypt 哈希格式 60 字符且不含任何明文密码。
- 所有 SQL 使用参数绑定；库存排序采用白名单映射，不拼接用户输入；Thymeleaf 默认 HTML 转义输出。
- 页面隐藏菜单不作为权限依据；服务端 `@RequireRole` 覆盖全部写操作与管理员页面；越权测试全部 403。
- 直接修改页面参数（`stockQuantity`、`username`、`inboundUserId` 等）不影响核心字段（由 T4-01、T4-08、T2-08 验证）。
- 应用日志无未处理异常（500 未出现）。

---

## 8. 设计边界、假设与后续扩展

### 8.1 延续的设计假设（实施前未由小组另行否决，按基线保留）

1. **保留查询人员 VIEWER 只读角色**：方便展示三角色权限矩阵；如课程版本只需管理员与操作员，隐藏 VIEWER 相关入口即可，底层不影响。
2. **数量使用 `DECIMAL(10,2)`**：兼容日用品中按重量/容量等小数计量场景（如 7.5 瓶、1.25 卷在业务上允许）；数量校验为正数且最多两位小数。
3. **同一商品允许在一张单据中出现多行**：便于演示逐行排序扣减与回滚（T6-05、E2E-11）；数据库未加 `(order_id, product_id)` 唯一约束。
4. **不实现单据撤销/作废、库存盘点调整、分类状态字段**：当前版本单据提交后不可修改或删除（保证审计痕迹）；库存变动来源只有入库与出库两类，后续如需要盘点可增加盘点单表并复用同一事务模型。
5. **单仓库**：不包含多仓库、批次、保质期、采购销售、财务核算、第三方 ERP 集成。

### 8.2 已知限制与改进方向

| 限制 | 说明 | 后续改进 |
| --- | --- | --- |
| 单号生成依赖单实例 `synchronized` | 多实例部署时同一进程锁无法跨实例；数据库唯一约束仍能兜底但冲突会重试失败 | 引入号段表 `order_sequence(biz_date, prefix, next_val)` 或数据库序列，`SELECT ... FOR UPDATE` 分配 |
| 无分页 | 列表一次展示全部记录，当前 14 种商品/少量单据足够；数据量大时页面会变长 | 列表查询增加 `LIMIT/OFFSET` 与分页组件 |
| 无 CSRF 令牌 | 依赖 Session Cookie（未设置 `SameSite` 属性）与 POST 操作；课程内网演示可接受 | 启用 `SameSite=Lax/Strict` 或增加一次性 CSRF Token 隐藏域并在拦截器校验 |
| 无完整 Spring Security | 登录、会话、权限为自研轻量实现，够用但功能不如成熟框架（如记住我、并发会话控制） | 如需更严格安全要求可迁移到 Spring Security 标准过滤器链 |
| 商品关键词前缀匹配 | 采用 `LIKE 'keyword%'` 以配合索引；不能按名称中间任意字符搜索 | 如需全文模糊搜索，可使用 `LIKE '%keyword%'` 或全文索引（需评估 EXPLAIN） |
| 统计数量合计跨单位 | 不同计量单位数量直接相加只作概览，页面已注明 | 需要更严谨时只展示分商品/分分类统计或加入单位换算 |
| 自动测试依赖外部 MySQL 与 Chrome | 测试脚本要求应用与数据库已启动（见操作手册） | CI 环境可用 Testcontainers 启动 MySQL，前端测试可接入 Selenium/Playwright |

### 8.3 相比第四阶段的增量

- 第四阶段验证了“SQL 能正确执行、约束能拦住非法数据、事务 SQL 可回滚”；本阶段让这些能力在真实业务请求中生效：入库/出库表单提交 → Java 事务 → 同一套 SQL；越权、重复、库存不足、停用等场景从“SQL 负向测试”升级为“HTTP 端到端验收”。
- 第四阶段 24/24 正向检查 + 10 项负向约束测试仍完全有效（数据库结构未改动），本阶段 106 + 44 项新增验收全部通过。

---

## 9. 答辩讲解要点（第五阶段补充）

答辩时建议按“一个核心问题 + 两条主线”讲实现：

1. **核心问题**：如何在 Web 程序里保证“库存永远不出现负数、单据和库存永远一致”？
2. **主线一（写入一致性）**：
   - 入库：Service `@Transactional` 包住“写主表 → 写明细 → 增加库存”，失败全部回滚；
   - 出库：条件 `UPDATE ... WHERE stock_quantity >= ?` 原子扣减 + 检查受影响行数，失败回滚；并发测试（30 出 20×2）证明只有一个成功；
   - 库存字段只能在 `ProductRepository.increaseStock/decreaseStock` 中被修改，商品编辑页面不提供库存输入。
3. **主线二（安全与权限）**：
   - bcrypt 哈希 + 登录后更换 Session；
   - `AuthInterceptor` 每次请求重新查库（停用立即踢出）+ `@RequireRole` 注解 + 统一 403 页面；
   - 经办人、库存、角色等敏感字段都由服务端决定，不信任页面参数。
4. **统计实现亮点**：入库、出库分别聚合再关联，避免明细直接连接的 m×n 重复求和；出库排行单独按出库量排序。
5. **演示顺序建议**（在《用户操作手册》基础上）：
   - 登录管理员 → 工作台（预警 10）→ 库存查询 → 低库存预警 → 商品资料（P015 停用、库存只读）→ 入库单列表/详情 → 出库单列表/详情 → 统计分析（本月/单日/空区间）→ 操作员登录展示无用户管理菜单与 403 → 查询人员只读工作台。
   - 若时间允许，现场演示一次“添加两行出库单，第二行库存不足，第一行库存不变”的表单提交（对应截图 08/09 与 E2E-11）。

第五阶段更完整的问答准备见《06_答辩材料/03_程序实现与测试答辩稿.md》。

---

## 10. 阶段结论

本阶段在第四阶段已验证的 7 张表 MySQL 数据库之上，完成了 Java Web 应用 `07_源代码/dnims-web` 的全部编码、构建、部署与验收：

- 采用 Java 21 + Spring Boot 3.3.5 + Thymeleaf + JdbcTemplate + HikariCP + MySQL 8.0.46，实现了 M1～M5 全部功能模块与 19 个 Thymeleaf 页面（9 个控制器、30 个请求映射）；
- 通过 bcrypt、Session 更换、拦截器 + `@RequireRole`、统一异常页实现了认证与角色权限控制；
- 通过 `@Transactional`、条件原子更新、受影响行数检查和数据库约束兜底，实现了入库/出库事务与并发防超卖；
- 通过“先聚合再关联”的统计 SQL 与实时预警查询，实现了准确的库存查询、低库存预警与统计分析；
- 自动化验收 **106/106 项通过**，浏览器端到端 **44/44 项通过**，生成 **20 张真实运行截图**，应用日志无未处理异常；库存对账不一致 0、负库存 0。

至此，题目7「日用品库存管理系统」的需求分析、系统设计、数据库实施、程序开发与测试验证已形成完整闭环，可用于课程提交与小组答辩。
