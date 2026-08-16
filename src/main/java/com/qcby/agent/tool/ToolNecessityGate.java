package com.qcby.agent.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 工具调用必要性门控（Tool Necessity Gate）
 *
 * 目标：在调用 LLM 决策工具之前，先用轻量规则判断是否真的需要工具。
 *   大多数问题（知识库已有、闲聊、概念解释）不需要工具，直接流式输出即可。
 *   只有"需要实时信息/外部数据"的查询才进入 ReAct 循环。
 *
 * 判断优先级（核心原则：知识盲区时主动搜索，而不是直接说"不知道"）：
 *   1. 闲聊/问候 → 不需要工具（直接答）
 *   2. 实时性关键词 → 需要工具（用户明确要最新/搜索）
 *   3. 知识库强命中（RAG topScore ≥ 0.55）→ 不需要工具（直接答）
 *   4. 知识库完全无命中（score < 0.1 且 hitCount == 0）→ 需要工具（主动搜索补知识）
 *   5. 知识库弱命中（0.1 ≤ score < 0.55）→ 不需要工具（LLM 基于有限上下文尽力回答）
 *
 * 关键设计：知识库完全没有覆盖的问题，Agent 应主动搜索，而不是直接拒绝回答。
 */
@Slf4j
@Component
public class ToolNecessityGate {

    /** RAG 强命中阈值：分数 ≥ 此值认为知识库已有答案，无需工具 */
    private static final double STRONG_HIT = 0.55;

    /** RAG 无命中阈值：分数 < 此值且无命中，说明知识库完全没覆盖，需要工具搜索 */
    private static final double NO_HIT = 0.1;

    /**
     * 实时性关键词（出现这些词意味着需要联网/工具获取）
     * 按主题分组，便于调试和扩展
     */
    private static final List<Pattern> REALTIME_PATTERNS = List.of(
            // 时间相关
            Pattern.compile("最新|今天|今日|现在|当前|最近|刚刚|此时|今年|本月|上周|昨天|明天"),
            Pattern.compile("latest|today|right\\s+now|current|recent|just\\s+now|this\\s+year|this\\s+month", Pattern.CASE_INSENSITIVE),
            // 新闻/热点
            Pattern.compile("新闻|热点|头条|热搜|事件|发生了"),
            Pattern.compile("news|headline|breaking|trending|happened", Pattern.CASE_INSENSITIVE),
            // 实时数据
            Pattern.compile("天气|气温|温度|降雨|台风"),
            Pattern.compile("股价|股票|基金|汇率|比特币|加密货币|币价"),
            Pattern.compile("weather|stock|price|exchange\\s+rate|bitcoin|crypto", Pattern.CASE_INSENSITIVE),
            // URL 检测 / 抓取
            Pattern.compile("网址|网页|链接|URL|域名|抓取网页|检测网站|是否能打开|能不能打开|打不开|存活|响应|访问一下"),
            Pattern.compile("https?://|www\\.|fetch\\s+url|check\\s+url|website\\s+alive|site\\s+status", Pattern.CASE_INSENSITIVE),
            // 计算/代码执行
            Pattern.compile("计算|等于\\?|等于多少|根号|开方|平方|立方|\\d+\\s*[×*+÷/\\-^]\\s*\\d+|求.*值|精确到"),
            Pattern.compile("execute\\s+code|run\\s+code|evaluate|calculate|compute|sqrt|math", Pattern.CASE_INSENSITIVE),
            // 动作指令（用户明确要搜索/查询外部）
            Pattern.compile("搜索|联网|上网|查一下|查询|检索|帮我找|查看看|检测|看看"),
            Pattern.compile("search\\s+the\\s+web|google|look\\s+up|find\\s+online|search\\s+for", Pattern.CASE_INSENSITIVE),
            // 人物/公司现状
            Pattern.compile("现状|近况|动态|进展|怎么样了|如何了")
    );

