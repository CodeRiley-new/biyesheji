# 老年社区上门体检预约管理系统

> 基于 **Spring Boot 3 + Vue 3** 的社区老年人上门体检预约管理平台。
> 业务功能已完整实现：**11 张基础业务表 + 5 张 AI 助手表（共 16 张表）/ 166 个基础字段 / 13 个基础业务模块 + AI 助手模块 / 60+ 接口 / 11 个前端业务页面**，
> 接口与 AI 助手经自动化断言 / 单元测试实测通过。

---

## 一、项目简介

系统面向社区老年人上门体检服务，支持四类角色：

| 角色编码 | 角色名称 | 典型职责 |
| --- | --- | --- |
| `ELDER` | 老人 / 家属 | 提交预约、查看体检报告、评价服务 |
| `DOCTOR` | 医护人员 | 接单、上门体检、录入报告 |
| `COMMUNITY_ADMIN` | 社区管理员 | 派单、管理老人档案/套餐/项目/排班 |
| `SYS_ADMIN` | 系统管理员 | 用户与系统管理 |

核心业务是**预约管理**，包含预约状态流转、派单、体检报告、健康指标跟踪与服务评价。

### 预约状态流转

```
待派单(0) ──派单──> 已派单(1) ──接单──> 已接单(2) ──上门──> 体检中(3) ──提交报告──> 已完成(4)
   │                    │                    │
   └────────────────────┴────────────────────┴──────> 已取消(5)
```

> 每次状态变更都会写入 `appointment_log`，形成可回溯的操作轨迹（谁、何时、从什么状态改到什么状态、原因）。

---

## 二、数据库设计（11 张基础业务表 / 166 字段）

| # | 表名 | 字段数 | 说明 |
| --- | --- | --- | --- |
| 1 | `sys_user` | 13 | 系统用户（4 类角色） |
| 2 | `elderly` | 17 | 老人档案（含病史、失能等级） |
| 3 | `exam_package` | 12 | 体检套餐 |
| 4 | `appointment` | 18 | 预约单（核心业务表） |
| 5 | `health_record` | 21 | 体检报告（体征 + 结论） |
| 6 | `doctor_schedule` | 13 | 医护排班（含名额控制） |
| 7 | `exam_item` | 15 | 体检项目字典（可复用原子项） |
| 8 | `exam_package_item` | 9 | **套餐-项目关联表（多对多）** |
| 9 | `appointment_log` | 13 | **预约状态日志（审计轨迹）** |
| 10 | `health_metric` | 16 | **健康指标跟踪（趋势分析）** |
| 11 | `service_review` | 19 | **服务评价（评分闭环）** |

**以上为原有 11 张基础业务表，合计 166 个字段**（要求为 ≥7 张表、≥50 字段）。

> AI 助手另新增 5 张表：`ai_conversation`、`ai_message`、`ai_tool_call`、`ai_faq`、`ai_faq_embedding`，因此当前完整项目共 **16 张表**。

### 关键关系设计

```
                    ┌──────────────┐
                    │  exam_item   │  体检项目字典
                    └──────┬───────┘
                           │ N
                    ┌──────┴──────────┐
                    │ exam_package_item │  多对多中间表
                    └──────┬──────────┘
                           │ N
                    ┌──────┴───────┐
                    │ exam_package │  体检套餐
                    └──────┬───────┘
                           │ 1
   ┌──────────┐  1     N ┌─┴────────────┐  1      N ┌───────────────┐
   │ elderly  ├──────────┤  appointment ├───────────┤ health_record │
   └────┬─────┘          └───┬──────┬───┘           └───────┬───────┘
        │ 1                  │ 1    │ 1                     │ 1
        │                    │      │                       │
        │ N                  │ N    │ 1                     │ N
   ┌────┴──────────┐  ┌──────┴────┐ │  ┌──────────────┐ ┌──┴───────────┐
   │ health_metric │  │service_   │ │  │appointment_  │ │  sys_user    │
   │  (趋势分析)    │  │review     │ └──┤log (审计)    │ │ (医生/下单人) │
   └───────────────┘  └───────────┘    └──────────────┘ └──────────────┘
```

### 设计要点（答辩可讲）

1. **套餐-项目多对多**：不用「逗号分隔的字符串」存项目，而是独立的项目字典表 + 关联表。
   好处是项目可复用、可单独维护价格与参考范围、套餐内容可追溯。
2. **状态日志独立成表**：预约表只存当前状态，历史轨迹存 `appointment_log`。
   相比覆盖式更新，日志能回答「谁在什么时候把状态从 X 改成 Y、为什么」，是审计与纠纷追溯的基础。
3. **健康指标结构化**：体检报告里的血压、血糖以文本/数值混存，不便统计；
   额外沉淀 `health_metric` 后，可做「同一老人半年来收缩压变化」这类趋势分析，具备真实医疗价值。
4. **排班名额并发控制**：占用名额使用带条件的 UPDATE（`booked_count + 1 <= max_appointments`），
   数据库层面保证不会超卖，而非先查后改。
5. **逻辑删除与唯一键的冲突规避**：唯一键**不含** `deleted` 字段。
   若写成 `(package_id, item_id, deleted)`，第二次软删除会与上一次的 `deleted=1` 记录冲突
   （`Duplicate entry 'x-y-1'`）。关联表改用物理删除。

---

## 三、技术栈


### 后端
| 技术 | 版本 | 说明 |
| --- | --- | --- |
| Spring Boot | 3.3.13 | 基础框架 |
| Spring Security | 6.3.x | 认证授权（随 Boot 版本） |
| MyBatis-Plus | 3.5.17 | ORM 增强 |
| MySQL | 8.0（兼容 5.7） | 关系型数据库 |
| Redis | 7.x | 登录态缓存 |
| Knife4j / springdoc | 4.5.0 / 2.3.0 | 接口文档 |
| JJWT | 0.12.6 | JWT 签发与校验 |
| Hutool | 5.8.48 | 工具类库 |
| Lombok | 随 Boot | 简化实体代码 |
| JDK | 17 | 运行环境 |

> **为什么是 Boot 3.3.x 而不是最新版？**
> 你要求的 Knife4j 4.5.0 无法与 Spring Boot 3.5.x 共存，原因是两处**二进制不兼容**（均已实测确认）：
> 1. Knife4j 的 `Knife4jOpenApiCustomizer` 字节码中硬编码了
>    `SpringDocConfigProperties.getGroupConfigs()Ljava/util/List;`，
>    而 springdoc 自 **2.5.0** 起把该方法的返回类型从 `List` 改成了 `Set`，
>    因此 springdoc 必须 ≤ 2.4.x，只能是 **2.3.0**；
> 2. 但 springdoc 2.3.0 又调用了 `ControllerAdviceBean(Object)` 构造器，
>    该构造器在 Spring Framework 6.2（即 Boot 3.4+）中已被移除。
>
> 两个约束的交集只有 **Boot 3.3.x + springdoc 2.3.0**。
> 如果后续想升级到最新的 Boot 3.5.x，请把 `knife4j-openapi3-jakarta-spring-boot-starter`
> 换成 `org.springdoc:springdoc-openapi-starter-webmvc-ui:2.9.1`（用 Swagger UI 替代 Knife4j 界面），
> 其余代码无需改动。

