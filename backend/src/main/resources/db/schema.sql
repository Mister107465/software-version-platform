-- =====================================================================
-- 软件版本管理与依赖分发平台 · H2(MySQL 模式) 初始化脚本
-- 说明：生产环境 MySQL 8 使用的脚本见 deploy/mysql/init.sql（字段一致）
-- =====================================================================

-- ----------------------------- 用户与权限 -----------------------------
CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname VARCHAR(64),
    email VARCHAR(128),
    avatar VARCHAR(512),
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    last_login_at DATETIME,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted TINYINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_sys_user_username UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(64) NOT NULL,
    description VARCHAR(255),
    built_in TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_sys_role_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(100) NOT NULL,
    name VARCHAR(64) NOT NULL,
    type VARCHAR(16) NOT NULL DEFAULT 'API',
    parent_id BIGINT,
    sort INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_sys_permission_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS sys_user_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_sys_user_role UNIQUE (user_id, role_id)
);

CREATE TABLE IF NOT EXISTS sys_role_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_sys_role_perm UNIQUE (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS sys_refresh_token (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME NOT NULL,
    revoked TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_refresh_hash UNIQUE (token_hash)
);

CREATE TABLE IF NOT EXISTS sys_operation_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    operator_id BIGINT,
    operator_name VARCHAR(64),
    module VARCHAR(32) NOT NULL,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(32),
    target_id VARCHAR(64),
    detail_json TEXT,
    ip VARCHAR(64),
    user_agent VARCHAR(512),
    result VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
    created_at DATETIME NOT NULL
);

-- ----------------------------- 版本管理 -----------------------------
CREATE TABLE IF NOT EXISTS app_software (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    summary VARCHAR(255),
    description TEXT,
    icon_url VARCHAR(512),
    category VARCHAR(32) NOT NULL DEFAULT 'GAME_CLIENT',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_by BIGINT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_app_software_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS software_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    software_id BIGINT NOT NULL,
    version_no VARCHAR(64) NOT NULL,
    channel VARCHAR(16) NOT NULL DEFAULT 'STABLE',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    release_notes TEXT,
    release_date DATE,
    published_at DATETIME,
    published_by BIGINT,
    created_by BIGINT,
    updated_by BIGINT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    lock_version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_software_version UNIQUE (software_id, version_no)
);

CREATE TABLE IF NOT EXISTS version_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    size BIGINT NOT NULL,
    sha256 CHAR(64) NOT NULL,
    sha1 CHAR(40) NOT NULL,
    md5 CHAR(32) NOT NULL,
    content_type VARCHAR(128),
    is_primary TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS version_review (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT NOT NULL,
    reviewer_id BIGINT NOT NULL,
    result VARCHAR(16) NOT NULL,
    comment VARCHAR(1000),
    created_at DATETIME NOT NULL
);

-- ----------------------------- 依赖分发 -----------------------------
CREATE TABLE IF NOT EXISTS dep_package (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    namespace VARCHAR(128) NOT NULL,
    name VARCHAR(128) NOT NULL,
    display_name VARCHAR(128),
    category VARCHAR(32) NOT NULL DEFAULT 'LIB',
    description TEXT,
    homepage VARCHAR(512),
    license VARCHAR(128),
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_by BIGINT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_dep_package UNIQUE (namespace, name)
);

CREATE TABLE IF NOT EXISTS dep_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    package_id BIGINT NOT NULL,
    version VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    release_notes TEXT,
    published_at DATETIME,
    created_by BIGINT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_dep_version UNIQUE (package_id, version)
);