    /**
     * 闲聊/问候模式（这类问题根本不需要工具，也不需要 RAG）
     */
    private static final Pattern CHITCHAT_PATTERN = Pattern.compile(
            "^(hi|hello|hey|ping|pong|你好|您好|嗨|哈喽|谢谢|感谢|thanks|thank\\s+you|ok|okay|好的|收到|bye|再见|晚安|早安)\\s*[!!.。？?]*$",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * 判断是否需要调用工具
     *
     * @param userMessage 用户原始消息
     * @param ragTopScore RAG 检索的最高相似度分数（无 RAG 结果传 0.0）
     * @param ragHitCount RAG 命中数量（分数 > 0.3 的结果数）
     * @return true=需要工具，false=不需要（直接流式输出）
     */
    public boolean shouldUseTools(String userMessage, double ragTopScore, int ragHitCount) {
        return shouldUseTools(userMessage, ragTopScore, ragHitCount, null);
    }

    /**
     * 判断是否需要调用工具（带关键词相关性检查）
     *
     * @param userMessage 用户原始消息
     * @param ragTopScore RAG 检索的最高相似度分数
     * @param ragHitCount RAG 命中数量
     * @param bestRagContent RAG 最佳命中的内容文本（用于关键词匹配检查，可为 null）
     * @return true=需要工具，false=不需要
     */
    public boolean shouldUseTools(String userMessage, double ragTopScore, int ragHitCount, String bestRagContent) {
        if (userMessage == null || userMessage.isBlank()) {
            return false;
        }

        String trimmed = userMessage.trim();

        // 规则 1：闲聊/问候 → 不需要工具
        if (CHITCHAT_PATTERN.matcher(trimmed).matches()) {
            log.info("Tool gate: SKIP (chitchat) - msg='{}'", truncate(trimmed));
            return false;
        }

        // 规则 2：实时性关键词 / 明确工具动作指令 → 需要工具（优先于 RAG）
        for (Pattern p : REALTIME_PATTERNS) {
            if (p.matcher(trimmed).find()) {
                log.info("Tool gate: USE (realtime keyword matched) - msg='{}'", truncate(trimmed));
                return true;
            }
        }

        // 规则 3：知识库强命中 + 内容相关 → 不需要工具
        if (ragTopScore >= STRONG_HIT && ragHitCount > 0 && isRagContentRelevant(trimmed, bestRagContent)) {
            log.info("Tool gate: SKIP (RAG strong hit + content relevant, score={}) - msg='{}'", String.format("%.3f", ragTopScore), truncate(trimmed));
            return false;
        }

        // 规则 4：知识库完全无命中 → 需要工具（主动搜索补知识）
        if (ragTopScore < NO_HIT && ragHitCount == 0) {
            log.info("Tool gate: USE (RAG no hit, knowledge gap) - msg='{}'", truncate(trimmed));
            return true;
        }

        // 规则 5：RAG 分数不低但内容不相关 → 也需要工具
        //   例如：用户问"怎么写简历"，RAG 命中 Agent 框架文档（分数 0.42），但内容完全不相关
        if (ragTopScore >= NO_HIT && !isRagContentRelevant(trimmed, bestRagContent)) {
            log.info("Tool gate: USE (RAG hit but content irrelevant, score={}) - msg='{}'", String.format("%.3f", ragTopScore), truncate(trimmed));
            return true;
        }

        // 规则 6：知识库弱命中且内容相关 → 不需要工具（LLM 基于有限上下文尽力回答）
        log.info("Tool gate: SKIP (RAG weak hit but relevant, score={}) - msg='{}'", String.format("%.3f", ragTopScore), truncate(trimmed));
        return false;
    }

    /**
     * 检查 RAG 检索内容是否与用户问题相关
     *
     * 策略：从用户问题中提取关键词，检查 RAG 内容是否包含这些关键词
     *   - 中文：提取连续的名词性片段（简化为 2-4 字的子串）
     *   - 英文：提取单词
     *   - 只要 RAG 内容包含至少 1 个关键词，就认为相关
     *
     * 这个检查比纯分数判断更可靠——防止"分数不低但内容无关"的情况
     */
    private boolean isRagContentRelevant(String userMessage, String ragContent) {
        if (ragContent == null || ragContent.isBlank()) {
            return false;
        }

        String contentLower = ragContent.toLowerCase();
        String msgLower = userMessage.toLowerCase();

        // 提取关键词：
        List<String> keywords = new ArrayList<>();

        // 中文：提取 2-4 字的连续片段（简化处理）
        // 移除标点和停用词后的子串
        String chineseClean = msgLower.replaceAll("[\\p{Punct}\\s]+", "");
        if (chineseClean.length() >= 2) {
            // 取前 4 个字符作为核心关键词
            int len = Math.min(chineseClean.length(), 6);
            keywords.add(chineseClean.substring(0, len));
            // 也加上完整短串
            if (chineseClean.length() <= 8) {
                keywords.add(chineseClean);
            }
        }

        // 英文：提取有意义的单词（长度 >= 3）
        for (String word : msgLower.split("[^a-z0-9]+")) {
            if (word.length() >= 3) {
                keywords.add(word);
            }
        }

        if (keywords.isEmpty()) {
            return true; // 无法判断，默认认为相关
        }

        // 只要 RAG 内容包含至少 1 个关键词，就认为相关
        for (String kw : keywords) {
            if (!kw.isBlank() && contentLower.contains(kw.toLowerCase())) {
                return true;
            }
        }

        log.debug("RAG content relevance check: userMsg='{}', keywords={}, ragHasAny={}",
                truncate(userMessage), keywords, false);
        return false;
    }

    /**
     * 检查是否包含实时/搜索关键词（仅快速检查，不做 RAG 判断）
     * 用于流程路由：只有含明确关键词才走 FunctionCalling+tools
     * 其他问题直接走纯流式聊天（最快路径）
     */
    public boolean hasRealtimeKeyword(String userMessage) {
        if (userMessage == null || userMessage.isBlank()) return false;
        String trimmed = userMessage.trim();
        for (Pattern p : REALTIME_PATTERNS) {
            if (p.matcher(trimmed).find()) {
                return true;
            }
        }
        return false;
    }

    private String truncate(String s) {
        return s.length() <= 50 ? s : s.substring(0, 50) + "...";
    }
}