### 前端
| 技术 | 说明 |
| --- | --- |
| Vue 3 | 组合式 API（`<script setup>`） |
| Vite 6 | 构建工具 / 开发服务器 |
| Element Plus | UI 组件库（中文语言包） |
| Axios | HTTP 请求（含统一拦截器） |
| Pinia | 状态管理 |
| Vue Router 4 | 路由 + 登录守卫 |

---

## 四、目录结构

```
biyesheji/
├── pom.xml                     # Maven 聚合父 POM
├── backend/                    # 后端服务
│   ├── pom.xml                 # artifactId: elder-health-exam
│   └── src/
│       ├── main/java/com/example/elderhealthexam/
│       │   ├── ElderHealthExamApplication.java   # 启动类
│       │   ├── common/         # Result、ResultCode、BusinessException、GlobalExceptionHandler
│       │   ├── config/         # Security / MybatisPlus / Redis / Swagger / Cors / WebMvc
│       │   ├── controller/     # Auth / Elderly / ExamPackage / ExamItem / Appointment
│       │   │                   #  / AppointmentLog / DoctorSchedule / HealthRecord
│       │   │                   #  / HealthMetric / ServiceReview / User / Dashboard / FileUpload
│       │   ├── dto/            # 各模块请求与查询参数
│       │   ├── entity/         # BaseEntity + 11 个实体（对应 11 张表）
│       │   ├── filter/         # JwtAuthenticationFilter、401/403 处理器
│       │   ├── mapper/         # 各实体 Mapper（继承 BaseMapper）
│       │   ├── service/        # 接口 + impl/ 实现（11 个业务服务）
│       │   ├── utils/          # JwtUtils、RedisUtils、SecurityUtils
│       │   └── vo/             # 各类返回视图对象
│       ├── main/resources/
│       │   ├── application.yml
│       │   └── db/init.sql     # 建表 + 初始化数据
│       └── test/
│           ├── java/...        # 单元测试（JWT、BCrypt、统一返回、上下文启动）
│           └── resources/flow-test.ps1   # 业务全流程自动化实测脚本（75 项断言）
└── frontend/                   # 前端工程
    ├── vite.config.js          # 含 /api 代理到 8080
    └── src/
        ├── api/                # auth.js（认证）、business.js（各业务模块）
        ├── router/             # 路由 + 登录守卫 + 角色校验
        ├── stores/             # Pinia：user store
        ├── utils/              # request.js（Axios 封装）、dict.js（字典与状态映射）
        ├── layouts/            # MainLayout（菜单由路由表自动推导并过滤角色）
        └── views/              # Login / Dashboard / Appointment / Elderly / Package /
                                #  ExamItem / Schedule / HealthRecord / HealthTrend /
                                #  Review / User / NotFound
```

---

## 五、环境准备

| 依赖 | 版本要求 | 检查命令 |
| --- | --- | --- |
| JDK | 17+ | `java -version` |
| Maven | 3.8+ | `mvn -v` |
| MySQL | 8.0（5.7 亦可） | `mysql --version` |
| Redis | 5.0+ | `redis-cli ping` → `PONG` |
| Node.js | 18+ | `node -v` |

---

## 六、启动步骤

### 1. 初始化数据库

```bash
mysql -uroot -p < backend/src/main/resources/db/init.sql
```

脚本会自动创建数据库 `elder_health_exam`、6 张业务表，并写入测试数据。

> 也可用 Navicat / DataGrip 打开 `init.sql` 直接执行。

### 2. 修改数据库与 Redis 连接信息

编辑 `backend/src/main/resources/application.yml`，按实际环境修改：

```yaml
spring:
  datasource:
    username: root
    password: wasd123456  # ← 本机 MySQL 5.7 的 root 密码，换环境时改成你的
  data:
    redis:
      host: localhost
      port: 6379
      password: ''        # ← Redis 有密码时填写
```

> 当前 `application.yml` 已按本机 MySQL 实测密码配置好，可直接启动。
> 若你的环境密码不同，改上面这行或用下面的环境变量覆盖即可。

也可以不改配置文件，直接用环境变量覆盖：

```bash
# Windows PowerShell
$env:MYSQL_PASSWORD="你的密码"
$env:REDIS_PASSWORD="你的Redis密码"
```

支持的变量：`MYSQL_HOST`、`MYSQL_PORT`、`MYSQL_DB`、`MYSQL_USER`、`MYSQL_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_DB`、`REDIS_PASSWORD`、`JWT_SECRET`、`JWT_EXPIRE`。

### 3. 启动后端

```bash
# 在项目根目录
mvn -pl backend spring-boot:run

# 或进入 backend 目录
cd backend
mvn spring-boot:run
```

启动成功后控制台会打印访问地址。默认端口 **8080**。

打包运行：

```bash
mvn clean package -DskipTests
java -jar backend/target/elder-health-exam-1.0.0.jar
```

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev
```

浏览器访问 **http://localhost:5173**，使用测试账号登录。

---

## 七、测试账号

`init.sql` 已内置 4 个账号，**密码统一为 `123456`**：

| 用户名 | 密码 | 角色 |
| --- | --- | --- |
| `admin` | `123456` | 系统管理员 |
| `community` | `123456` | 社区管理员 |
| `doctor` | `123456` | 医护人员 |
| `elder` | `123456` | 老人 / 家属 |

> 密码在数据库中以 **BCrypt** 密文存储，登录时由 `PasswordEncoder.matches()` 校验。

---

## 八、接口文档

后端启动后可直接访问：

| 文档 | 地址 |
| --- | --- |
| Knife4j（推荐） | http://localhost:8080/doc.html |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |

**调试需登录的接口：** 先调用 `POST /api/auth/login` 拿到 token，点击文档右上角 **Authorize** 填入 token 即可。

---

## 九、接口清单

系统共 9 个模块、40+ 个接口，全部已实现并通过实测（见第十节）。

### 1. 认证 `/api/auth`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/auth/health` | 公开 | 健康检查 |
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT |
| POST | `/api/auth/register` | 公开 | 注册 |
| GET | `/api/auth/me` | 登录 | 当前登录用户信息 |
| POST | `/api/auth/logout` | 登录 | 退出登录（清 Redis 登录态） |

### 2. 老人档案 `/api/elderly`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/elderly/page` | 登录 | 分页查询（老人仅见自己名下） |
| GET | `/api/elderly/mine` | 登录 | 我名下的档案 |
| GET | `/api/elderly/{id}` | 登录 | 详情（含年龄、预约次数） |
| POST | `/api/elderly` | 登录 | 新增（老人自动绑定本人账号） |
| PUT | `/api/elderly` | 登录 | 修改 |
| DELETE | `/api/elderly/{id}` | 管理员 | 删除（有未完成预约时拒绝） |
| PUT | `/api/elderly/{id}/owner` | 管理员 | **变更档案归属账号**（不传 userId 表示解绑，用于纠正错误绑定） |

