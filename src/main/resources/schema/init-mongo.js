// ============================================
// Industrial Agent MongoDB 初始化脚本
// 使用方式: mongo agent_memory init-mongo.js
// ============================================

// 切换到数据库
use = agent_memory;

// 1. 创建长期记忆集合索引
db.long_term_memory.createIndex({ userId: 1 });
db.long_term_memory.createIndex({ createdAt: -1 });

// 2. 创建聊天消息集合索引（备选）
db.chat_messages.createIndex({ sessionId: 1 });
db.chat_messages.createIndex({ memoryId: 1 });

// 3. 初始化示例数据（可选）
// db.system_config.insertMany([
//     { key: "agent.max_iterations", value: 10, description: "Agent最大迭代次数" },
//     { key: "agent.max_messages", value: 20, description: "短期记忆最大消息数" }
// ]);

print("MongoDB 初始化完成");