CREATE TABLE IF NOT EXISTS dep_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dep_version_id BIGINT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    size BIGINT NOT NULL,
    sha256 CHAR(64) NOT NULL,
    sha1 CHAR(40) NOT NULL,
    md5 CHAR(32) NOT NULL,
    content_type VARCHAR(128),
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS dependency_relation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_type VARCHAR(16) NOT NULL,
    owner_id BIGINT NOT NULL,
    target_package_id BIGINT NOT NULL,
    target_version_id BIGINT,
    version_range VARCHAR(128),
    is_required TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS dep_conflict (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    package_a_id BIGINT NOT NULL,
    package_b_id BIGINT NOT NULL,
    version_range_a VARCHAR(128),
    version_range_b VARCHAR(128),
    level VARCHAR(16) NOT NULL DEFAULT 'ERROR',
    reason VARCHAR(500),
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS dist_source (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(128) NOT NULL,
    type VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    base_url VARCHAR(512),
    bucket VARCHAR(128),
    priority INT NOT NULL DEFAULT 100,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    last_health_at DATETIME,
    last_health_ok TINYINT,
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS download_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    file_type VARCHAR(16) NOT NULL,
    file_id BIGINT NOT NULL,
    user_id BIGINT,
    instance_id BIGINT,
    ip VARCHAR(64),
    status VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
    created_at DATETIME NOT NULL
);

-- ----------------------------- 实例、启动与日志 -----------------------------
CREATE TABLE IF NOT EXISTS instance (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(128) NOT NULL,
    software_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL,
    description VARCHAR(500),
    visibility VARCHAR(16) NOT NULL DEFAULT 'PRIVATE',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL,
    updated_at DATETIME NOT NULL,
    deleted TINYINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS instance_dependency (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instance_id BIGINT NOT NULL,
    package_id BIGINT NOT NULL,
    dep_version_id BIGINT NOT NULL,
    source VARCHAR(16) NOT NULL DEFAULT 'AUTO',
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_instance_dep UNIQUE (instance_id, package_id)
);

CREATE TABLE IF NOT EXISTS instance_lock (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instance_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL,
    manifest_json TEXT NOT NULL,
    manifest_hash CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'VALID',
    created_at DATETIME NOT NULL,
    CONSTRAINT uk_instance_lock UNIQUE (instance_id)
);

CREATE TABLE IF NOT EXISTS instance_config_item (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instance_id BIGINT NOT NULL,
    config_key VARCHAR(64) NOT NULL,
    config_value VARCHAR(2000),
    value_type VARCHAR(16) NOT NULL DEFAULT 'STRING',
    updated_by BIGINT,
    updated_at DATETIME NOT NULL,
    CONSTRAINT uk_instance_config UNIQUE (instance_id, config_key)
);

CREATE TABLE IF NOT EXISTS launch_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instance_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    manifest_hash CHAR(64) NOT NULL,
    args_json TEXT,
    command_text TEXT,
    precheck_status VARCHAR(16) NOT NULL,
    precheck_json TEXT,
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS log_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    instance_id BIGINT,
    user_id BIGINT,
    log_type VARCHAR(16) NOT NULL DEFAULT 'USER_UPLOAD',
    file_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(255) NOT NULL,
    size BIGINT NOT NULL,
    parse_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    parse_message VARCHAR(500),
    created_at DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS log_issue (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    log_id BIGINT NOT NULL,
    line_no INT,
    severity VARCHAR(16) NOT NULL,
    rule_code VARCHAR(32) NOT NULL,
    title VARCHAR(128) NOT NULL,
    detail VARCHAR(1000),
    suggestion VARCHAR(500)
);

-- ----------------------------- 索引 -----------------------------
CREATE INDEX IF NOT EXISTS idx_software_version_sw_status ON software_version (software_id, status, channel);
CREATE INDEX IF NOT EXISTS idx_version_file_version ON version_file (version_id);
CREATE INDEX IF NOT EXISTS idx_version_file_sha256 ON version_file (sha256);
CREATE INDEX IF NOT EXISTS idx_version_review_version ON version_review (version_id);
CREATE INDEX IF NOT EXISTS idx_dep_version_pkg_status ON dep_version (package_id, status);
CREATE INDEX IF NOT EXISTS idx_dep_file_version ON dep_file (dep_version_id);
CREATE INDEX IF NOT EXISTS idx_dep_file_sha256 ON dep_file (sha256);
CREATE INDEX IF NOT EXISTS idx_dep_relation_owner ON dependency_relation (owner_type, owner_id);
CREATE INDEX IF NOT EXISTS idx_dep_relation_target ON dependency_relation (target_package_id);
CREATE INDEX IF NOT EXISTS idx_download_file ON download_record (file_type, file_id);
CREATE INDEX IF NOT EXISTS idx_download_created ON download_record (created_at);
CREATE INDEX IF NOT EXISTS idx_instance_owner ON instance (owner_id, deleted);
CREATE INDEX IF NOT EXISTS idx_instance_version ON instance (version_id);
CREATE INDEX IF NOT EXISTS idx_launch_instance ON launch_record (instance_id, created_at);
CREATE INDEX IF NOT EXISTS idx_log_instance ON log_file (instance_id, created_at);
CREATE INDEX IF NOT EXISTS idx_log_issue_log ON log_issue (log_id, severity);
CREATE INDEX IF NOT EXISTS idx_operation_created ON sys_operation_log (created_at);
CREATE INDEX IF NOT EXISTS idx_refresh_user ON sys_refresh_token (user_id);