### 3. 体检套餐 `/api/package`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/package/page` | 登录 | 分页查询 |
| GET | `/api/package/enabled` | 登录 | 启用中的套餐（供下单选择） |
| GET | `/api/package/{id}` | 登录 | 详情 |
| GET | `/api/package/{id}/with-items` | 登录 | **详情含结构化项目清单**（含单项累加价） |
| GET | `/api/package/{id}/items` | 登录 | 套餐包含的项目清单 |
| PUT | `/api/package/{id}/items` | 管理员 | **设置套餐包含的项目**（原子重建关联） |
| POST | `/api/package` | 管理员 | 新增（可同时传 `itemIds`） |
| PUT | `/api/package` | 管理员 | 修改 |
| PUT | `/api/package/{id}/status` | 管理员 | 启用 / 停用 |
| DELETE | `/api/package/{id}` | 管理员 | 删除（被引用时拒绝，建议停用） |

### 3.1 体检项目 `/api/exam-item`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/exam-item/page` | 登录 | 分页查询（可按分类/状态/是否空腹过滤） |
| GET | `/api/exam-item/enabled` | 登录 | 启用中的项目（套餐配置时选择） |
| GET | `/api/exam-item/{id}` | 登录 | 详情 |
| POST | `/api/exam-item` | 管理员 | 新增（编码可自动生成） |
| PUT | `/api/exam-item` | 管理员 | 修改 |
| PUT | `/api/exam-item/{id}/status` | 管理员 | 启用 / 停用 |
| DELETE | `/api/exam-item/{id}` | 管理员 | 删除（被套餐引用时拒绝） |

### 4. 预约管理 `/api/appointment`（核心）

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/appointment/page` | 登录 | 分页查询（按角色限定范围） |
| GET | `/api/appointment/{id}` | 登录 | 详情 |
| POST | `/api/appointment` | 登录 | 提交预约 |
| PUT | `/api/appointment` | 登录 | 修改（仅待派单） |
| POST | `/api/appointment/{id}/cancel` | 登录 | 取消（见下方规则） |
| POST | `/api/appointment/{id}/dispatch` | 管理员 | 派单 / 改派（校验排班与名额） |
| POST | `/api/appointment/{id}/accept` | 医护人员 | 接单 |
| POST | `/api/appointment/{id}/start` | 医护人员 | 开始体检 |
| POST | `/api/appointment/{id}/finish` | 医护人员 | 完成（需先有报告） |

**状态机**（非法流转会被拒绝）：

```
待派单(0) ──派单──> 已派单(1) ──接单──> 已接单(2) ──开始体检──> 体检中(3) ──提交报告──> 已完成(4)
   │                    │                    │
   └────────────────────┴────────────────────┴──────> 已取消(5)
```

已完成(4) 与 已取消(5) 为**终态**，不允许再流转。

### 5. 医护排班 `/api/schedule`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/schedule/page` | 登录 | 分页（医生仅见本人） |
| GET | `/api/schedule/by-date` | 登录 | 查某天可预约班次（派单时用） |
| POST | `/api/schedule` | 管理员 | 新增（时间不可重叠） |
| PUT | `/api/schedule` | 管理员 | 修改（最大接单数≥已接单数） |
| DELETE | `/api/schedule/{id}` | 管理员 | 删除（有占用时拒绝） |

### 6. 体检报告 `/api/health-record`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/health-record/page` | 登录 | 分页（按角色限定范围） |
| GET | `/api/health-record/{id}` | 登录 | 详情 |
| GET | `/api/health-record/by-appointment/{id}` | 登录 | 按预约查报告 |
| POST | `/api/health-record` | 医护人员 | 提交报告（自动完成预约、自动算 BMI） |
| PUT | `/api/health-record` | 医护人员 | 修改报告 |

### 6.1 预约状态日志 `/api/appointment-log`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/appointment-log/{appointmentId}` | 登录 | **查询预约单完整状态流转轨迹**（谁/何时/从X到Y/原因） |

> 日志由状态机在「提交、派单、改派、接单、开始体检、提交报告完成、取消」各节点自动写入，无需前端调用。

### 6.2 健康指标 `/api/health-metric`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/health-metric/trend/{elderlyId}` | 登录 | **指标趋势**：按指标分组，含最新值/最大最小/均值/异常次数/趋势判断/数据点 |
| GET | `/api/health-metric/history/{elderlyId}` | 登录 | 指标历史明细（可按 `metricCode` 过滤） |
| GET | `/api/health-metric/by-record/{recordId}` | 登录 | 某次体检报告产生的指标 |

> 提交体检报告时自动把体征数据拆解为结构化指标入库，并按各指标临床标准判定「正常/偏高/偏高较多/偏低」。

### 6.3 服务评价 `/api/review`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/review/page` | 登录 | 分页（医生看自己的、老人看自己提交的、匿名脱敏） |
| GET | `/api/review/{id}` | 登录 | 详情 |
| GET | `/api/review/by-appointment/{appointmentId}` | 登录 | 按预约单查询评价 |
| POST | `/api/review` | 登录 | **提交评价**（仅预约提交人 + 预约已完成 + 一单一评） |
| POST | `/api/review/{id}/reply` | 医护/管理员 | 回复评价 |
| GET | `/api/review/doctor-rating` | 登录 | **医生评分汇总**（平均分、好评率、差评数） |

### 7. 用户管理 `/api/user`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/user/page` | 系统管理员 | 分页（不返回密码） |
| GET | `/api/user/doctors` | 管理员 | 启用中的医护人员列表 |
| GET | `/api/user/{id}` | 系统管理员 | 详情 |
| POST | `/api/user` | 系统管理员 | 新增 |
| PUT | `/api/user` | 系统管理员 | 修改（密码留空不改） |
| PUT | `/api/user/{id}/status` | 系统管理员 | 启用 / 禁用（禁用即踢下线） |
| PUT | `/api/user/{id}/password` | 系统管理员 | 重置密码（强制下线） |
| DELETE | `/api/user/{id}` | 系统管理员 | 删除（保护最后一个超管） |

### 8. 统计看板 `/api/dashboard`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/dashboard` | 登录 | 各状态数量、近 7 天趋势、最近预约 |

### 9. 文件上传 `/api/file`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/api/file/upload` | 医护人员/管理员 | 上传报告附件（pdf/jpg/png/webp，≤20MB） |

> 上传后返回 `/uploads/yyyyMMdd/xxx.pdf`，可直接作为体检报告的 `reportUrl`。

### 统一返回格式

所有接口返回：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": { }
}
```

`code` 约定：

| code | 含义 |
| --- | --- |
| 200 | 成功 |
| 400 | 参数校验失败 |
| 401 | 未登录 / 登录态失效 |
| 403 | 无权限 |
| 4010 | 用户名或密码错误 |
| 4011 | 账号已被禁用 |
| 4012 / 4013 | Token 无效 / 已过期 |
| 6000 | 业务处理异常（如状态机拦截、名额已满） |
| 6001 | 请求参数不合法 |
| 6002 | 数据不存在 |
| 6003 | 数据已存在（重复） |

### 登录示例

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"123456"}'
```

响应：

```json
{
  "code": 200,
  "message": "登录成功",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 86400000,
    "userId": 1,
    "username": "admin",
    "realName": "系统管理员",
    "role": "SYS_ADMIN"
  }
}
```

携带 token 访问受保护接口：

```bash
curl http://localhost:8080/api/auth/me -H "Authorization: Bearer <token>"
```

---

## 十、认证流程说明

1. **登录**：`AuthController.login` → `UserServiceImpl.login`
   查库 → BCrypt 校验密码 → 校验账号状态 → 签发 JWT → 登录态写入 Redis。
