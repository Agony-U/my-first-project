# 大学成绩管理系统 设计文档

- 日期：2026-12-21
 - 状态：已批准（2026-12-21 用户授权全程推进；持久层改用 MyBatis-Plus 亦经用户确认）
- 题目：JavaWeb 期末大作业 题目一「大学成绩管理系统」（用户已确认选 A，放弃题目二在线作业系统）
- 工作目录：E:\javaweb大作业（当前为空，从零搭建）

## 1. 背景与意图

用户是高校学生，需独立完成一份 JavaWeb 期末大作业：用 Spring Boot 4 + Vue 3 做一个贴合高校真实业务的系统，
配足够覆盖核心业务流程的测试数据（多角色、多专业、多班级、多课程的全量业务记录），界面现代且响应式，
源代码上传 GitHub，用 Docker 部署演示。最终提交：源码压缩包（<2M，不含 target/node_modules）+ 建表与测试数据 SQL
 + Word 设计报告（按用户模板）+ AI 使用说明与对话记录（markdown，全部由实现者生成，用户不参与）。
选成绩管理系统是因为业务闭环完整、状态流转清晰、统计图表出效果、测试数据容易造全、演示稳定。

## 2. 目标 / 非目标 / 反目标

目标：
- 三角色（教务管理员/教师/学生）完整业务闭环：基础数据 → 开课 → 选课 → 成绩录入 → 审核发布 → 查询/异议 → 补考重修 → 统计导出。
- 全量测试数据支撑每个功能场景的演示与验证。
- 一条命令 Docker Compose 起整套系统并实测通过。
- 响应式布局，手机宽度可用。
- 交付物齐全且符合格式要求。

非目标（明确不做）：自动排课、在线判题/OJ、原生移动 App、微服务、Redis/MQ、邮件短信通知、PDF 成绩单（用 Excel+打印页代替）、
验证码、refresh token、深色模式、国际化。

反目标（技术上能跑也算失败）：只有 CRUD 没有业务闭环；测试数据只有零星几条；Docker 文件存在但从未实测；
zip 混入 target/node_modules 或超 2M；报告与系统实际不符；页面在手机宽度不可用。

## 3. 硬约束

- Spring Boot 4 + Vue 3（题目指定）。Spring Boot 4 要求 Java 17+。
- 任务书原文（用户已提供全文）仅指定 Boot4+Vue3，未指定 ORM/持久层框架，无必做功能清单；AI 使用仅需披露（何种 AI、完成什么、对话 markdown）。若教师另有口头要求，以用户补充为准。
- 本机实测只有 Java 8（C:\Program Files\Java\latest\jdk-25 目录名不副实，release 文件证实是 1.8.0_141）；无 Maven；无 Docker；无 WSL。
- Node v24.22.1 / npm 11.19.1 / git 2.56 / winget 可用。C 盘余 104G、E 盘余 239G。
 - 用户已确认：本机安装 WSL2 + Docker Desktop（需管理员权限、可能重启一次）；GitHub 无账号：能自主完成则自主完成，需邮箱验证码等做不到的步骤放到最后教用户做（用户授权兜底）；期间本地 git 管理（全局身份已配置）。
 - 截止时间：2026-12-31（报告模板封面日期；今天 2026-12-21，约 10 天）；按本文档全量功能推进，不收缩范围。
- 演示环境：用户自己的笔记本（本机装好 Docker 演示），无需机房降级部署路径；可选录一段演示视频兜底。
 - 报告模板已收到：D:\cxdownload\Java Web课程设计报告模板 .docx（七章+附录，格式要求见 §14）；封面：课程「Java Web应用」、指导教师「刘廷苍」、日期「2026年12月31日」、姓名「邓芸凡」、学号「1120245698」（用户已确认），专业班级待用户补充。
- 国内网络：Maven 用阿里云镜像，npm 用 npmmirror。

## 4. 方案对比与已定决策

