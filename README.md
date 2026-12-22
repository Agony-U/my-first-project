# 大学成绩管理系统

面向高校教学场景的成绩管理系统，覆盖「基础数据 → 开课选课 → 成绩录入审核 → 异议处理 → 补考重修 → 统计导出」完整业务闭环。支持教务管理员、教师、学生三种角色，具备响应式布局与友好的中文交互体验。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 后端 | Spring Boot 4.1.4 · Java 21 · Spring Security + JWT · MyBatis-Plus 3.5.19 · MySQL 8.4 |
| 前端 | Vue 3 · Vite · TypeScript · Element Plus · Pinia · ECharts · Axios |
| 导出 | EasyExcel 4.0.3（班级成绩表 / 个人成绩单 .xlsx） |
| 部署 | Docker Compose（db + backend + frontend 三服务，Nginx 反向代理） |
| 构建 | Maven 3.9（阿里云镜像）· npm（npmmirror 镜像） |

## 功能特性

- **教务管理员（ADMIN）**：学院/专业/班级/学生/教师/课程/学期七类基础数据 CRUD；新建教学班（开课）；审核教师提交的成绩（通过即发布、驳回退回草稿）；发布后改分（逐字段留痕）；处理学生异议（认可并改分 / 驳回）；全校统计仪表盘（学院/班级/课程/学期趋势）；导出班级成绩表；操作日志审计。
- **教师（TEACHER）**：我的教学班；按课程权重录入成绩（平时/实验/期末自动合成总分，权重 0 项免填）；保存草稿 / 提交审核；班级成绩分布与排名统计；处理学生异议（驳回 / 认可转教务）；导出本人教学班成绩表。
- **学生（STUDENT）**：选课中心（选课窗口/容量/时间冲突/归属/重修校验，即时提示）；我的课表（周网格）；我的成绩（GPA、已获学分、班级/专业排名，仅展示已发布）；提交成绩异议；个人成绩单（按学期分组、补考/重修标注、GPA 汇总，支持打印与 Excel 导出）。

## 界面与交互体验

- **统一视觉规范**：全局设计令牌（颜色、圆角、阴影、间距）与卡片式信息层级；403/404 使用统一的错误页；面包屑 + 页面过渡动画让导航路径清晰可见。
- **登录体验**：两栏品牌登录页，内置管理员 / 教师 / 学生三组演示账号一键填充；未登录访问任意页面会跳转 `/login?redirect=…`，登录后自动回到原页面；已登录访问 `/login` 会回到对应角色首页。
- **角色首页**：管理员仪表盘以 KPI 数据卡 + 图表呈现全校概览；学生/教师首页提供个人 Hero 概览与常用入口。
- **响应式布局**：≥992px 为固定侧边菜单；<992px 自动切换为抽屉菜单，点击菜单项即关闭；表格可横向滚动，移动端 375px 视口下登录、首页、成绩、课表均可正常使用。
- **细节与防错**：已有人选课的教学班在编辑时锁定课程 / 教师 / 学期字段；表格加载带请求序号，丢弃乱序旧响应；表单字段前后端双重校验并给出中文提示；401 统一清空登录态并携带 redirect 跳转登录页。
- **加载性能**：ECharts 按需注册（柱/线/饼图与所需组件），Vite `manualChunks` 拆分第三方依赖，构建产物各 chunk 均 < 500KB（无 Vite 大 chunk 告警）。

## 快速开始

### 方式一：Docker 一键部署（推荐演示）

前置：安装 Docker Desktop（WSL2 后端）。

```bash
docker compose up -d --build
```

- 首次启动自动从 `sql/schema.sql` + `sql/data.sql` 初始化数据库（含全量测试数据）。
- 等待后端就绪（约 10–20 秒）后访问 **http://localhost** 。
- 数据库映射本机 3308（避开本机已有 MySQL），后端 8080，前端 80。
- 停止：`docker compose down`；如需重新初始化数据：`docker compose down -v` 后再 `up`。
- 已实测（2026-12-23）：`docker compose up -d --build` 后 3 个容器均 Up（db healthy），经 http://localhost 登录管理员/学生均正常，仪表盘统计数据正确。

### 方式二：本地开发

前置：JDK 21、Maven 3.9、Node 24、MySQL 8.4。

```bash
# 1. 初始化数据库（创建 grade_db 并导入全量测试数据）
mysql -u root -p < sql/schema.sql
mysql -u root -p grade_db < sql/data.sql

# 2. 启动后端（默认连接 localhost:3306/grade_db，root/root123）
cd backend
mvn spring-boot:run

# 3. 启动前端（开发服务器 5173，代理 /api → localhost:8080）
cd frontend
npm install
npm run dev
```