2. **请求携带**：前端 Axios 请求拦截器自动加 `Authorization: Bearer <token>`。
3. **校验**：`JwtAuthenticationFilter` 解析并校验 token（签名、过期、Redis 登录态），
   通过后把用户信息写入 `SecurityContextHolder`。
4. **鉴权**：`SecurityConfig` 中的路径规则 + `@PreAuthorize` 方法级注解共同生效。
5. **失败**：401 由 `RestAuthenticationEntryPoint` 返回，403 由 `RestAccessDeniedHandler` 返回，均为统一 JSON。
6. **登出**：删除 Redis 中的登录态；即使 token 未过期也无法再使用。

> Redis 中保存 `elder:login:token:{userId}`，因此支持**主动注销**与**单点登录互踢**。

### 数据权限模型（谁能看到谁的数据）

认证只解决「你是谁」，**数据权限**解决「你能看哪些」。本项目在两个层次同时控制：

**① 列表类接口 —— 查询条件级过滤**（返回结果天然只有自己的）

| 接口 | 管理员 | 医护人员 | 老人 / 家属 |
| --- | --- | --- | --- |
| `/elderly/page` | 全部 | 全部 | 仅 `user_id = 自己` 的档案 |
| `/appointment/page` | 全部 | 仅 `doctor_id = 自己` | 仅自己提交的 + 自己名下老人的 |
| `/health-record/page` | 全部 | 仅自己出具的 | 仅自己名下老人的 |
| `/review/page` | 全部 | 仅评价自己的 | 仅自己提交的 |

**② 详情类接口 —— 逐条归属校验**（凭 ID 猜不到别人的数据）

`/elderly/{id}`、`/appointment/{id}`、`/appointment-log/{id}`、`/health-record/{id}`、
`/health-record/by-appointment/{id}`、`/health-metric/trend|history|by-record/{id}`、
`/review/{id}`、`/review/by-appointment/{id}` 全部会校验当前用户对目标记录是否有权查看，
越权统一返回 **403**。

> **注意：健康指标是高度敏感的个人医疗数据。** 老人 / 家属只允许查看**自己名下档案**的指标；
> 管理员与医护人员可查看任意老人（社区管理与上门前了解病史的需要）。

**③ 敏感字段脱敏**：身份证号仅系统管理员可见明文，其余角色返回掩码
（`350582195102270122` → `350582********0044`）。

**④ 档案归属可纠正**：档案只会出现在其归属账号的列表中。若某客户档案被误绑到家属账号，
管理员可通过 `PUT /api/elderly/{id}/owner` 解绑或改绑，前端「老人档案」页也提供了
「归属 / 解绑」按钮，并显示「归属账号」列。

---

## 十一、已验证内容

以下均为本次搭建过程中**实际执行并观察到结果**的项目。

### 1. 构建与测试

| 项目 | 命令 / 方式 | 结果 |
| --- | --- | --- |
| 后端单元测试 | `mvn test` | **64 个测试全部通过**（0 失败 0 错误） |
| Spring 上下文启动 | `ApplicationContextTest` | 通过，Boot 3.3.13 + Spring 6.1.21 正常装配 |
| 后端打包 | `mvn package` | 生成 `backend/target/elder-health-exam-1.0.0.jar` |
| 前端生产构建 | `npm run build` | 通过，11 个前端业务页面（含 FAQ 知识库）各自分包，输出到 `frontend/dist` |
| 前端开发服务器 | `npm run dev` | `http://localhost:5173` 可访问，SPA 路由正常 |
| Vite 接口代理 | 经 5173 调用各模块接口 | 全部 `code=200`（代理到 8080 正常） |

### 2. 数据库（MySQL 5.7.29 实测）

| 项目 | 结果 |
| --- | --- |
| `init.sql` 导入 | 成功，无报错 |
| 建表 | `init.sql` **11 张基础表全部创建**；`ai-assistant.sql`、`ai-faq.sql` 另建 5 张 AI 助手表，共 **16 张表** |
| 字段总数 | **166 个基础字段**（AI 助手表另计） |
| 初始化数据 | 4 用户 / 2 老人 / 3 套餐 / 13 体检项目 / 21 套餐项目关联 / 2 预约 / 1 报告 / 3 排班 / 3 状态日志 / 14 健康指标 / 1 服务评价 |
| 中文编码 | 正常，无乱码 |

> 注：本机为 **MySQL 5.7.29**（非 8.0），脚本与驱动均兼容，无需改动。

### 3. 业务全流程实测（自动化脚本）

脚本位置：`backend/src/test/resources/flow-test.ps1`（**158 项断言，全部通过**）

运行方式（需后端已启动 + 已导入 `init.sql`，使用 Windows PowerShell）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File backend/src/test/resources/flow-test.ps1
```

> 脚本刻意只使用 ASCII 字符：Windows PowerShell 5.1 会把无 BOM 的 UTF-8 文件按 ANSI 解析，
> 中文断言会导致语法错误。

覆盖以下场景：

| 模块 | 验证内容 |
| --- | --- |
| 老人档案 | 分页查询、年龄计算字段、新增、**同名同电话重复建档被拒**、非法手机号被校验拦截、删除有未完成预约的档案被拒 |
| 体检套餐 | 启用列表、新增（编码自动生成）、停用、**停用套餐不允许下单**、重新启用、**被预约引用的套餐禁止删除** |
| 医护排班 | 新增排班、**时间重叠被拒**、**给非医护人员排班被拒**、结束时间早于开始被拒、按日期查可用班次 |
| 预约状态机 | 提交预约→待派单；**待派单不允许直接接单**（状态机拦截）；**医生无权派单**（角色鉴权）；派单→已派单且占用排班名额；接单→已接单；开始体检→体检中；**无报告不允许完成**；提交报告→**自动完成**；**已完成为终态不能再取消** |
| 体检报告 | 报告可查询；**BMI 由身高体重自动计算**（68.5/1.7²≈23.70，实测吻合）；BMI/血压评价文本自动生成；关联老人与套餐名；**同一预约重复提交报告被拒** |
| 取消与名额 | 派单占满名额（2/2）；**名额已满时派单被拒**；管理员取消后**自动释放名额**（回到 1/2）；释放后可重新派单 |
| 数据权限隔离 | 老人仅见自己名下预约；医生仅见派给本人的预约；管理员见全部；**老人查看他人档案被拒 403**；**医生访问用户管理被拒 403** |
| 用户管理 | 分页**不返回密码**；新增；重复用户名被拒；非法角色被拒；新用户可登录；**禁止禁用最后一个超管**；**禁止删除自己**；禁用后无法登录（4011）；重置密码后新密码生效；**编辑时密码留空/不传/纯空白均视为不修改且原密码仍有效**；传新密码后旧密码失效；过短密码仍被拦截 |
| 体检项目 | 分页、新增（编码自动生成）、**重复编码被拒**、**非法分类被拒**；被套餐引用时**禁止删除**；未被引用可删除 |
| 套餐-项目多对多 | 创建套餐带 `itemIds`；详情返回**结构化项目清单 + 项目数 + 单项累加价**；**原子替换项目组成**；**不存在的项目被拒（6002）**；**清空项目（传空数组）** |
| 健康指标趋势 | 按指标分组返回；BP_HIGH 有多个历史数据点；**异常次数统计正确**；趋势方向判定；**按 metricCode 过滤**；**按报告 ID 查询** |
| 服务评价 | 分页、**匿名脱敏**（评价人显示匿名用户）；**未完成的预约不能评价**；提交评价；**重复评价被拒**；管理员回复；**医生评分汇总（均分/好评率/差评数）**；按 doctorId 过滤 |
| 状态日志审计 | **完整生命周期留痕（≥5 条）**；记录 `0→1` 派单、`→4` 完成、`→5` 取消；日志携带操作人角色 |
| **数据隐私隔离** | **未绑定任何档案的老人账号**对档案/预约/报告/评价列表均返回 `total=0`；**11 个详情类接口全部返回 403**；正常归属账号仍可读取自己的数据；身份证号对非管理员脱敏；管理员可解绑/改绑档案归属，解绑后原账号立即失去访问权；老人无法自行改归属 |
| 统计看板 | 各状态分布、近 7 天趋势（7 个数据点）、最近预约列表、已完成计数 |
| 异常与文档 | 全局异常返回统一格式；`/v3/api-docs` 可访问 |

### 4. 接口文档与页面

| 项目 | 结果 |
| --- | --- |
| Knife4j 页面 | `GET /doc.html` → HTTP 200 |
| Swagger UI | `GET /swagger-ui.html` → HTTP 200 |
| OpenAPI JSON | `GET /v3/api-docs` → HTTP 200，含全部接口 |
| 前端生产构建 | `npm run build` 通过，1698 个模块，8 个页面各自分包 |
| 前端开发服务器 | `npm run dev` → `http://localhost:5173` HTTP 200 |
| Vite 接口代理 | 经 5173 调用 `/api/auth/login`、`/api/dashboard` 均返回 200（代理到 8080 正常） |

