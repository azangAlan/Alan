package com.qcby.agent.tool.tools;

import com.qcby.agent.enums.ToolCategory;
import com.qcby.agent.tool.Tool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 计算器工具 - 纯 Java 实现（无需 Nashorn），支持四则运算、幂、常用数学函数。
 *
 * 特性：
 *   - 四则运算 + - * /、括号、幂运算 ^
 *   - 函数：sin/cos/tan/asin/acos/atan/sqrt/log/log10/exp/abs/pow/floor/ceil/round
 *   - 常量：PI、E
 *   - 安全白名单：除了上面的字符和函数名，其他一律拒绝
 */
@Slf4j
@Component
public class CalculatorTool {

    private static final int MAX_EXPR_LENGTH = 500;

    @Tool(name = "calculator",
          description = "计算数学表达式的值。支持四则运算(+ - * /)、括号、幂运算(^)、常用数学函数(sin/cos/tan/sqrt/log/abs/pow/floor/ceil/round/exp)、常量(PI/E)。例如: '2+3*4', 'sqrt(16)', 'sin(PI/6)', '2^10'。",
          category = ToolCategory.SYSTEM)
    public String calculate(String expression) {
        log.info("Calculator: expression='{}'", expression);

        if (expression == null || expression.isBlank()) {
            return "Error: empty expression";
        }

        String expr = expression.trim();

        // 防御式预处理：去除自然语言前后缀/中文字符/口语化内容，只保留可计算部分
        // 常见模式："计算：expr"、"计算expr。"、"expr，精确到N位小数"
        expr = expr
            // 去除 "计算："/"计算:"/"请问：" 等前缀
            .replaceAll("^[^0-9a-zA-Z(sincoqartulbexpfg()\\-+√π]*", "")
            // 去除末尾的 ",精确到xx位小数" / "，精确到xx位小数" / "?" / "。" / 中文句尾
            .replaceAll("[？?。！!，,][^0-9+\\-*/^().,\\s°a-zA-Z]*$", "")
            // 替换根号符 √x 为 sqrt(x) — 贪心匹配数字/括号内容
            .replaceAll("√\\(([^)]+)\\)", "sqrt($1)")
            .replaceAll("√(\\d+(?:\\.\\d+)?)", "sqrt($1)")
            // 中文冒号 → 去掉（通常是前缀残留）
            .replace("：", "");
        expr = expr.trim();
        if (expr.length() > MAX_EXPR_LENGTH) {
            return "Error: expression too long (max " + MAX_EXPR_LENGTH + " chars)";
        }

        // 安全校验
        if (!isValidExpression(expr)) {
            return "Error: expression contains invalid characters. " +
                   "Only numbers, + - * / ^ ( ) . and math functions (sin/cos/tan/sqrt/log/exp/abs/pow/floor/ceil/round) + constants (PI/E) are allowed.";
        }

        try {
            // 规范化：先把角度符号°转换为 *PI/180（弧度），支持 30°、60° 这种写法
            String norm = expr
                    .replace("×", "*").replace("÷", "/").replace("（", "(").replace("）", ")")
                    .replace("π", "PI").replace("pi", "PI")
                    .replaceAll("([0-9.])\\s*°", "$1*PI/180")
                    .replace("°", "*PI/180");
            norm = insertImplicitMultiply(norm);
            Parser p = new Parser(norm);
            double result = p.parseExpression();
            if (!p.isEof()) {
                return "Error: unexpected character at position " + p.pos() + ": '" + norm.charAt(p.pos()) + "'";
            }
            String out;
            if (Double.isNaN(result)) {
                out = expr + " = NaN (not a number)";
            } else if (Double.isInfinite(result)) {
                out = expr + " = Infinity (division by zero or overflow)";
            } else if (result == Math.floor(result) && Math.abs(result) < 1e16) {
                out = expr + " = " + String.format(Locale.US, "%.0f", result);
            } else {
                out = expr + " = " + String.format(Locale.US, "%.10f", result).replaceAll("0+$", "").replaceAll("\\.$", "");
            }
            log.info("Calculator result: {}", out);
            return out;
        } catch (Exception e) {
            log.warn("Calculator failed: {} -> {}", expr, e.getMessage());
            return "Error: " + e.getMessage();
        }
    }

