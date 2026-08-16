-- 用户表：存储注册用户与游客用户
CREATE TABLE IF NOT EXISTS sys_user (
    id INT PRIMARY KEY AUTO_INCREMENT,
    username VARCHAR(64) UNIQUE NOT NULL,
    password VARCHAR(128),
    role VARCHAR(32) DEFAULT 'USER',
    guest_session_id VARCHAR(128) NULL,
    created_at DATETIME,
    updated_at DATETIME,
    INDEX idx_username (username),
    INDEX idx_guest_session_id (guest_session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 记忆同步表：记录用户会话的记忆同步状态
CREATE TABLE IF NOT EXISTS memory_sync (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id INT NOT NULL,
    session_id VARCHAR(128) NOT NULL,
    conversation_id VARCHAR(128),
    memory_type VARCHAR(32),
    synced_at DATETIME,
    INDEX idx_user_conv (user_id, conversation_id),
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 游客会话表：管理游客模式会话生命周期
CREATE TABLE IF NOT EXISTS guest_session (
    id VARCHAR(64) PRIMARY KEY,
    created_at DATETIME,
    expires_at DATETIME,
    user_id INT,
    last_ip VARCHAR(64),
    INDEX idx_expires_at (expires_at),
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