### 5. Redis 登录态

| 项目 | 结果 |
| --- | --- |
| 登录后写入 | `elder:login:token:{userId}` 存在 |
| TTL | 约 86400 秒（24 小时），与 JWT 过期时间一致 |
| 存储格式 | JSON 字符串（可读，非 JDK 序列化乱码） |
| 注销后 | key 被删除，token 随即失效 |
| 禁用/重置密码后 | 立即清除登录态，用户强制下线 |

### 6. 开发过程中修复的缺陷

| 问题 | 说明 |
| --- | --- |
| **退出登录后 token 仍有效（严重）** | 修复前过滤器只在「Redis 中存在 key」时比对 token，key 不存在（已注销）反而被放行，导致注销形同虚设、token 在 24 小时内一直可用。<br>已改为：**key 不存在 = 登录态失效 = 拒绝访问**；同时用 `RedisUtils.UNAVAILABLE` 哨兵值区分「Redis 故障」（降级为纯 JWT 校验）与「key 不存在」（拒绝），保证 Redis 挂掉时系统仍可用。 |
| **密码哈希无效** | 初版 `init.sql` 中的 BCrypt 密文无法匹配 `123456`，已替换为经 Spring 官方 `BCryptPasswordEncoder` 验证通过的哈希，并在单元测试中加了断言防止回归。 |
| **Knife4j 与 Spring Boot 3.5 不兼容** | 访问 `/v3/api-docs` 报 `NoSuchMethodError`。根因是 Knife4j 字节码硬编码 `getGroupConfigs()Ljava/util/List;`，而 springdoc 自 2.5.0 起改为返回 `Set`；且 springdoc 2.3.0 又依赖 Spring 6.2 已移除的 `ControllerAdviceBean(Object)`。最终锁定 **Boot 3.3.13 + springdoc 2.3.0**（详见第二节）。 |
| **Lombok 链式调用跨继承失效** | `BaseEntity` 未标注 `@Accessors(chain = true)` 时，其基类字段的 setter 返回 `void`，导致 `new Appointment().setId(1L).setStatus(0)` 编译失败。已在 `BaseEntity` 中注释说明，涉及基类字段的赋值统一拆成独立语句。 |
| **重复提交报告的提示不准确** | 原实现先校验预约状态再校验是否已有报告，因「提交报告后预约自动变为已完成」，重复提交会先撞上状态校验，返回「当前预约状态不允许提交报告」（与事实不符）。已调整为**先判重再判状态**，现在正确返回 `6003 该预约单已有体检报告`。 |
| **编辑用户时密码留空报「长度不足 6 位」（已修复）** | `UserDTO.password` 原用 `@Size(min = 6)` 校验。`@Size` 对**空字符串同样生效**，导致「留空表示不修改密码」的设计在参数校验阶段就被拒绝——不填密码就无法修改任何其他字段。<br>已改为正则 `^\s*$|^\S{6,64}$`：允许空串或纯空白（表示不修改），非空时必须是 6-64 位不含空格的字符。同时 Service 层用 `StringUtils.hasText` 判断，把纯空白也视为「不修改」。<br>已补充 11 项回归断言（空串 / 字段不传 / 纯空白 / 新密码生效 / 旧密码失效 / 过短密码仍被拦截）。 |
| **逻辑删除 + 唯一键导致「重复编辑套餐项目」报 500（已修复）** | `exam_package_item` 的原唯一键是 `(package_id, item_id, deleted)`。MyBatis-Plus 的逻辑删除会把行改成 `deleted=1`，于是**第二次**软删除时与上一次遗留的 `deleted=1` 行撞唯一键，抛出 `Duplicate entry '6-1-1'`，接口返回 500。<br>修复：① 唯一键改为不含 `deleted` 的 `(package_id, item_id)`；② 关联表改用**物理删除**（`ExamPackageItemMapper.physicalDeleteByPackageId`），因为中间表无需保留历史。`service_review` 的 `uk_appointment` 同样去掉了 `deleted`。<br>已补充断言覆盖「替换→清空→再次替换」的重复操作。 |
| **健康指标等 6 个接口完全没有归属鉴权（严重越权，已修复）** | 新增健康指标模块后，`/health-metric/trend`、`/health-metric/history`、`/health-metric/by-record/{id}`、`/appointment-log/{id}`、`/health-record/by-appointment/{id}`、`/review/{id}` 这些接口**只校验「是否登录」，没有校验「这条数据是否属于你」**。任何登录用户（包括与当事人毫无关系的老人账号）只要遍历 ID，就能读取全社区老人的血压血糖等医疗数据、体检报告、服务评价与预约操作轨迹。<br>实测：一个未绑定任何档案的干净老人账号，可读到他人 8 项指标、33 条历史记录与体检报告全文。<br>修复：新增归属校验——老人/家属仅限自己名下档案，管理员与医护人员可查全部；预约日志复用预约单的可见性判断；评价详情按「管理员 / 被评价医生 / 评价人」三种关系判定。越权统一返回 403。已补充 22 项隐私断言。 |
| **身份证号明文暴露给所有角色（已修复）** | 老人档案列表会把完整身份证号返回给任何有查看权限的角色（含社区管理员、医护、家属）。已新增 `DesensitizeUtils`：仅系统管理员可见明文，其余角色返回 `350582********0044`。 |
| **档案归属错误后无法纠正（已修复）** | 为防越权，`updateElderly` 原本强行忽略 `userId`，导致管理员**也无法**修改档案归属。若某客户档案被误绑到家属账号（该家属因此能看到不属于自己的客户信息），就再也没法改回来。<br>已新增管理员专用接口 `PUT /api/elderly/{id}/owner`（`userId` 不传即解绑），前端「老人档案」页增加「归属账号」列与「归属 / 解绑」操作。 |