    /**
     * 在 2(...) 或 (a)(b) 或 PI(...) 这种位置插入乘号
     */
    private static String insertImplicitMultiply(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            sb.append(c);
            if (i + 1 >= s.length()) continue;
            char n = s.charAt(i + 1);
            boolean need = false;
            if (Character.isDigit(c) && (n == '(' || Character.isLetter(n))) need = true;         // 2( / 2PI
            else if (c == ')' && (n == '(' || Character.isDigit(n) || Character.isLetter(n))) need = true;  // )( / )2 / )PI
            else if (c == '.' && (n == '(' || Character.isLetter(n))) need = true;
            if (need) sb.append('*');
        }
        return sb.toString();
    }

    private static final java.util.Set<String> ALLOWED = java.util.Set.of(
        "sin","cos","tan","asin","acos","atan","sinh","cosh","tanh",
        "sqrt","cbrt","log","log10","exp","abs","pow","floor","ceil","round",
        "min","max","signum","PI","E"
    );

    private boolean isValidExpression(String expr) {
        String s = expr;
        for (String kw : ALLOWED) {
            s = s.replaceAll("(?i)" + kw, "");
        }
        String leftover = s.replaceAll("[0-9+\\-*/^().,\\s°]", "");
        return leftover.isEmpty();
    }

    /**
     * 递归下降解析器： expression → term (('+'|'-') term)* ; term → factor (('*'|'/') factor)* ;
     *                  factor → unary ('^' factor)? ; unary → ('+'|'-')? primary ;
     *                  primary → number | '(' expr ')' | IDENT '(' args ')' | IDENT 常量
     */
    private static class Parser {
        final String s;
        int p;
        Parser(String s) { this.s = s; this.p = 0; skipSpaces(); }
        boolean isEof() { return p >= s.length(); }
        int pos() { return p; }
        void skipSpaces() { while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++; }

        double parseExpression() {
            double v = parseTerm();
            while (!isEof()) {
                char c = s.charAt(p);
                if (c == '+' || c == '-') { p++; skipSpaces(); double r = parseTerm(); v = c == '+' ? v + r : v - r; }
                else break;
            }
            return v;
        }

        double parseTerm() {
            double v = parseFactor();
            while (!isEof()) {
                char c = s.charAt(p);
                if (c == '*' || c == '/') { p++; skipSpaces(); double r = parseFactor(); v = c == '*' ? v * r : v / r; }
                else break;
            }
            return v;
        }

        double parseFactor() {
            double v = parseUnary();
            if (!isEof() && s.charAt(p) == '^') {
                p++; skipSpaces();
                double r = parseFactor(); // 右结合
                v = Math.pow(v, r);
            }
            return v;
        }

        double parseUnary() {
            if (isEof()) throw new RuntimeException("unexpected end of expression");
            char c = s.charAt(p);
            if (c == '+') { p++; skipSpaces(); return parseUnary(); }
            if (c == '-') { p++; skipSpaces(); return -parseUnary(); }
            return parsePrimary();
        }

        double parsePrimary() {
            if (isEof()) throw new RuntimeException("unexpected end of expression");
            char c = s.charAt(p);

            // 数字
            if (Character.isDigit(c) || c == '.') {
                int start = p;
                while (p < s.length() && (Character.isDigit(s.charAt(p)) || s.charAt(p) == '.')) p++;
                if (p < s.length() && (s.charAt(p) == 'e' || s.charAt(p) == 'E')) {
                    p++;
                    if (p < s.length() && (s.charAt(p) == '+' || s.charAt(p) == '-')) p++;
                    while (p < s.length() && Character.isDigit(s.charAt(p))) p++;
                }
                double v = Double.parseDouble(s.substring(start, p));
                skipSpaces();
                return v;
            }

            // 括号
            if (c == '(') {
                p++; skipSpaces();
                double v = parseExpression();
                if (isEof() || s.charAt(p) != ')') throw new RuntimeException("missing ')'");
                p++; skipSpaces();
                return v;
            }

            // 标识符（函数或常量）
            if (Character.isLetter(c)) {
                int start = p;
                while (p < s.length() && (Character.isLetterOrDigit(s.charAt(p)) || s.charAt(p) == '_')) p++;
                String name = s.substring(start, p);
                skipSpaces();
                // 常量
                switch (name) {
                    case "PI": case "pi": return Math.PI;
                    case "E": case "e": return Math.E;
                }
                if (isEof() || s.charAt(p) != '(') {
                    throw new RuntimeException("unknown identifier '" + name + "' (expected '(' for function call)");
                }
                p++; skipSpaces(); // '('
                java.util.List<Double> args = new java.util.ArrayList<>();
                if (!isEof() && s.charAt(p) != ')') {
                    args.add(parseExpression());
                    while (!isEof() && s.charAt(p) == ',') {
                        p++; skipSpaces();
                        args.add(parseExpression());
                    }
                }
                if (isEof() || s.charAt(p) != ')') throw new RuntimeException("missing ')' after function args");
                p++; skipSpaces();
                return applyFunction(name, args);
            }

            throw new RuntimeException("unexpected character '" + c + "' at position " + p);
        }

        double applyFunction(String name, java.util.List<Double> args) {
            switch (name.toLowerCase(Locale.ROOT)) {
                case "sin": return Math.sin(arg1(name, args));
                case "cos": return Math.cos(arg1(name, args));
                case "tan": return Math.tan(arg1(name, args));
                case "asin": return Math.asin(arg1(name, args));
                case "acos": return Math.acos(arg1(name, args));
                case "atan": return Math.atan(arg1(name, args));
                case "sinh": return Math.sinh(arg1(name, args));
                case "cosh": return Math.cosh(arg1(name, args));
                case "tanh": return Math.tanh(arg1(name, args));
                case "sqrt": return Math.sqrt(arg1(name, args));
                case "cbrt": return Math.cbrt(arg1(name, args));
                case "log": case "ln": return Math.log(arg1(name, args));
                case "log10": return Math.log10(arg1(name, args));
                case "exp": return Math.exp(arg1(name, args));
                case "abs": return Math.abs(arg1(name, args));
                case "floor": return Math.floor(arg1(name, args));
                case "ceil": return Math.ceil(arg1(name, args));
                case "round": return Math.round(arg1(name, args));
                case "signum": return Math.signum(arg1(name, args));
                case "pow": {
                    if (args.size() != 2) throw new RuntimeException("pow expects 2 arguments");
                    return Math.pow(args.get(0), args.get(1));
                }
                case "min": {
                    if (args.isEmpty()) throw new RuntimeException("min expects arguments");
                    return args.stream().min(Double::compare).orElse(0.0);
                }
                case "max": {
                    if (args.isEmpty()) throw new RuntimeException("max expects arguments");
                    return args.stream().max(Double::compare).orElse(0.0);
                }
                default: throw new RuntimeException("unknown function '" + name + "'");
            }
        }
        double arg1(String name, java.util.List<Double> args) {
            if (args.size() != 1) throw new RuntimeException(name + " expects 1 argument, got " + args.size());
            return args.get(0);
        }
    }
}
