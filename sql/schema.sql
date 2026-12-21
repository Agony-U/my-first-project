-- ============================================================
-- 大学成绩管理系统 数据库建表脚本（唯一 DDL 来源）
-- 依据: docs/superpowers/specs/2026-12-21-grade-management-design.md §8
-- MySQL 8.x / InnoDB / utf8mb4；可重复执行（先按依赖倒序删表）
-- 开发种子: admin / T001 / 2023010101，密码均为 123456（BCrypt）
-- ============================================================
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS grade_db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE grade_db;

DROP TABLE IF EXISTS sys_operation_log;
DROP TABLE IF EXISTS grade_appeal;
DROP TABLE IF EXISTS grade_change_log;
DROP TABLE IF EXISTS grade;
DROP TABLE IF EXISTS enrollment;
DROP TABLE IF EXISTS teaching_class;
DROP TABLE IF EXISTS semester;
DROP TABLE IF EXISTS course;
DROP TABLE IF EXISTS teacher;
DROP TABLE IF EXISTS student;
DROP TABLE IF EXISTS class_info;
DROP TABLE IF EXISTS major;
DROP TABLE IF EXISTS department;
DROP TABLE IF EXISTS sys_user;

-- 1. 用户表
CREATE TABLE sys_user (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username    VARCHAR(50)  NOT NULL COMMENT '登录名：admin/教师工号/学号',
    password    VARCHAR(100) NOT NULL COMMENT 'BCrypt 哈希',
    role        ENUM('ADMIN','TEACHER','STUDENT') NOT NULL COMMENT '角色',
    real_name   VARCHAR(50)  NOT NULL COMMENT '真实姓名',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- 2. 院系表
CREATE TABLE department (
    id    BIGINT      NOT NULL AUTO_INCREMENT COMMENT '院系ID',
    code  VARCHAR(20) NOT NULL COMMENT '院系代码',
    name  VARCHAR(50) NOT NULL COMMENT '院系名称',
    PRIMARY KEY (id),
    UNIQUE KEY uk_department_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='院系表';

-- 3. 专业表
CREATE TABLE major (
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '专业ID',
    department_id BIGINT      NOT NULL COMMENT '所属院系',
    code          VARCHAR(20) NOT NULL COMMENT '专业代码',
    name          VARCHAR(50) NOT NULL COMMENT '专业名称',
    duration      TINYINT     NOT NULL DEFAULT 4 COMMENT '学制（年）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_major_code (code),
    KEY idx_major_department (department_id),
    CONSTRAINT fk_major_department FOREIGN KEY (department_id) REFERENCES department (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='专业表';

-- 4. 班级表
CREATE TABLE class_info (
    id       BIGINT      NOT NULL AUTO_INCREMENT COMMENT '班级ID',
    major_id BIGINT      NOT NULL COMMENT '所属专业',
    name     VARCHAR(50) NOT NULL COMMENT '班级名称，如「计科2301」',
    grade    SMALLINT    NOT NULL COMMENT '入学年份，如 2023',
    PRIMARY KEY (id),
    KEY idx_class_info_major (major_id),
    CONSTRAINT fk_class_info_major FOREIGN KEY (major_id) REFERENCES major (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='班级表';

-- 5. 学生表
CREATE TABLE student (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '学生ID',
    user_id         BIGINT      NOT NULL COMMENT '关联登录用户',
    student_no      VARCHAR(20) NOT NULL COMMENT '学号',
    name            VARCHAR(50) NOT NULL COMMENT '姓名',
    gender          ENUM('男','女') NULL COMMENT '性别',
    class_id        BIGINT      NOT NULL COMMENT '所属班级',
    enrollment_year SMALLINT    NOT NULL COMMENT '入学年份',
    status          ENUM('在读','休学','毕业') NOT NULL DEFAULT '在读' COMMENT '学籍状态',
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_user (user_id),
    UNIQUE KEY uk_student_no (student_no),
    KEY idx_student_class (class_id),
    CONSTRAINT fk_student_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_student_class FOREIGN KEY (class_id) REFERENCES class_info (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学生表';

-- 6. 教师表
CREATE TABLE teacher (
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '教师ID',
    user_id       BIGINT      NOT NULL COMMENT '关联登录用户',
    teacher_no    VARCHAR(20) NOT NULL COMMENT '教师工号',
    name          VARCHAR(50) NOT NULL COMMENT '姓名',
    gender        ENUM('男','女') NULL COMMENT '性别',
    title         VARCHAR(20) NULL COMMENT '职称：教授/副教授/讲师/助教',
    department_id BIGINT      NOT NULL COMMENT '所属院系',
    PRIMARY KEY (id),
    UNIQUE KEY uk_teacher_user (user_id),
    UNIQUE KEY uk_teacher_no (teacher_no),
    KEY idx_teacher_department (department_id),
    CONSTRAINT fk_teacher_user FOREIGN KEY (user_id) REFERENCES sys_user (id),
    CONSTRAINT fk_teacher_department FOREIGN KEY (department_id) REFERENCES department (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教师表';

-- 7. 课程表
CREATE TABLE course (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '课程ID',
    code              VARCHAR(20)  NOT NULL COMMENT '课程代码',
    name              VARCHAR(100) NOT NULL COMMENT '课程名称',
    credit            DECIMAL(3,1) NOT NULL COMMENT '学分',
    hours             SMALLINT     NOT NULL COMMENT '学时',
    category          ENUM('PUBLIC_REQUIRED','MAJOR_REQUIRED','MAJOR_ELECTIVE','PUBLIC_ELECTIVE') NOT NULL COMMENT '课程类别',
    department_id     BIGINT       NOT NULL COMMENT '开课院系',
    usual_weight      TINYINT      NOT NULL DEFAULT 20 COMMENT '平时成绩权重%',
    experiment_weight TINYINT      NOT NULL DEFAULT 20 COMMENT '实验成绩权重%',
    final_weight      TINYINT      NOT NULL DEFAULT 60 COMMENT '期末成绩权重%',
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_code (code),
    KEY idx_course_department (department_id),
    CONSTRAINT fk_course_department FOREIGN KEY (department_id) REFERENCES department (id),
    CONSTRAINT chk_course_weights CHECK (usual_weight + experiment_weight + final_weight = 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='课程表';

-- 8. 学期表
CREATE TABLE semester (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '学期ID',
    name            VARCHAR(20) NOT NULL COMMENT '学期名称，如 2025-2026-1',
    start_date      DATE        NOT NULL COMMENT '开学日期',
    end_date        DATE        NOT NULL COMMENT '结束日期',
    selection_start DATETIME    NULL COMMENT '选课开始时间',
    selection_end   DATETIME    NULL COMMENT '选课结束时间',
    is_current      TINYINT     NOT NULL DEFAULT 0 COMMENT '是否当前学期 1是 0否',
    PRIMARY KEY (id),
    UNIQUE KEY uk_semester_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='学期表';

-- 9. 教学班表
CREATE TABLE teaching_class (
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '教学班ID',
    course_id     BIGINT      NOT NULL COMMENT '课程',
    teacher_id    BIGINT      NOT NULL COMMENT '授课教师',
    semester_id   BIGINT      NOT NULL COMMENT '学期',
    capacity      INT         NOT NULL COMMENT '容量',
    day_of_week   TINYINT     NOT NULL COMMENT '星期几 1-7',
    start_section TINYINT     NOT NULL COMMENT '开始节次',
    end_section   TINYINT     NOT NULL COMMENT '结束节次',
    weeks         VARCHAR(20) NOT NULL COMMENT '上课周次，如「1-16周」',
    location      VARCHAR(100) NULL COMMENT '上课地点',
    status        ENUM('选课中','进行中','已结束') NOT NULL DEFAULT '选课中' COMMENT '教学班状态',
    PRIMARY KEY (id),
    KEY idx_teaching_class_course (course_id),
    KEY idx_teaching_class_teacher (teacher_id),
    KEY idx_teaching_class_semester (semester_id),
    CONSTRAINT fk_teaching_class_course FOREIGN KEY (course_id) REFERENCES course (id),
    CONSTRAINT fk_teaching_class_teacher FOREIGN KEY (teacher_id) REFERENCES teacher (id),
    CONSTRAINT fk_teaching_class_semester FOREIGN KEY (semester_id) REFERENCES semester (id),
    CONSTRAINT chk_teaching_class_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_teaching_class_section CHECK (start_section <= end_section)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='教学班表';

-- 10. 选课表
CREATE TABLE enrollment (
    id               BIGINT   NOT NULL AUTO_INCREMENT COMMENT '选课ID',
    student_id       BIGINT   NOT NULL COMMENT '学生',
    teaching_class_id BIGINT  NOT NULL COMMENT '教学班',
    status           ENUM('SELECTED','WITHDRAWN') NOT NULL DEFAULT 'SELECTED' COMMENT '选课状态',
    is_retake        TINYINT  NOT NULL DEFAULT 0 COMMENT '是否重修 1是 0否',
    selected_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '选课时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_enrollment_student_class (student_id, teaching_class_id),
    KEY idx_enrollment_teaching_class (teaching_class_id),
    CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT fk_enrollment_teaching_class FOREIGN KEY (teaching_class_id) REFERENCES teaching_class (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='选课表';

-- 11. 成绩表
CREATE TABLE grade (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '成绩ID',
    enrollment_id    BIGINT       NOT NULL COMMENT '选课记录',
    usual_score      DECIMAL(4,1) NULL COMMENT '平时成绩',
    experiment_score DECIMAL(4,1) NULL COMMENT '实验成绩',
    final_score      DECIMAL(4,1) NULL COMMENT '期末成绩',
    total_score      DECIMAL(4,1) NULL COMMENT '总评成绩',
    grade_point      DECIMAL(3,2) NULL COMMENT '绩点',
    status           ENUM('DRAFT','SUBMITTED','PUBLISHED') NOT NULL DEFAULT 'DRAFT' COMMENT '成绩状态',
    reject_reason    VARCHAR(255) NULL COMMENT '驳回原因',
    makeup_score     DECIMAL(4,1) NULL COMMENT '补考成绩',
    is_makeup_passed TINYINT      NULL COMMENT '补考是否通过 1是 0否',
    submitted_at     DATETIME     NULL COMMENT '提交时间',
    published_at     DATETIME     NULL COMMENT '发布时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_enrollment (enrollment_id),
    KEY idx_grade_status (status),
    CONSTRAINT fk_grade_enrollment FOREIGN KEY (enrollment_id) REFERENCES enrollment (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='成绩表';

-- 12. 成绩修改日志表
CREATE TABLE grade_change_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    grade_id    BIGINT       NOT NULL COMMENT '成绩记录',
    operator_id BIGINT       NOT NULL COMMENT '操作人',
    field       VARCHAR(50)  NOT NULL COMMENT '修改字段',
    old_value   VARCHAR(50)  NULL COMMENT '旧值',
    new_value   VARCHAR(50)  NULL COMMENT '新值',
    reason      VARCHAR(255) NULL COMMENT '修改原因',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '修改时间',
    PRIMARY KEY (id),
    KEY idx_grade_change_log_grade (grade_id),
    KEY idx_grade_change_log_operator (operator_id),
    CONSTRAINT fk_grade_change_log_grade FOREIGN KEY (grade_id) REFERENCES grade (id),
    CONSTRAINT fk_grade_change_log_operator FOREIGN KEY (operator_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='成绩修改日志表';

-- 13. 成绩申诉表
CREATE TABLE grade_appeal (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '申诉ID',
    grade_id        BIGINT       NOT NULL COMMENT '成绩记录',
    student_id      BIGINT       NOT NULL COMMENT '申诉学生',
    reason          VARCHAR(500) NOT NULL COMMENT '申诉理由',
    status          ENUM('PENDING','ACCEPTED','REJECTED') NOT NULL DEFAULT 'PENDING' COMMENT '申诉状态',
    teacher_opinion VARCHAR(500) NULL COMMENT '教师意见',
    reply           VARCHAR(500) NULL COMMENT '管理员答复',
    handler_id      BIGINT       NULL COMMENT '处理人',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申诉时间',
    handled_at      DATETIME     NULL COMMENT '处理时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_grade_appeal_grade (grade_id),
    KEY idx_grade_appeal_student (student_id),
    KEY idx_grade_appeal_status (status),
    KEY idx_grade_appeal_handler (handler_id),
    CONSTRAINT fk_grade_appeal_grade FOREIGN KEY (grade_id) REFERENCES grade (id),
    CONSTRAINT fk_grade_appeal_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT fk_grade_appeal_handler FOREIGN KEY (handler_id) REFERENCES sys_user (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='成绩申诉表';

-- 14. 系统操作日志表（operator_id 不设外键：用户删除后日志仍保留）
CREATE TABLE sys_operation_log (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    operator_id BIGINT       NOT NULL COMMENT '操作人用户ID',
    module      VARCHAR(50)  NOT NULL COMMENT '模块',
    action      VARCHAR(50)  NOT NULL COMMENT '操作',
    detail      VARCHAR(500) NULL COMMENT '详情',
    ip          VARCHAR(50)  NULL COMMENT '来源IP',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_sys_operation_log_operator (operator_id),
    KEY idx_sys_operation_log_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统操作日志表';

-- ============================================================
-- 开发种子账号（密码均为 123456，同一 BCrypt 哈希）
-- admin=管理员 / T001=教师 / 2023010101=学生
-- ============================================================
INSERT INTO sys_user (id, username, password, role, real_name, status) VALUES
(1, 'admin',      '$2a$10$HLhFWXAP9STwiI3nJtTDK.nv3YeQtR5vnGPk5M4krvUByHxB3alxW', 'ADMIN',   '系统管理员', 1),
(2, 'T001',       '$2a$10$HLhFWXAP9STwiI3nJtTDK.nv3YeQtR5vnGPk5M4krvUByHxB3alxW', 'TEACHER', '教师T001',   1),
(3, '2023010101', '$2a$10$HLhFWXAP9STwiI3nJtTDK.nv3YeQtR5vnGPk5M4krvUByHxB3alxW', 'STUDENT', '测试学生',   1);