访问 http://localhost:5173 。后端数据源可用环境变量 `SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` 覆盖。

## 演示账号

所有账号密码统一为 **`123456`** 。

| 角色 | 账号 | 姓名 | 说明 |
| --- | --- | --- | --- |
| 教务管理员 | `admin` | 系统管理员 | 全部管理权限 |
| 教师 | `T001` … `T020` | 如 T001 钟柔、T015 谭伟 | 仅本人教学班 |
| 学生 | 学号（如 `2023010102`） | 如 2023010102 张伟 | 仅本人记录 |

学生学号范围 `2023010101` … `2024060210`（120 人，2023/2024 级各 6 专业 2 班）。

## 测试数据规模

3 学院 · 6 专业 · 12 班级 · 120 学生 · 20 教师 · 30 课程（公共必修/公共选修/专业必修/专业选修四类齐全）· 2 学期 · 40 教学班 · 1534 选课 · 1512 成绩记录。

成绩状态全覆盖：草稿 / 已提交 / 已发布 / 被驳回 / 补考通过 / 补考未过 / 重修；异议含待处理（部分带教师意见）/ 已认可 / 已驳回；选课含已选 / 已退选。分数按种子伪随机近似正态分布生成，约 8% 不及格，含满分与低分极端值，保证统计图表与排名有区分度。数据由 `scripts/gen-data.mjs`（固定种子）可复现生成。

## 核心业务规则

- **成绩合成**：总分 = 平时×权重 + 实验×权重 + 期末×权重（权重和 = 100），保留 1 位小数；权重为 0 的分数项免填。
- **绩点**：(总分 − 50) / 10，上限 5.0，总分 < 60 绩点为 0；GPA = Σ(绩点×学分) / Σ学分，同课程重修取最高分参与。
- **补考**：补考通过按 60 记（绩点 1.0，标注「补考」）；补考未过须重修。
- **成绩状态机**：草稿 → 已提交 → 已发布（教务审核通过即发布，驳回退回草稿并附理由）；已发布成绩仅教务可改分，且逐字段留痕。
- **选课校验**：选课时间窗口 → 容量 → 时间冲突（同天节次区间重叠）→ 重复 → 归属（公共课全校可选、专业课限开课学院）→ 重修；并发抢课通过教学班行锁（`FOR UPDATE`）串行化，杜绝超卖。
- **异议**：每条成绩限 1 条异议；教师可驳回（必填答复）或认可转教务；改分仅教务执行，处理后置为已认可。

## 项目结构

```
.
├── backend/            # Spring Boot 后端（Maven）
│   ├── src/main/java/com/jxust/grade/   # controller/service/mapper/entity/dto/security/config
│   ├── src/main/resources/application.yml
│   ├── src/test/java/                   # 250 单元 + 集成测试
│   ├── Dockerfile
│   └── pom.xml
├── frontend/           # Vue 3 前端（Vite + TS）
│   ├── src/{api,views,components,layouts,router,stores,types,styles}
│   ├── Dockerfile
│   └── nginx.conf
├── sql/
│   ├── schema.sql      # 14 表建表语句（唯一 schema 来源）
│   └── data.sql        # 全量测试数据
├── scripts/
│   ├── gen-data.mjs    # 测试数据生成器（固定种子，可复现）
│   └── e2e.mjs         # 端到端演示脚本
├── docs/               # 设计文档、运行截图、AI 使用说明、对话记录
├── compose.yaml        # Docker 编排（db + backend + frontend）
└── README.md
```

## 测试

```bash
cd backend
mvn test          # 250 测试（成绩计算/选课规则/并发/权限隔离/统计/导出/端到端集成）
```

前端类型检查与构建：`cd frontend && npm run build`（vue-tsc + vite build）。

## 交付物

- 项目源代码（不含 `target/`、`node_modules/`、`dist/`）。
- 数据库建表语句 `sql/schema.sql` 与测试数据 `sql/data.sql`。
- 设计报告（Word，见 `docs/`）。
- AI 使用说明与对话记录（见 `docs/AI使用说明.md`、`docs/对话记录.md`）。

## 仓库

GitHub：https://github.com/Agony-U/my-first-project （Public 仓库，可匿名访问）

## 许可

本项目为高校《Java Web 应用》课程设计作业，仅供教学演示使用。