### 7. 尚未验证的部分

| 项目 | 说明 |
| --- | --- |
| 前端页面的人工点击走查 | 前端已完成生产构建与开发服务器/接口代理验证，后端接口 158 项断言全部通过；但**页面内的实际点击交互（弹窗、表单、趋势图渲染、归属设置）未经浏览器自动化验证**，建议你本地 `npm run dev` 后按角色走一遍。 |
| 文件上传的附件实际存储与回显 | 上传接口与静态资源映射已实现并可编译运行，但未做端到端上传验证。 |

---

## 十二、后续开发建议

业务功能已完整实现，后续可按需增强：

1. **前端体验**：健康趋势目前用内联 SVG 手绘折线图，如需更丰富的图表（多指标叠加、区间缩放）可接入 ECharts。
2. **消息通知**：预约派单/接单/完成时通过短信或站内信通知老人与家属。
3. **预约时间冲突**：当前仅校验「同一老人同一时间点」重复，可扩展为时间段重叠校验。
4. **指标预警**：当某指标连续多次异常时自动生成随访提醒（可结合定时任务）。
5. **软删除与归档**：历史预约与报告可做归档表，避免主表膨胀。
6. **数据导出**：老人档案、体检报告支持导出 Excel / PDF 供社区归档。
7. **生产加固**：
   - 修改 `jwt.secret`（至少 32 字节，建议通过环境变量注入）；
   - 关闭 MyBatis-Plus 的 SQL 控制台日志（`log-impl` 改为 `NoLoggingImpl`）；
   - 把 `CorsConfig` 的 `allowedOriginPatterns` 收紧为真实域名；
   - 增加 `spring-boot-starter-actuator` 做健康监控；
   - 文件上传改为对象存储（OSS / MinIO），并校验文件真实类型（当前仅校验扩展名）。

---

## 十三、常见问题

**Q：后端启动报 `Communications link failure`？**
A：MySQL 未启动或 `application.yml` 中用户名/密码不正确。HikariCP 已配置为启动不阻塞，因此应用能起来，但登录接口会失败。

**Q：登录报「用户名或密码错误」，但账号密码没错？**
A：确认已执行 `init.sql`。脚本中的密码哈希已用 Spring 官方编码器验证过。

**Q：前端请求 404 / 跨域报错？**
A：确认后端已在 **8080** 端口启动；Vite 已把 `/api` 代理到 `http://localhost:8080`。

**Q：派单时报「没有可接单的排班」？**
A：这是业务校验，不是错误。派单要求该医生**在预约当天、预约时间所属班次内、且班次未满**。请先用「医护排班」为该医生在该日期排班（注意手机号/时间要覆盖预约时间）。

**Q：修改用户时密码不填，提示「密码长度不足」？**
A：这是已修复的缺陷。`@Size` 校验对空字符串同样生效，会把「留空表示不修改」误判为长度不足。
现已改为正则 `^\s*$|^\S{6,64}$`，**空串、什么都不传、纯空白**三种情况都会被当作「不修改密码」；
只有填写了内容才会校验 6-64 位且不含空格。新增用户时密码仍为必填。

**Q：为什么套餐删不掉、排班删不掉？**
A：属于数据保护设计。套餐被预约引用时不允许删除（请改用「停用」）；排班已占用名额时不允许删除（请先改派或取消相关预约）。

**Q：想让前端菜单只对某些角色显示？**
A：在 `frontend/src/router/index.js` 的对应路由 `meta.roles` 里加角色即可，侧边栏菜单是从路由表自动推导的，无需另改菜单数组。

**Q：`/doc.html` 打不开？**
A：确认后端启动成功。本工程已排除 Knife4j 自带 springdoc 并锁定为 **2.3.0**（与 Boot 3.3.13 匹配），若自行升级 Boot 版本需同步调整（原因见第二节技术栈说明）。

**Q：Redis 未启动能否登录？**
A：可以。`RedisUtils` 做了异常兜底，Redis 不可用时登录态降级为「仅 JWT 校验」，但**主动注销、单点登录互踢、禁用即下线会失效**。

---

## 十四、AI 助手（第二版：预约助手 + 派单助手 + FAQ 知识库 + 语音输入）

### 1. 功能范围（按角色开放）

**ELDER（老人 / 家属）——预约助手：**

- 查询本人名下老人档案、启用套餐、套餐详情、未来可预约上门时段、自己的预约列表与预约详情；
- 多轮对话补齐预约信息，生成待确认预约卡片，用户点击确认后创建预约；
- 取消「待派单」状态的本人预约（`prepareCancelAppointment`，确认后调用现有 `cancelAppointment`）；
- 修改「待派单」状态的本人预约（`prepareModifyAppointment`，确认后调用现有 `updateAppointment`，合并原字段并展示修改前后变化）；
- 查询本人或本人名下老人的健康指标趋势摘要（`getHealthTrend`，复用 `HealthMetricService.listTrend` 的可见性校验，只描述记录数值与趋势，不做医疗诊断）；
- 检索常见问题（`searchFaq`）；
- 前端语音输入（浏览器原生 SpeechRecognition，仅填入输入框，不自动发送，不上传音频）。

**COMMUNITY_ADMIN / SYS_ADMIN（管理员）——派单助手：**

- 查询待派单预约列表（`listPendingAppointments`，默认最多 10 条）；
- 查询预约详情（`getAppointmentDetail`，复用现有 Service 数据权限）；
- 查询某条预约在预约时间可接单的医生（`listAvailableDoctors`，结合启用医生与可用排班）；
- 准备派单 / 改派（`prepareDispatchAppointment`，确认后调用现有 `dispatch`，服务层再次校验医生、排班与名额）；
- 检索常见问题（`searchFaq`）。

**明确不做：** 医生角色不开放 AI 助手；管理员助手不能查询老人个人健康数据，不能替老人取消或修改预约；不支持管理员通过助手直接取消、健康趋势解读、疾病诊断、处方或用药推荐；第一版预约流程继续保留。

### 2. 技术实现要点

- 不引入 Spring AI / LangChain4j / Milvus / Qdrant / Elasticsearch 等新框架或中间件，使用 Spring 自带 `RestClient` + Jackson 手写 OpenAI Chat Completions tool-calling 循环。
- 角色化工具：`Tool.allowedRoles()` 声明可用角色，`ToolRegistry.definitions(role)` 只把当前角色可用工具传给模型，`ToolRegistry.get(name, role)` 在执行前再次做白名单与角色校验；医生角色不可用。
- 角色化系统提示词：`assistant/system-prompt-elder.txt` 与 `assistant/system-prompt-admin.txt`，由 `PromptBuilder` 按角色加载并追加当前时间（Asia/Shanghai）与真实姓名（取不到时回退用户名）。
- 历史消息按**完整轮次**裁剪：以 user 消息切分，校验 assistant 的 `tool_calls` 与 tool 结果成对且顺序正确，不完整轮次整体丢弃；最多保留最近 10 个完整轮次且总消息数不超过 60 条，避免出现孤立的 tool 消息。
- 统一两阶段确认：`PendingConfirmation` 支持 `CREATE_APPOINTMENT`、`CANCEL_APPOINTMENT`、`MODIFY_APPOINTMENT`、`DISPATCH_APPOINTMENT` 四种动作，包含 `targetId / dto / payload / summary / expiresAt` 等字段。
  - Redis key 改为 `assistant:confirm:<userId>:<confirmationId>`，按用户隔离；确认时只用当前登录用户 ID 拼 key，通过 Lua 脚本原子 `GET + DEL` 取出并删除；
  - `ConfirmationService` 再次校验当前角色与 action 是否匹配，并再次执行归属、状态、时间、排班、名额等校验；
  - 令牌过期、已使用、归属不对、业务校验失败都返回明确中文错误；确认失败不自动重试，用户需重新发起。