| 决策点 | 选择 | 理由 / 放弃项 |
|---|---|---|
| 题目 | A 成绩管理系统 | 用户已选。B 在线作业系统判分/迟交/文件提交边界多、工作量更大、全量数据难造 |
 | ORM | MyBatis-Plus 3.5.19（mybatis-plus-spring-boot4-starter） | 报告模板 §3.2.3 写「Mapper接口」暗示课程惯例；已核实官方 Boot4 starter 存在（基于 Boot 4.1.0 构建）；用户确认改用，原 JPA 判断作废 |
 | Spring Boot 版本 | 4.1.4 | starter 基于 4.1.0；取 4.1.x 最新维护版，兼容最稳 |
| 数据库 | MySQL 8（docker 镜像 mysql:8.4） | 课程场景最通用，SQL 脚本交付直观 |
| 认证 | Spring Security + JWT(jjwt) + BCrypt | 前后端分离标准做法；单 token 24h，不做 refresh |
| 前端 UI | Element Plus + ECharts | 组件全、中文文档、表格/表单强；图表用 ECharts |
| 前端栈 | Vue 3 + Vite + TypeScript + Pinia + Vue Router + Axios | 现代标准组合 |
| Excel 导出 | EasyExcel | 与 Boot 版本解耦，注解式导出简单 |
| 构建 | 后端 Maven Wrapper(mvnw) + 本地 tools/ 下 JDK21 与 Maven；前端 npm | 本机无需全局安装；仓库自带 mvnw 保证可移植 |
| 部署 | Docker Compose 三容器（db/backend/frontend-nginx），多阶段构建 | 一条命令起整套；SQL 自动初始化 |

以上除题目外均为实现者（AI）的设计判断，用户可否决。

## 5. 角色与权限

- ADMIN 教务管理员：基础数据维护、开课、选课结果查看、成绩审核（通过即发布/驳回）、成绩修改（留痕）、异议处理、全校统计、操作日志、修改密码。
- TEACHER 教师：只看自己的教学班；成绩录入（草稿/提交）、所教班级统计、处理自己教学班的异议、学生名单、修改密码。
- STUDENT 学生：选课/退选、我的课表、我的成绩（GPA/排名）、成绩异议、成绩单导出/打印、修改密码。
- 数据隔离在服务层强制：教师只能操作本人教学班，学生只能操作本人记录；后端 @PreAuthorize + 服务层归属校验双保险。

## 6. 核心业务规则（实现者判断，已定）

### 6.1 成绩构成与绩点
- 课程表带权重：usual_weight / experiment_weight / final_weight，三者之和=100，默认 20/20/60，无实验环节的课程可设 0。
- total_score = 平时*权重 + 实验*权重 + 期末*权重，四舍五入保留 1 位小数；任一项未录入则 total 为空（草稿态）。
- 权重=0 的分数项免填（存 NULL，不参与合成）；权重>0 的项必填且 0..100（评审问题 5 的裁定）。
- 绩点 grade_point = total>=60 ? min((total-50)/10, 5.0) : 0。
- GPA = Σ(绩点*学分)/Σ学分；同一课程有多条修读记录（重修）时取 total_score 最高的一条参与 GPA；不及格绩点 0 但学分计入分母。
- 及格 >=60，优秀 >=90。

### 6.2 成绩状态机
- DRAFT（教师录入中，可改）→ SUBMITTED（教师提交，教师不可再改）→ 教务审核：通过 → PUBLISHED（学生可见）；驳回 → 回 DRAFT 并记 reject_reason。
- PUBLISHED 后只有 ADMIN 能改分，必须填理由，写 grade_change_log（旧值/新值/操作人/理由）。
- 教师提交时校验所有权重>0 的分数项齐全且 0..100；权重=0 的项免填。

### 6.3 补考与重修
- total<60 的课程获得补考资格；教师在原成绩记录上录 makeup_score：>=60 则 is_makeup_passed=true，最终显示成绩按 60 记（成绩单标注「补考」），绩点 1.0；<60 则须重修。
- 重修：学生在新学期再次选同一 course_id（enrollment.is_retake=true），产生新选课与新成绩；原记录保留，成绩单标注「重修」。

