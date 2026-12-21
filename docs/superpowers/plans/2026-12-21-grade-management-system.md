# 大学成绩管理系统 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax. 标注 [lead] 的任务由主代理亲自执行（涉及 UAC/桌面浏览器/用户交互）；标注 [subagent] 的任务派子代理实现+评审。

**Goal:** 按设计文档建成三角色全业务闭环的成绩管理系统，全量测试数据，Docker 实测部署，交付源码/SQL/报告/AI披露。
**Architecture:** 前后端分离单体：Spring Boot 4 REST API（MyBatis-Plus + MySQL 8）+ Vue 3 SPA（Element Plus），JWT 无状态认证，服务层强制数据归属隔离；Docker Compose 三容器（db/backend/nginx）。
**Tech Stack:** Java 21, Spring Boot 4.1.4, MyBatis-Plus 3.5.19 (mybatis-plus-spring-boot4-starter), Spring Security + jjwt, MySQL 8.4, EasyExcel, Vue 3 + Vite + TypeScript + Pinia + Vue Router + Axios + Element Plus + ECharts, Docker Compose。
**Spec:** docs/superpowers/specs/2026-12-21-grade-management-design.md（唯一规则权威，实现前必读，尤其 §6 业务规则与 §8 表结构）

## Global Constraints
- 后端包名 `com.jxust.grade`；目录 backend/，前端 frontend/，SQL 在 sql/，工具在 tools/（gitignore，不进交付 zip）。
- 本机 JDK：tools/jdk-21；Maven：tools/maven（3.9.16）；每条 mvn 命令前设 `JAVA_HOME=<repo>/tools/jdk-21`。仓库提交 mvnw wrapper；Maven 阿里云镜像 settings.xml；npm registry https://registry.npmmirror.com。
- Spring Boot 4.1.4（parent）；mybatis-plus-spring-boot4-starter 3.5.19；MySQL 驱动 com.mysql:mysql-connector-j（Boot 管理版本）；jjwt 0.13.x（api/impl/jackson 三件）；lombok；easyexcel 4.x。
- 统一响应 Result{code,message,data}：0 成功 / 400 业务错误(中文 message) / 401 未认证 / 403 无权限 / 500 服务器错误。分页 ?page=1&size=10 → data{records,total,page,size}。API 前缀 /api。
- JWT：Authorization: Bearer，24h，无 refresh；BCrypt 存密码；演示密码统一 123456。
- 持久层：实体 @TableName/@TableId(type=IdType.AUTO)，Mapper 继承 BaseMapper<T>，分页用 MybatisPlusInterceptor+PaginationInnerInterceptor(DbType.MYSQL)；禁止 DDL 自动生成；sql/schema.sql 是唯一 schema 来源（14 表按 spec §8）。
- 数据隔离：教师仅本人教学班、学生仅本人记录；@PreAuthorize 角色控制 + 服务层归属校验双保险；越权抛 BizException(403, 中文)。
- 前端：Element Plus 中文 locale，主题高校蓝(#2563eb 系)；响应式断点 992px（侧边栏↔抽屉）；Axios 拦截器统一附 token、解包 Result、401 跳登录；错误用 ElMessage 中文提示。
- 金额/分数一律 BigDecimal；总分四舍五入 HALF_UP 保留 1 位小数；绩点=(total-50)/10 上限 5.0、<60 为 0；GPA 同课程重修取最高。
- 所有演示/验证截图必须本机真实运行截取，禁止伪造/AI 生成。git 每任务一提交，信息可读；target/ node_modules/ dist/ tools/ 永不入库。
- 截止 2026-12-31。报告封面：邓芸凡 / 1120245698 / 指导教师刘廷苍 / 专业班级待用户补充（写报告前问）。

## Review Focus
1. 并发抢课超卖：容量剩 1 时两人同时选 → 只能成功 1 个（Task 6 事务+唯一约束；Task 12 并发脚本实测）。
2. 越权访问：教师 A 操作教师 B 的教学班成绩、学生查他人成绩 → 403 中文错误，不泄露数据（Task 8 归属测试）。
3. JWT 过期/伪造 → 401 JSON（非 HTML 错误页），前端跳登录（Task 2 过滤器测试 + Task 3 拦截器）。
4. 舍入与绩点边界：89.95→90.0、59.94→59.9(不及格)、100→5.0 封顶、补考过按 60 绩点 1.0、重修取最高（Task 8 GradeCalcTest 精确断言）。
5. 手机宽度 375px：侧边栏变抽屉、表格横滑、卡片堆叠、无横向溢出（Task 11 实现 + Task 13 真机宽度截图验证）。

---

### Task 1: 环境准备 [lead]（里程碑 0）
**Files:** tools/jdk-21/、tools/maven/、.gitignore、git 首次提交（docs/）。
**Interfaces:** 后续所有任务使用 `JAVA_HOME=E:/javaweb大作业/tools/jdk-21` + `tools/maven/bin/mvn`（或 backend/mvnw）。
- [ ] 下载解压 Temurin 21 zip → tools/jdk-21（Adoptium API 失败则用清华 TUNA Adoptium 镜像）；Maven 3.9.16 zip → tools/maven。
- [ ] 验证：`tools/jdk-21/bin/java -version` 输出 21；`tools/maven/bin/mvn -v` 输出 3.9.16 + Java 21。
- [ ] WSL2：`wsl --install --no-distribution`（UAC 用户点同意；若要求重启，告知用户重启后继续）；验证 `wsl --status` 默认版本 2。
- [ ] Docker Desktop：`winget install -e --id Docker.DockerDesktop`；启动后用户点接受条款；验证 `docker version`、`docker compose version`。
- [ ] .gitignore（target/ node_modules/ dist/ tools/ .idea/ *.iml *.zip logs/）；git add docs .gitignore 并首次提交。

### Task 2: schema + 后端骨架 + 认证 [subagent]（里程碑 1 后端）
**Files:** Create: sql/schema.sql（14 表全量 DDL，utf8mb4，外键+索引，含 admin/教师T001/学生各 1 条开发种子，密码 BCrypt(123456)）；backend/pom.xml、backend/.mvn/wrapper/*、backend/mvnw*、backend/settings-aliyun.xml；src/main/java/com/jxust/grade/：GradeApplication、common/{Result,PageResult,BizException,GlobalExceptionHandler}、config/{SecurityConfig,MybatisPlusConfig}、security/{JwtUtil,JwtAuthFilter,LoginUser}、entity/SysUser、mapper/SysUserMapper、service/AuthService、controller/{AuthController,UserController}、dto/{LoginRequest,LoginResponse,UserInfo,ChangePasswordRequest}；application.yml（port 8080，datasource jdbc:mysql://localhost:3306/grade_db，jwt.secret 环境变量可覆盖，jwt.expire-hours=24）。Test: JwtUtilTest、AuthServiceTest、SecurityIntegrationTest（@SpringBootTest+MockMvc，DB 用 docker 起的 MySQL）。
**Interfaces (Produces):**
- `Result.ok()/ok(T)/fail(int,String)`；`PageResult.of(List<T> records,long total,int page,int size)`；`BizException(String)`→400、`BizException(int,String)`。
- `record LoginUser(Long id,String username,String role)` 作 SecurityContext principal；`JwtUtil.generate(LoginUser)`/`JwtUtil.parse(String)→LoginUser`（过期/伪造抛异常）。
- `AuthService.login(String,String)→LoginResponse(String token,UserInfo user)`；`record UserInfo(Long id,String username,String realName,String role)`；`AuthService.changePassword(Long userId,String old,String new)`。
- POST /api/auth/login（permitAll）；PUT /api/users/password（authenticated）；其余 /api/** authenticated；401/403 返回 JSON Result。
- BCrypt 种子哈希：写一次性测试用 BCryptPasswordEncoder.encode("123456") 打印，粘贴进 schema.sql（三条种子同哈希）。
**Steps:**
- [ ] 起 db：`docker run -d --name grade-db-dev -e MYSQL_ROOT_PASSWORD=root123 -e MYSQL_DATABASE=grade_db -p 3306:3306 -v <repo>/sql/schema.sql:/docker-entrypoint-initdb.d/01-schema.sql mysql:8.4`，等 healthy。（compose 正式版在 Task 13；此容器供开发/测试。）
- [ ] 写失败测试：JwtUtilTest（生成→解析往返一致；过期 token 抛异常）；AuthServiceTest（Mockito mock SysUserMapper：密码错→BizException("用户名或密码错误")；status 禁用→BizException；成功→token 非空+role 正确）。运行 `mvnw test` 确认编译失败/测试失败。
- [ ] 实现 pom/骨架/common/security/config/entity/mapper/service/controller 至测试通过。SecurityConfig：stateless、csrf 关、cors 允许 localhost:5173、JwtAuthFilter 在 UsernamePasswordAuthenticationFilter 前、AuthenticationEntryPoint/AccessDeniedHandler 写 JSON Result(401/403)。
- [ ] SecurityIntegrationTest（MockMvc）：无 token GET /api/students→401 JSON code=401；伪造 token→401；login 成功→code=0 有 token；错误密码→400 中文。Review Focus 3 在此钉住。
- [ ] `mvnw test` 全绿；`mvnw spring-boot:run` 起服务，curl POST /api/auth/login {admin,123456} 返回 token。提交。

### Task 3: 前端骨架 + 登录 + 角色布局 [subagent]（里程碑 1 前端）
**Files:** Create: frontend/（npm create vite@latest vue-ts 模板）；package.json 加 element-plus @element-plus/icons-vue pinia vue-router axios echarts；vite.config.ts（server.proxy /api→http://localhost:8080，port 5173）；src/api/{http.ts,auth.ts}、src/stores/auth.ts、src/router/index.ts、src/layouts/MainLayout.vue、src/views/login/LoginView.vue、src/views/error/{Forbidden403,NotFound404}.vue、src/styles/index.css、src/types/api.ts（Result/PageResult/LoginUser 等 TS 类型与后端一致）。
**Interfaces (Produces):**
- `http` axios 实例：baseURL '/api'；请求拦截附 Bearer；响应拦截：code!==0→ElMessage.error(message)+reject，401→auth.clear()+router.push('/login')；成功直接返回 data。
- `useAuthStore()`：{token,user,login(username,password),logout(),clear()}，persist localStorage key 'grade-auth'。
- 路由：/login 公开；/ 下 MainLayout，children 按 meta.roles 过滤（admin/teacher/student 三组，先放占位页）；守卫：无 token→/login，角色不符→/403。
- MainLayout：>=992px 固定侧边栏（按角色菜单），<992px el-drawer；顶栏用户下拉（改密对话框 PUT /users/password、退出）。
**Steps:**
- [ ] 脚手架 + 依赖安装（npmmirror）；`npm run build` 通过。
- [ ] 实现 http/store/router/layout/login；LoginView：居中卡片、校名标题、用户名密码表单校验、登录成功按角色跳 /admin /teacher /student 首页占位。
- [ ] 手动验证（ lead 协助截图）：dev 起前端+后端，admin/123456 登录进布局；错误密码弹中文错误；375px 宽侧边栏变抽屉。真实截图：登录页、主布局（桌面+手机宽）。提交。

### Task 4: 基础数据 CRUD 后端 [subagent]（里程碑 2）
**Files:** Create: entity/{Department,Major,ClassInfo,Student,Teacher,Course,Semester}、mapper/*Mapper（各继承 BaseMapper）、service/{DepartmentService,MajorService,ClassService,StudentService,TeacherService,CourseService,SemesterService}、controller/*Controller、dto/各查询与表单 DTO。Test: CourseServiceTest、StudentServiceTest、SemesterServiceTest。
**Interfaces:** 七资源统一：GET /api/{res}?page&size&keyword（ADMIN）→PageResult；POST /api/{res}；PUT /api/{res}/{id}；DELETE /api/{res}/{id}（被引用时 BizException("存在关联数据，无法删除")）。res∈departments/majors/classes/students/teachers/courses/semesters。
- StudentService.create：事务内建 sys_user(username=student_no,BCrypt(123456),role=STUDENT)+student；Teacher 同理 username=teacher_no。更新学号/工号同步 username。删除学生/教师级联删 sys_user（无业务记录时）。
- CourseService 校验：usual+experiment+final=100，各项 0..100；credit>0；category∈四枚举。SemesterService：is_current 全表唯一（设当前时清其他）；selection_start<=selection_end。
- 唯一码冲突（department.code/major.code/course.code/student_no/teacher_no/username）→BizException 中文「编码已存在」。
**Steps:**
- [ ] 失败测试：CourseServiceTest（权重和≠100→BizException；合法通过）；StudentServiceTest（create 同时插 sys_user，username=学号，密码 BCrypt 匹配 123456）；SemesterServiceTest（设当前学期清旧当前）。`mvnw test` 红。
- [ ] 实现实体/Mapper/Service/Controller（@PreAuthorize("hasRole('ADMIN')")，注意 JWT authority 存 ROLE_ 前缀）至绿。
- [ ] curl 冒烟：admin token 建学院→专业→班级→学生→课程→学期全链路成功；学生账号可登录。提交。

### Task 5: 基础数据前端 [subagent]（里程碑 2）
**Files:** Create: src/components/CrudTable.vue（通用：props columns/formFields/api{list,create,update,remove}，内含搜索框+el-table+分页+新增/编辑对话框+删除确认）、src/api/{department,major,class,student,teacher,course,semester}.ts、src/views/admin/{Departments,Majors,Classes,Students,Teachers,Courses,Semesters}.vue、src/router 注册。
**Interfaces:** CrudTable 被 7 个视图复用；api 模块函数签名 list(params)/create(dto)/update(id,dto)/remove(id) 与 Task 4 端点一致；下拉数据（学院/专业/班级）用各 api list 全量（size=1000）。
**Steps:**
- [ ] 实现 CrudTable + 7 视图（表单校验：权重和=100 即时提示、必填、编码唯一后端报错透传）；学生/教师表单含「初始密码 123456」提示。
- [ ] `npm run build` 通过；dev 手动走一遍增删改查+分页+搜索；真实截图 2-3 张（学生管理、课程管理）。提交。

### Task 6: 开课 + 选课后端 [subagent]（里程碑 3，核心规则）
**Files:** Create: entity/{TeachingClass,Enrollment}、mapper/{TeachingClassMapper,EnrollmentMapper}、service/{TeachingClassService,EnrollmentService}、controller/{TeachingClassController,EnrollmentController}、dto/*。Test: EnrollmentServiceTest（全部选课规则）、TeachingClassServiceTest。
**Interfaces:**
- TeachingClass CRUD（ADMIN）：/api/teaching-classes；创建校验 capacity>0、day_of_week 1..7、1<=start_section<=end_section<=12、教师/课程/学期存在；同学期同教师时间冲突也拒绝。
- GET /api/teaching-classes/available（STUDENT）：当前学期可选列表，附已选人数/是否已选/冲突标记/归属符合标记。
- `EnrollmentService.select(Long studentId,Long teachingClassId)`：@Transactional；规则顺序与中文文案：窗口外→"不在选课时间窗口内"；满员→"容量已满"；时间冲突→"上课时间冲突"；重复→"已选过该教学班"；归属不符→"该课程仅限开课学院学生选修"；曾修同 course 已发布不及格(含补考未过)→is_retake=true。容量判断用 count+唯一约束兜底（Review Focus 1）。
- `EnrollmentService.withdraw(Long studentId,Long enrollmentId)`：窗口内且（无 grade 或 grade.status=DRAFT）→status=WITHDRAWN；否则 BizException("成绩已提交，不可退选"/"不在选课时间窗口内")。归属校验：非本人→403。
- POST /api/enrollments {teachingClassId}（STUDENT）；DELETE /api/enrollments/{id}（STUDENT）；GET /api/enrollments/my（STUDENT）；GET /api/enrollments/schedule（STUDENT，当前学期周节次网格数据）；GET /api/enrollments?teachingClassId&studentId&page（ADMIN/教师限本人班）。
**Steps:**
- [ ] 失败测试 EnrollmentServiceTest（Mockito）：窗口外/满员/冲突(区间重叠含端点相等，相邻节次不冲突)/重复/公共课全校可选/专业课限本院/重修标记/退选窗口/退选成绩态/越权 403 —— 每规则至少 1 例，断言中文文案。`mvnw test` 红。
- [ ] 实现至绿；TeachingClassServiceTest（时间冲突拒绝、参数边界）。
- [ ] curl 冒烟：学生选课成功/满员报错/冲突报错；退选成功与禁止。提交。

### Task 7: 选课前端 [subagent]（里程碑 3）
**Files:** Create: src/api/{teachingClass,enrollment}.ts、src/views/student/{SelectionCenter,MySchedule}.vue、src/views/admin/{TeachingClasses,Enrollments}.vue、router 注册。
**Interfaces:** 复用 Task 6 端点；SelectionCenter 用 available 列表的标记即时显示「已满/冲突/限本院」并禁用按钮；MySchedule 周 1-7 × 节 1-12 网格（小屏横滑）。
**Steps:**
- [ ] 实现四视图：选课中心（搜索/筛选/选退按钮+后端错误 ElMessage）、我的课表（网格着色按课程）、admin 开课管理（CrudTable 模式+教师/课程/学期下拉）、选课结果（按教学班查名单）。
- [ ] build 通过；dev 实测选课/退选/满员提示；真实截图：选课中心、课表。提交。

### Task 8: 成绩全流程后端 [subagent]（里程碑 4，核心规则）
**Files:** Create: entity/{Grade,GradeChangeLog,GradeAppeal,SysOperationLog}、mapper/*、service/{GradeService,AppealService,GradeCalc,StatsService(留接口Task10实现)}、controller/{GradeController,AppealController}、common/{Log,LogAspect}（AOP @Log 记 sys_operation_log：模块/动作/操作人/IP）、dto/{ScoreInput,ReviewRequest,ChangeRequest,AppealRequest,...}。Test: GradeCalcTest、GradeServiceTest、AppealServiceTest。
**Interfaces:**
- `record ScoreInput(BigDecimal usualScore,BigDecimal experimentScore,BigDecimal finalScore)`（权重 0 项可 null）。
- `GradeCalc`（静态）：`totalOf(ScoreInput,Course weights)→BigDecimal`（HALF_UP 1 位；权重>0 项缺→null 草稿）；`effectiveTotal(Grade)→BigDecimal`（补考过=60 否则 total）；`pointOf(BigDecimal effective)→BigDecimal`（<60→0；否则 min((x-50)/10,5.0)，2 位）；`gpaOf(List<GpaItem>)→BigDecimal`（record GpaItem(Long courseId,BigDecimal effectiveTotal,BigDecimal credit)；同 courseId 取最高 effective；Σ点*学分/Σ学分，2 位 HALF_UP；空→0）。
- GradeService：`saveDraft(teacherUserId,gradeId,ScoreInput)`（仅本人班+DRAFT）；`submit(teacherUserId,gradeId)`（权重>0 项齐全 0..100→SUBMITTED+submitted_at）；`review(adminUserId,gradeId,approved,rejectReason)`（SUBMITTED→PUBLISHED+published_at 或 →DRAFT+reject_reason）；`changePublished(adminUserId,gradeId,ScoreInput,reason)`（仅 PUBLISHED；重算 total/point；逐字段写 grade_change_log）；`enterMakeup(teacherUserId,gradeId,BigDecimal)`（total<60 才有资格；>=60→is_makeup_passed=true）。
- 成绩记录随选课自动创建（EnrollmentService.select 内插 grade DRAFT，Task 6 已留钩子则在此补全）；退选时 DRAFT 成绩一并删。
- AppealService：`create(studentUserId,gradeId,reason)`（仅本人 PUBLISHED 成绩；每 grade 限 1 条→"已提交过异议"）；`teacherHandle(teacherUserId,appealId,reject,text)`（reject→REJECTED+reply 必填；否则记 teacher_opinion 仍 PENDING）；`adminHandle(adminUserId,appealId,accept,reply,newScores?)`（accept→先 changePublished 再 ACCEPTED；否则 REJECTED+reply）。
- 端点：GET /api/grades（角色过滤分页）、GET /api/grades/my（学生，含 GPA/排名由 StatsService）、PUT /api/grades/{id}、POST /api/grades/{id}/submit、POST /api/grades/{id}/review、POST /api/grades/{id}/change、POST /api/grades/{id}/makeup；POST /api/appeals、GET /api/appeals、POST /api/appeals/{id}/teacher-handle、POST /api/appeals/{id}/admin-handle。
**Steps:**
- [ ] 失败测试 GradeCalcTest：89.95→90.0；59.94→59.9 且 point 0；60→1.0；95→4.5；100→5.0；105 不可能(入参校验)；补考过 effective=60 point=1.0；GPA 重修取最高（同课 55 与 80 取 80）；空列表→0。GradeServiceTest：状态机非法迁移拒绝、教师越权 403（Review Focus 2）、submit 缺项拒绝、权重 0 项 null 合法、changePublished 非 ADMIN 拒绝+留痕断言、makeup 资格校验。AppealServiceTest：重复异议拒绝、教师驳回必填答复、转教务仍 PENDING、ADMIN accept 联动改分。`mvnw test` 红。
- [ ] 实现至绿；LogAspect 用 @Around 注解切面，请求 IP 从 HttpServletRequest 取。
- [ ] curl 冒烟全链路：教师录草稿→提交→admin 通过→学生可见；驳回→DRAFT；改分留痕；异议三态。提交。

### Task 9: 成绩前端 [subagent]（里程碑 4）
**Files:** Create: src/api/{grade,appeal}.ts、src/views/teacher/{MyClasses,GradeEntry,ClassStats(图表Task11),Appeals}.vue、src/views/admin/{GradeReview,GradeChange(对话框组件),Appeals,OperationLogs}.vue、src/views/student/{MyGrades,Appeals,Transcript(打印页Task11)}.vue、router 注册。
**Interfaces:** GradeEntry 可编辑表格（el-table 内 el-input-number 0..100 step 0.5），前端按课程权重即时预览 total（与后端同公式），权重 0 列禁用显示「免填」；保存草稿/提交按钮；被驳回显示 reject_reason 红条。GradeReview：待审列表+单个/批量通过+驳回对话框(理由必填)。学生 MyGrades：学期筛选、GPA/已获学分/班级排名卡片、补考/重修标签、提异议入口。
**Steps:**
- [ ] 实现教师/教务/学生成绩与异议视图 + 操作日志页（admin，分页表格）。
- [ ] build 通过；dev 实测录入→提交→审核→发布→异议全链路（用开发种子数据）；真实截图：成绩录入、审核、我的成绩。提交。

### Task 10: 统计 + 导出后端 [subagent]（里程碑 5）
**Files:** Create: service/StatsService（实现）、service/ExportService、controller/{StatsController,ExportController}、dto/stats/*。Test: StatsServiceTest、ExportServiceTest。
**Interfaces:**
- GET /api/stats/overview（ADMIN：学生/教师/课程/教学班数、当前学期选课数、待审成绩数、待处理异议数）；/api/stats/by-department（各学院平均分/及格率/GPA）；/api/stats/by-class?classId（班级 GPA 排名/分布）；/api/stats/course?teachingClassId（教师限本人：分布桶[<60,60-69,70-79,80-89,90-100]/平均/及格率/优秀率）；/api/stats/student/me（GPA/已获学分/班级排名/学期趋势）；/api/stats/semester-trend（ADMIN 各学期平均 GPA）。统计只算 PUBLISHED（含补考按 60）。
- GET /api/exports/grades?teachingClassId（ADMIN/教师本人班）→EasyExcel 班级成绩表（学号/姓名/平时/实验/期末/总分/绩点/状态/补考重修标注）；GET /api/exports/transcript（STUDENT）→个人成绩单 Excel（按学期分组，标注补考/重修，含 GPA 汇总行）。响应 application/vnd.openxmlformats-officedocument.spreadsheetml.sheet，Content-Disposition attachment。
**Steps:**
- [ ] 失败测试：StatsServiceTest（mock mapper 返回固定成绩集→分布桶计数/及格率/优秀率/GPA 排名精确断言；重修取最高参与班级均分）；ExportServiceTest（导出流非空、表头含「补考」「重修」标注列）。红→实现→绿。
- [ ] curl 冒烟各 stats 端点 + 下载两个 Excel 打开验证。提交。

### Task 11: 统计前端 + 仪表盘 + 成绩单 [subagent]（里程碑 5）
**Files:** Create: src/api/{stats,export}.ts、src/components/charts/{Histogram,BarRank,PieRate,LineTrend}.vue（ECharts 封装，resize 自适应）、src/views/admin/{Dashboard,SchoolStats}.vue、src/views/teacher/ClassStats.vue（补图表）、src/views/student/Transcript.vue（打印页：@media print 隐藏导航、A4 排版、校名抬头、补考/重修标注、GPA 汇总、打印按钮 window.print）、router 注册、首页占位替换为各角色 Dashboard/入口。
**Steps:**
- [ ] 实现图表组件与视图；仪表盘概览卡片+四图；成绩单打印页与 Excel 下载按钮（blob 下载）。
- [ ] build 通过；dev 实测图表渲染/打印预览/下载；375px 宽验证抽屉+横滑+堆叠（Review Focus 5）；真实截图：仪表盘、分布图、成绩单打印页、手机宽布局。提交。

### Task 12: 全量测试数据 + 端到端 [subagent+lead截图]（里程碑 6）
**Files:** Create: tools/gen-data.mjs（Node，mulberry32 种子 PRNG，中文姓名池，按 spec §11 规模与分布生成 sql/data.sql：3学院/6专业/12班/120学生/20教师/30课程/2学期/~40教学班/~1500选课/全量成绩，状态全覆盖，~8% 不及格含极端值，账号 admin/T001..T020/学号 密码 123456 同哈希）；sql/data.sql（生成产物，入库）。
**Steps:**
- [ ] 写生成器；data.sql 开头 SET FOREIGN_KEY_CHECKS=0 + TRUNCATE 全表（可重复导入）+ 按 FK 顺序 INSERT + 结尾恢复检查；BCrypt 哈希沿用 schema.sql 种子。
- [ ] 导入开发库：`docker exec -i grade-db-dev mysql -uroot -proot123 grade_db < sql/data.sql` 两次验证可重复；行数断言（student=120、enrollment≈1500、grade 与选课匹配）。
- [ ] 端到端脚本（curl/Node）：三角色登录→按 spec §15 演示脚本全走一遍；并发抢课：容量 1 的教学班 10 并发 select 恰 1 成功（Review Focus 1）；越权用例 403；过期 token 401。
- [ ] lead 用真实数据补采关键截图（成绩审核/统计/异议/补考重修记录）。提交 data.sql 与生成器（生成器在 tools/ 不入库？——入库 scripts/gen-data.mjs 以便复现，tools/ 仅放 JDK/Maven；调整：生成器放 scripts/）。

### Task 13: Docker 化 + 实测 + README [lead]（里程碑 7）
**Files:** Create: compose.yaml、backend/Dockerfile（maven:3.9-eclipse-temurin-21 多阶段，COPY settings-aliyun.xml，mvnw package -DskipTests → eclipse-temurin:21-jre）、frontend/Dockerfile（node:24-alpine npmmirror build → nginx:alpine）、frontend/nginx.conf（SPA try_files + /api 反代 backend:8080）、.dockerignore、README.md（启动/账号表/技术栈/端口/目录结构）。
**Steps:**
- [ ] 停开发容器；`docker compose down -v && docker compose up -d --build`（db 挂载 sql/schema.sql+data.sql 自动初始化，healthcheck，backend depends_on healthy）。
- [ ] 验证：三容器 healthy；curl http://localhost/api/auth/login 成功；浏览器 http://localhost 完整走 §15 演示脚本；采集全套真实截图（桌面+375px，存 docs/screenshots/）。
- [ ] 重启复验：compose down（保留卷）→up，数据仍在；down -v→up 自动重建全量数据。README 实测命令逐条跑通。提交。

### Task 14: GitHub + 源码 zip [lead+用户]（里程碑 8）
**Steps:**
- [ ] 教用户注册 GitHub（邮箱验证码无法代收）：给用户分步指引；用户建空仓库后提供仓库 URL；推送用用户提供的 PAT 或用户自推（git remote add origin + push -u main）。
- [ ] 打包 zip：排除 .git/target/node_modules/dist/tools/downloads/*.zip；含 backend(含mvnw)/frontend/sql/scripts/compose.yaml/README/docs(设计文档+报告+截图)/AI使用说明.md/对话记录.md；验证解压后 <2M 且 mvnw 可编译（抽验）。
- [ ] 提交最终 tag v1.0.0。

### Task 15: Word 报告 + AI 披露 [lead]（里程碑 9）
**Files:** Create: docs/设计报告.docx（按 D:/cxdownload/Java Web课程设计报告模板 .docx 填写）、AI使用说明.md、对话记录.md（全程由 lead 从会话整理，里程碑节点增量追加）、docs/diagrams/{er.svg→png,architecture.svg→png}（代码绘制，非 AI 生图）。
**Steps:**
- [ ] 先问用户专业班级（封面唯一缺口）；python-docx 按模板样式填写：封面（题目/专业班级/姓名/学号）、七章正文（引言/需求分析/系统设计含E-R图与14表结构/系统实现含关键代码与Mapper接口/系统测试含用例表与真实截图/部署与运行/总结展望）、附录1目录结构/附录2建表SQL/附录3运行截图；章标题黑体四号、小节黑体小四、正文宋体小四行距20磅；删除模板格式要求段；目录页码更新（TOC 域置 dirty 供 Word 打开时更新）。
- [ ] AI使用说明.md：如实列 DeepSeek（DSH 助手）用于需求分析/设计/全部代码/测试数据/文档，人工参与点（选题/确认/注册GitHub）；对话记录.md：完整整理本会话关键往返（markdown）。
- [ ] 终验：对照任务书六项要求+spec §15 逐条核对；报告与系统实际一致；交付物清单齐全。present 交付。

## Self-Review 记录
- Spec 覆盖：§5 角色→Task2/4-11；§6 规则→Task6/8 测试；§7 页面→Task3/5/7/9/11；§8 表→Task2 schema；§9 API→各任务端点；§10 响应式→Task3/11/13；§11 数据→Task12；§12 Docker→Task13；§13 环境→Task1；§14 交付→Task14/15；§15 验收→Task12/13。无缺口。
- 类型一致性：Result/PageResult/LoginUser/ScoreInput/GpaItem 前后任务签名一致；前端 TS 类型与后端 DTO 对齐（Task3 types/api.ts）。
- Review Focus 5 条均已落到 owning task 的测试/验证步骤。