- `confirmation` SSE 事件新增 `action` 与 `title`，前端按动作展示不同确认卡片（预约 / 取消 / 修改 / 派单或改派）与成功文案。
- 前端会话 ID 按当前用户存储：`elder_health_exam_ai_conversation_<userId>`；收到 HTTP 403 或 SSE error 中 `code=403` 时清空当前会话 ID 并提示重新发起，不重复使用失效 ID。
- 工具调用参数与结果摘要继续脱敏（手机号、身份证号）并截断保存到 `ai_tool_call`；日志不记录密钥、完整手机号或健康隐私正文。
- FAQ 使用**基于 MySQL 的轻量向量检索**：`ai_faq` 保存问答，`ai_faq_embedding` 用 LONGTEXT 保存 JSON 浮点数组，Java 侧计算余弦相似度；接口隔离为 `FaqVectorStore` / `EmbeddingClient`，后续可替换其他向量库。它不是 MySQL 8 原生向量索引，也不是外部向量数据库。
- DeepSeek 官方 Chat Completions 不提供 Embeddings 接口，**不要把 LLM 的 Key 直接拿去调用 `/embeddings`**；Embedding 必须单独配置 OpenAI 兼容向量服务（例如 SiliconFlow 的 BGE-M3、OpenAI 的 text-embedding 模型等）。
- Embedding 未配置或未建立索引时，`searchFaq` 返回结构化的「知识库未启用 / 未命中」结果，不影响预约、取消、改约、派单和健康趋势。

### 3. 数据库脚本与执行顺序

依次执行（前两个为已有脚本，后两个为 AI 相关新增脚本）：

```bash
mysql -uroot -p < backend/src/main/resources/db/init.sql
mysql -uroot -p < backend/src/main/resources/db/init-extend.sql
mysql -uroot -p < backend/src/main/resources/db/ai-assistant.sql
mysql -uroot -p < backend/src/main/resources/db/ai-faq.sql
```

`ai-faq.sql` 使用 `CREATE TABLE IF NOT EXISTS`，FAQ 种子数据使用 `INSERT ... SELECT ... WHERE NOT EXISTS`，可重复执行。

> **新库**：直接依次执行以上 4 个脚本即可，`ai_faq_embedding` 的唯一键为 `uk_faq_chunk_model (faq_id, chunk_no, embedding_model)`，支持多 Embedding 模型向量共存。  
> **已有旧库**：如果 `ai_faq_embedding` 的唯一键仍是旧的 `uk_faq_chunk (faq_id, chunk_no)`，因为 `CREATE TABLE IF NOT EXISTS` 不会修改旧表结构，需要再执行一次升级脚本：
> ```bash
> mysql -uroot -p < backend/src/main/resources/db/ai-faq-upgrade-unique-key.sql
> ```

| 表名 | 说明 |
| --- | --- |
| `ai_conversation` / `ai_message` / `ai_tool_call` | 第一版已有：会话、消息、工具调用审计 |
| `ai_faq` | FAQ 问答（问题、答案、分类、启用状态、逻辑删除） |
| `ai_faq_embedding` | FAQ 向量（faq_id、chunk_no、chunk_text、JSON 向量、模型名、维度） |

`ai-faq.sql` 预置 11 条 FAQ，覆盖套餐选择、预约 / 取消 / 修改、待派单与派单区别、上门准备、空腹饮食用药、健康趋势、语音输入、隐私说明、时间冲突与无时段等主题；答案与现有业务规则保持一致，不编造价格或政策。

### 4. 环境变量与配置

`application.yml` 中 `assistant` 配置全部支持环境变量覆盖；LLM 与 Embedding 的 base-url / api-key / model **都没有厂商固定默认值，默认留空，Key 不写入配置文件**。

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `ASSISTANT_ENABLED` | `true` | 是否启用助手 |
| `LLM_BASE_URL` | 空 | OpenAI Chat Completions 兼容地址（示例：`https://api.deepseek.com/v1`） |
| `LLM_API_KEY` | 空 | 聊天模型 API Key，仅从环境变量读取 |
| `LLM_MODEL` | 空 | 聊天模型名（示例：`deepseek-chat`） |
| `ASSISTANT_LLM_TIMEOUT` | `60s` | 单次 LLM 请求超时 |
| `ASSISTANT_EMBEDDING_BASE_URL` | 空 | 向量服务地址（需支持 OpenAI 兼容 `/embeddings`，示例：`https://api.siliconflow.cn/v1`） |
| `ASSISTANT_EMBEDDING_API_KEY` | 空 | 向量服务 Key，可与 LLM Key 不同 |
| `ASSISTANT_EMBEDDING_MODEL` | 空 | 向量模型名（示例：`BAAI/bge-m3`） |
| `ASSISTANT_EMBEDDING_TIMEOUT` | `30s` | 单次 Embedding 请求超时 |
| `ASSISTANT_FAQ_TOP_K` | `3` | FAQ 最多返回条数 |
| `ASSISTANT_FAQ_MIN_SCORE` | `0.35` | FAQ 余弦相似度最低阈值 |
| `ASSISTANT_FAQ_BATCH_SIZE` | `16` | 重建索引时每批 embedding 文本数 |
| `ASSISTANT_MAX_STEPS` | `6` | Agent 单轮最多循环步数 |
| `ASSISTANT_MAX_INPUT_CHARS` | `500` | 用户单条消息最大字符数 |
| `ASSISTANT_RATE_LIMIT_PER_MINUTE` | `10` | 每用户每分钟限流次数 |
| `ASSISTANT_CONFIRMATION_TTL` | `5m` | 待确认令牌有效期 |

**未配置 LLM 时应用仍可正常启动**，真正调用聊天接口会返回 SSE `error` 事件「AI 服务尚未配置，请联系管理员」，不返回 500 堆栈。**未配置 Embedding 时 FAQ 检索降级**，不影响其他助手功能。

PowerShell 启动示例（示例值请替换为你的真实配置）：

```powershell
$env:LLM_BASE_URL = "https://api.deepseek.com/v1"
$env:LLM_API_KEY  = "<你的聊天模型API Key>"
$env:LLM_MODEL    = "deepseek-chat"

# 单独配置向量服务（DeepSeek 不提供 Embeddings）
$env:ASSISTANT_EMBEDDING_BASE_URL = "https://api.siliconflow.cn/v1"
$env:ASSISTANT_EMBEDDING_API_KEY  = "<你的向量服务API Key>"
$env:ASSISTANT_EMBEDDING_MODEL    = "BAAI/bge-m3"

cd backend
mvn spring-boot:run
```

### 5. 接口说明