### 6.4 选课规则（服务层校验，全部要有单元测试）
- 仅在学期选课窗口内（selection_start..selection_end）且为当前学期。
- 容量：该教学班已选人数 < capacity，满员报「容量已满」。
- 时间冲突：同学期同学生的教学班 (day_of_week, start_section, end_section) 区间重叠即拒绝。
- 同一教学班不可重复选（唯一约束）。
- 课程归属：公共课（PUBLIC_REQUIRED/PUBLIC_ELECTIVE）全校可选；专业课（MAJOR_REQUIRED/MAJOR_ELECTIVE）仅限开课学院所属专业学生。
- 重修标记：曾修读同 course_id 且已发布成绩不及格（含补考未过）→ 允许选并标 is_retake。
- 退选：选课窗口内且无成绩记录或成绩仍为 DRAFT；已提交成绩后禁止退选。

### 6.5 成绩异议
- 学生对 PUBLISHED 成绩可提异议（每条成绩限一条异议记录），状态 PENDING。
- 教师可驳回（REJECTED，必填答复）或「认可并转教务」（记 teacher_opinion，状态仍 PENDING）；教师无权直接改已发布成绩。
- 改分只能由 ADMIN 执行（走 6.2 留痕），改分后异议置 ACCEPTED；ADMIN 也可直接驳回（评审问题 4 的裁定：保持「已发布成绩仅教务可改」不变）。
- grade_appeal 增加 teacher_opinion 字段。

## 7. 功能与页面清单

公共：登录页（按角色跳转）、主布局（侧边栏+顶栏用户菜单/改密）、404/403 页。
ADMIN：仪表盘（全校概览）、学院管理、专业管理、班级管理、学生管理、教师管理、课程管理、学期管理、开课管理（教学班 CRUD）、
选课结果查看、成绩审核（待审列表，单个/批量通过=发布、驳回填理由）、成绩修改（留痕）、异议处理、全校统计（学院/班级/课程维度）、操作日志。
TEACHER：我的教学班、成绩录入（可编辑表格：平时/实验/期末，自动合成总分，保存草稿/提交）、班级成绩统计（分布直方图/平均分/及格率/优秀率）、
学生名单、异议处理（本人教学班）。
STUDENT：选课中心（可选教学班列表，容量/冲突/归属即时提示）、我的课表（周节次网格）、我的成绩（按学期，GPA/已获学分/班级排名）、
成绩异议（提交/查看进度）、成绩单（打印页 + Excel 导出，标注补考/重修）。
统计图表（ECharts）：课程成绩分布直方图、班级 GPA 排名条形图、及格率饼图、学期趋势折线图、仪表盘概览卡片。

## 8. 数据库设计（MySQL 8，utf8mb4，共 14 表）

1. sys_user(id, username UNIQUE, password BCrypt, role ENUM ADMIN/TEACHER/STUDENT, real_name, status, created_at)
2. department(id, code UNIQUE, name)
3. major(id, department_id FK, code UNIQUE, name, duration 学制)
4. class_info(id, major_id FK, name 如「计科2301」, grade 入学年份)
5. student(id, user_id FK UNIQUE, student_no UNIQUE, name, gender, class_id FK, enrollment_year, status 在读/休学/毕业)
6. teacher(id, user_id FK UNIQUE, teacher_no UNIQUE, name, gender, title 职称, department_id FK)
7. course(id, code UNIQUE, name, credit DECIMAL(3,1), hours, category ENUM PUBLIC_REQUIRED/MAJOR_REQUIRED/MAJOR_ELECTIVE/PUBLIC_ELECTIVE, department_id FK, usual_weight, experiment_weight, final_weight)
8. semester(id, name UNIQUE 如 2025-2026-1, start_date, end_date, selection_start, selection_end, is_current)
9. teaching_class(id, course_id FK, teacher_id FK, semester_id FK, capacity, day_of_week 1-7, start_section, end_section, weeks 如「1-16周」, location, status 选课中/进行中/已结束)
10. enrollment(id, student_id FK, teaching_class_id FK, status ENUM SELECTED/WITHDRAWN, is_retake, selected_at, UNIQUE(student_id, teaching_class_id))
11. grade(id, enrollment_id FK UNIQUE, usual_score, experiment_score, final_score, total_score DECIMAL(4,1), grade_point DECIMAL(3,2), status ENUM DRAFT/SUBMITTED/PUBLISHED, reject_reason, makeup_score, is_makeup_passed, submitted_at, published_at)
12. grade_change_log(id, grade_id FK, operator_id FK, field, old_value, new_value, reason, created_at)
13. grade_appeal(id, grade_id FK UNIQUE, student_id FK, reason, status ENUM PENDING/ACCEPTED/REJECTED, teacher_opinion, reply, handler_id FK, created_at, handled_at)
14. sys_operation_log(id, operator_id, module, action, detail, ip, created_at) —— AOP 注解 @Log 记录教务关键操作

 外键 + 必要索引（enrollment.student_id、grade.status、teaching_class.semester_id 等）。持久层 MyBatis-Plus：实体 @TableName/@TableId，Mapper 继承 BaseMapper<T>，分页 PaginationInnerInterceptor；无 DDL 自动生成，SQL 脚本是唯一 schema 来源。

