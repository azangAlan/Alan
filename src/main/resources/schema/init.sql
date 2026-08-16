-- ============================================
-- Industrial Agent 数据库初始化脚本
-- MySQL 版本
-- ============================================

-- 1. 创建数据库
CREATE DATABASE IF NOT EXISTS agent_db 
  DEFAULT CHARACTER SET utf8mb4 
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE agent_db;

-- 2. 用户表
CREATE TABLE IF NOT EXISTS `users` (
  `id` INT AUTO_INCREMENT PRIMARY KEY COMMENT '用户ID',
  `username` VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
  `password` VARCHAR(255) NOT NULL COMMENT '密码（加密存储）',
  `role` VARCHAR(20) DEFAULT 'user' COMMENT '角色（admin/user）',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX `idx_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 3. Agent会话表
CREATE TABLE IF NOT EXISTS `agent_sessions` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '会话记录ID',
  `session_id` VARCHAR(64) NOT NULL UNIQUE COMMENT '会话唯一标识（userId_conversationId）',
  `user_id` INT NOT NULL COMMENT '用户ID',
  `conversation_id` VARCHAR(64) NOT NULL COMMENT '对话ID',
  `model` VARCHAR(50) DEFAULT 'deepseek-chat' COMMENT '使用的模型',
  `status` VARCHAR(20) DEFAULT 'INITIALIZED' COMMENT '会话状态',
  `current_iteration` INT DEFAULT 0 COMMENT '当前迭代次数',
  `task_goal` TEXT COMMENT '任务目标',
  `intermediate_result` TEXT COMMENT '中间结果',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX `idx_user_id` (`user_id`),
  INDEX `idx_session_id` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent会话表';

-- 4. 聊天消息表
CREATE TABLE IF NOT EXISTS `chat_messages` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '消息ID',
  `session_id` VARCHAR(64) NOT NULL COMMENT '会话ID',
  `role` VARCHAR(20) NOT NULL COMMENT '角色（user/assistant/system）',
  `content` TEXT NOT NULL COMMENT '消息内容',
  `tool_name` VARCHAR(100) DEFAULT NULL COMMENT '调用的工具名称',
  `tool_result` TEXT DEFAULT NULL COMMENT '工具执行结果',
  `round` INT DEFAULT 0 COMMENT '对话轮次',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX `idx_session_id` (`session_id`),
  INDEX `idx_role` (`role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='聊天消息表';

-- 5. 长期记忆表（备选：当不使用MongoDB时）
CREATE TABLE IF NOT EXISTS `long_term_memory` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '记忆ID',
  `user_id` INT NOT NULL COMMENT '用户ID',
  `content` TEXT NOT NULL COMMENT '记忆内容',
  `embedding_vector` TEXT COMMENT '向量表示（JSON数组）',
  `metadata` JSON COMMENT '元数据',
  `relevance_score` DOUBLE DEFAULT 0 COMMENT '相关度分数',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX `idx_user_id` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='长期记忆表';

-- 6. 工具调用记录表
CREATE TABLE IF NOT EXISTS `tool_calls` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '调用记录ID',
  `session_id` VARCHAR(64) NOT NULL COMMENT '会话ID',
  `tool_name` VARCHAR(100) NOT NULL COMMENT '工具名称',
  `input_params` TEXT COMMENT '输入参数（JSON）',
  `output_result` TEXT COMMENT '输出结果',
  `duration_ms` BIGINT DEFAULT 0 COMMENT '执行耗时（毫秒）',
  `success` TINYINT(1) DEFAULT 1 COMMENT '是否成功',
  `error_message` TEXT COMMENT '错误信息',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX `idx_session_id` (`session_id`),
  INDEX `idx_tool_name` (`tool_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工具调用记录表';

-- 7. 系统配置表
CREATE TABLE IF NOT EXISTS `system_config` (
  `id` INT AUTO_INCREMENT PRIMARY KEY COMMENT '配置ID',
  `config_key` VARCHAR(100) NOT NULL UNIQUE COMMENT '配置键',
  `config_value` TEXT COMMENT '配置值',
  `description` VARCHAR(255) COMMENT '配置描述',
  `created_at` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX `idx_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统配置表';

-- 8. 初始化默认数据
INSERT INTO `system_config` (`config_key`, `config_value`, `description`) VALUES
('agent.max_iterations', '10', 'Agent最大迭代次数'),
('agent.max_messages', '20', '短期记忆最大消息数'),
('security.rate_limit', '60', '每分钟最大请求数'),
('llm.default_model', 'deepseek-chat', '默认大模型')
ON DUPLICATE KEY UPDATE `config_value` = VALUES(`config_value`);

-- ============================================
-- 结束
-- ============================================