**AI 助手接口（ELDER / COMMUNITY_ADMIN / SYS_ADMIN 可调用，DOCTOR 不可调用）：**

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/assistant/chat/stream` | 流式对话，返回 `text/event-stream`；请求体 `{ "conversationId": null, "message": "..." }` |
| POST | `/api/assistant/confirm` | 确认待确认动作；请求体 `{ "confirmationId": "..." }`，按 action 执行创建 / 取消 / 修改 / 派单 |

**FAQ 管理接口（仅 `SYS_ADMIN`，`@PreAuthorize("hasRole('SYS_ADMIN')")`）：**

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/admin/ai-faq/page` | 分页查询，支持 keyword、category、enabled 过滤；返回每条 FAQ 是否已索引（按当前 embedding_model 是否存在向量） |
| POST | `/api/admin/ai-faq` | 新增 FAQ（新增后显示未索引） |
| PUT | `/api/admin/ai-faq/{id}` | 修改 FAQ（删除旧向量，显示未索引） |
| DELETE | `/api/admin/ai-faq/{id}` | 逻辑删除 FAQ 并删除对应向量 |
| POST | `/api/admin/ai-faq/reindex` | 批量重建全部启用 FAQ 的向量索引 |

FAQ 重建索引失败时保留旧索引并返回 `{ success:false, total, successCount, failedCount, model, message }`；未配置向量服务时返回明确中文错误。

### 6. SSE 事件协议

```
event: delta
data: {"content":"文本增量"}

event: tool
data: {"name":"findAvailableSlots","status":"start","label":"正在查询可预约时段"}

event: confirmation
data: {"confirmationId":"...","action":"CREATE_APPOINTMENT","title":"确认预约","summary":{...},"expiresAt":"..."}

event: done
data: {"conversationId":1,"messageId":10}

event: error
data: {"message":"友好错误信息","code":403}
```

`action` 可能为 `CREATE_APPOINTMENT`、`CANCEL_APPOINTMENT`、`MODIFY_APPOINTMENT`、`DISPATCH_APPOINTMENT`；工具事件 `status` 为 `start` / `end`，失败时 `end` 带 `success=false`。会话归属校验失败时 `error` 事件带 `code=403`，前端会清空当前会话 ID 并提示重新发起。

### 7. FAQ 重建索引步骤

1. 新库执行 `ai-faq.sql` 初始化 FAQ 与向量表；旧库先执行一次 `ai-faq-upgrade-unique-key.sql` 升级向量表唯一键；
2. 配置 `ASSISTANT_EMBEDDING_BASE_URL`、`ASSISTANT_EMBEDDING_API_KEY`、`ASSISTANT_EMBEDDING_MODEL` 并重启后端；
3. 使用 `admin / 123456` 登录（SYS_ADMIN），进入左侧「FAQ 知识库」页面；
4. 点击「重建索引」，页面提示成功条数与模型名；成功后可询问助手「预约怎么取消」等 FAQ 问题，助手通过 `searchFaq` 命中并回答；
5. 新增 / 修改 / 停用 / 删除 FAQ 后，对应向量会失效并显示「未索引」，再次点击「重建索引」使其生效；
6. **向量模型变更后必须重新执行「重建索引」**；不配置 Embedding 时 `searchFaq` 返回未启用提示，其他功能不受影响。

### 8. 手工验收路径

1. 老人账号登录，打开「预约助手」：预约、取消待派单预约、修改待派单预约、查询健康趋势、查询 FAQ、语音输入填入输入框；
2. 尝试取消已派单 / 已接单预约，应提示联系社区管理员且状态不变；
3. 管理员账号登录，打开「派单助手」：查询待派单、查看可接单医生、派单、改派；管理员助手中不出现老人预约 / 取消 / 改约 / 健康趋势工具；
4. 用老人账号硬调 `prepareDispatchAppointment` 或手工提交管理员工具，应被角色校验拒绝，不能绕过确认直接派单；
5. 同一 `confirmationId` 第二次确认失败；另一个账号使用该 `confirmationId` 失败且不影响原账号确认；
6. 配置 Embedding 后重建索引并验证 `searchFaq` 命中；关闭 Embedding 配置后 FAQ 降级而预约等功能正常；
7. 快速连续发送多轮包含工具调用的对话，不应出现 OpenAI `tool_calls` 配对错误；
8. 在不支持语音的浏览器、拒绝麦克风权限、无网络等情况下均有中文提示，页面不崩溃；
9. 系统管理员可访问「FAQ 知识库」菜单，社区管理员与老人不可见；社区管理员无法调用 `/api/admin/ai-faq/**`。

### 9. 单元测试

所有测试使用 Mock / fake `LlmClient` / fake `EmbeddingClient`，**不访问真实 LLM 或 Embedding 网络接口**。本次共 64 个后端测试通过，新增 / 更新覆盖：

- `ToolRegistryTest`、`AgentRuntimeTest`：角色工具过滤、越权调用拒绝、工具循环与 SSE 事件、兜底文案、工具异常回填；
- `HistoryTrimTest`：100+ 条含 tool_calls / tool 的历史按完整轮次裁剪、无孤立 tool、保留最近轮次；
- `ConfirmationServiceTest`：按用户隔离令牌、同一令牌第二次失效、角色与 action 不匹配拒绝、管理员确认派单调用 `dispatch`；
- `PrepareCancelAppointmentToolTest`、`PrepareModifyAppointmentToolTest`、`PrepareDispatchAppointmentToolTest`：取消 / 修改 / 派单准备工具的状态、归属、时间、套餐、排班、禁用医生等校验；
- `GetHealthTrendToolTest`：本人可查、他人被 Service 拒绝、空结果、数据点截断；
- `MysqlFaqVectorStoreTest`、`FaqSearchServiceTest`、`FaqAdminServiceTest`：余弦排序、minScore、停用 / 模型不匹配 / 维度不匹配 / 损坏 / 零向量过滤、未配置降级、批量重建成功与失败保留旧索引；校验 `ai-faq.sql` 唯一键包含 `embedding_model` 以及升级脚本内容。

### 10. 已知限制

- FAQ 向量检索基于 MySQL 轻量实现，全量候选向量在 Java 侧计算余弦相似度，适合 FAQ 规模较小的场景；不是高性能向量数据库，数据量大时应替换为专业向量库；
- 向量模型变更后必须重建索引；Embedding 未配置时 FAQ 不可用（降级，不影响其他功能）；
- DeepSeek 官方没有 Embeddings 接口，聊天 Key 不能直接复用，需要单独配置 OpenAI 兼容向量服务；
- LLM 调用仍为非流式，最终文本通过一次 `delta` 事件发送；
- 语音输入依赖浏览器原生 SpeechRecognition，通常需要 Chrome / Edge、网络以及 localhost 或 HTTPS；生产环境如需更好效果可替换为服务端 ASR；
- 管理员助手只负责派单 / 改派与 FAQ，不查询个人健康数据、不能替老人取消或修改；
- 已派单 / 已接单 / 体检中的预约，老人不能自行取消或修改，需联系社区管理员；
- 两阶段确认令牌消费后若业务校验失败不会自动恢复，需要用户重新查询并重新发起；
- 本环境未提供真实 Embedding Key 时，仅通过 Mock 测试覆盖 FAQ 核心逻辑，需按上述步骤配置并重建索引后真实联调。