## 9. API 约定

- 前缀 /api；RESTful 资源路径：/api/auth/login、/api/users/password、/api/departments、/api/majors、/api/classes、/api/students、/api/teachers、
  /api/courses、/api/semesters、/api/teaching-classes、/api/enrollments、/api/grades、/api/grades/{id}/submit、/api/grades/{id}/review、
  /api/appeals、/api/stats/*、/api/exports/*。
- 统一响应 Result{code, message, data}：0 成功；401 未认证；403 无权限；400 参数/业务错误（message 给中文可读原因）；500 服务器错误。全局异常处理器 + Bean Validation。
- 分页 ?page=1&size=10 → data{records, total, page, size}。
- JWT 放 Authorization: Bearer；前端 Axios 拦截器统一附加、401 跳登录。

## 10. 前端设计与响应式

- 目录：src/api/*.ts、src/stores/auth.ts（token+用户信息持久化）、src/router（按角色动态路由+守卫）、src/layouts/MainLayout.vue、src/views/{login,admin/*,teacher/*,student/*}。
- Element Plus 中文 locale；主题色高校蓝。
- 响应式：>=992px 固定侧边栏；<992px 侧边栏折叠为抽屉；表格小屏横向滚动；表单/卡片用 el-row/el-col 断点堆叠；课表网格小屏可横滑。
- 成绩录入用可编辑表格 + 前端即时合成分数预览，提交前校验。

## 11. 测试数据计划（sql/schema.sql + sql/data.sql）

- 规模：3 学院（计算机学院/软件学院/数学与统计学院）、6 专业（计算机科学与技术/软件工程/数据科学与大数据技术/网络工程/数学与应用数学/统计学）、
  12 班级（每专业 2023 级、2024 级各 1 班）、每班 10 人共 120 学生、20 教师、30 课程（公共必修/专业必修/专业选修/公共选修齐全）、
  2 学期（2024-2025-2 已结束、2025-2026-1 当前）、约 40 个教学班、约 1500 条选课、对应全量成绩。
- 状态全覆盖：成绩含 DRAFT/SUBMITTED/PUBLISHED、被驳回、补考通过、补考未过、重修、异议 PENDING/ACCEPTED/REJECTED；选课含已选/已退选。
- 分数按课程难度用带种子的伪随机生成近似正态分布，约 8% 不及格，含少量极端值（满分/低分），保证统计图表有看头。
- 账号：admin / 教师 T001..T020 / 学生用学号，密码统一 123456（BCrypt 入库），README 注明为演示数据。
- 生成方式：Node 脚本（种子固定、可复现）产出 data.sql；交付物是 SQL 本身。姓名用真实感中文姓名。

## 12. Docker 部署设计

- 根目录 compose.yaml，三服务：
  - db：mysql:8.4，MYSQL_DATABASE=grade_db，挂载 sql/schema.sql、sql/data.sql 到 /docker-entrypoint-initdb.d（按序），healthcheck mysqladmin ping，数据卷持久化，3306 映射便于本地工具查看。
  - backend：多阶段 maven:3.9-eclipse-temurin-21 构建（阿里云镜像 settings.xml）→ eclipse-temurin:21-jre 运行；depends_on db healthy；
     环境变量注入 datasource；8080。
  - frontend：多阶段 node:24-alpine（npmmirror）构建 → nginx:alpine 托管 dist + 反代 /api→backend:8080；SPA try_files；80:80。
- 验收：干净环境 docker compose up -d --build 后 http://localhost 直接可用。

## 13. 环境准备（计划第 0 步，需用户在场）

1. WSL2：wsl --install（管理员，可能需重启——重启会中断会话，安排在编码前）。
2. Docker Desktop：winget install -e --id Docker.DockerDesktop（管理员），首次启动用户点接受条款；验证 docker version / docker compose version。
3. JDK 21：Adoptium API 下载 Temurin 21 windows x64 zip，解压到 tools/jdk-21（免管理员；tools/ 进 .gitignore，不进交付 zip）。
 4. Maven 3.9.16 zip 解压到 tools/maven；仓库同时提交 mvnw wrapper（下载 maven-wrapper 发行件）保证可移植。
5. 镜像加速：Maven 阿里云 settings.xml；npm registry npmmirror。

## 14. GitHub 与交付物

- 仓库结构：backend/ frontend/ sql/ compose.yaml .gitignore README.md docs/（设计文档、报告）AI使用说明.md 对话记录.md。
- .gitignore 排除 target/ node_modules/ dist/ tools/ .idea/ *.iml；git 提交历史按里程碑组织、信息可读；README 含启动方式/账号表/技术栈。
 - GitHub：注册需邮箱验证码（git 全局邮箱 2948250300@qq.com），实现者无法代收 → 按用户授权放到最后教用户注册/建仓库/推送；此前本地 git 按里程碑提交。
- 源码 zip：排除 .git/target/node_modules/dist/tools，预计几百 KB，远小于 2M。
- SQL：sql/schema.sql + sql/data.sql 独立交付。
 - Word 报告：按模板填写（一引言/二需求分析/三系统设计/四系统实现/五系统测试/六部署与运行/七总结与展望+附录1目录结构/附录2建表SQL/附录3运行截图；格式：章标题黑体四号、小节黑体小四、正文宋体小四行距20磅、目录黑体小四；删除模板末尾格式要求段、更新目录页码）。所有演示/验证截图必须本机真实运行截取（浏览器截图），不得伪造或AI生成。
 - AI 披露：AI使用说明.md（如实写明使用 DeepSeek（DSH 助手）完成需求分析/设计/代码生成/测试数据生成/文档辅助）+ 对话记录.md（全部由实现者整理自本次会话，markdown，用户不参与）。

## 15. 验收与演示脚本

1. docker compose up -d --build 干净起整套 → http://localhost。
2. admin：仪表盘 → 基础数据浏览 → 新建教学班 → 审核教师提交的成绩（通过一个、驳回一个）→ 处理异议 → 全校统计图表 → 导出班级 Excel。
3. 教师：我的教学班 → 录入成绩（权重自动合成）→ 草稿 → 提交 → 班级分布图。
4. 学生：选课（演示满员/时间冲突/重复选的报错提示）→ 课表 → 成绩/GPA/排名 → 提异议 → 成绩单导出/打印。
5. 展示补考/重修/退选等既有测试数据记录。
6. 窗口缩到手机宽度：侧边栏变抽屉、表格横滑、卡片堆叠。
7. 核心规则单元测试通过：成绩合成/GPA/选课容量/时间冲突/归属限制。

## 16. 里程碑

 10 天预算（截止 2026-12-31）：第 1–6 天完成里程碑 0–6（系统全功能 + 全量数据可用），第 7–10 天完成 7–9（Docker 实测 / GitHub / 打包 / 报告）。模板已收到。

0. 环境准备（JDK/Maven/WSL2/Docker，可能重启）
1. 骨架：Boot4 后端 + Vite 前端 + git init + 登录/JWT/角色路由
2. schema.sql + 基础数据 CRUD（学院/专业/班级/学生/教师/课程/学期）
3. 开课 + 选课（全部校验规则 + 单元测试）
4. 成绩录入/审核/发布/修改留痕/异议/补考重修 + 操作日志
5. 统计图表 + Excel 导出 + 成绩单
6. data.sql 全量测试数据 + 端到端验证
7. Docker 化 + 本机实测部署 + README
8. GitHub 推送 + 源码 zip 打包
9. Word 报告（模板到后）+ AI 使用说明 + 对话记录导出

## 17. 留给实现者的部分

字段长度/索引细节、组件拆分与样式细节、错误文案措辞、测试数据的具体取值（在规模与分布约束内）、
单元测试的具体用例组织。核心业务规则（第 6 节）必须有单元测试覆盖。
