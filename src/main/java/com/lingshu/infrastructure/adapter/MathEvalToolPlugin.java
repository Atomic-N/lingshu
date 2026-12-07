package com.lingshu.infrastructure.adapter;

import com.lingshu.domain.port.IToolPlugin;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 本地数学求值工具（外部工具服务的离线替身）。
 * 递归下降手写：表达式 -> 项 (+|- 项)*；项 -> 因子 (*|/ 因子)*；因子 -> 数字 | '(' 表达式 ')' | 一元 +/-。
 * 不引入任何第三方表达式库。
 */
@Component
public class MathEvalToolPlugin implements IToolPlugin {

    @Override
    public String toolName() {
        return "math.eval";
    }

    @Override
    public String invoke(Map<String, Object> args) {
        Object expr = args == null ? null : args.get("expression");
        if (expr == null || String.valueOf(expr).isBlank()) {
            expr = args == null ? null : args.get("input");
        }
        String text = expr == null ? "" : String.valueOf(expr);
        double value = new Parser(text).parse();
        if (value == Math.rint(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }

    /** 递归下降解析器。 */
    private static final class Parser {

        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src == null ? "" : src;
        }

        double parse() {
            double v = parseExpression();
            skipSpaces();
            if (pos < src.length()) {
                throw new IllegalStateException("表达式无法解析，位置 " + pos + "：" + src);
            }
            return v;
        }

        private double parseExpression() {
            double value = parseTerm();
            while (true) {
                skipSpaces();
                if (eat('+')) {
                    value += parseTerm();
                } else if (eat('-')) {
                    value -= parseTerm();
                } else {
                    return value;
                }
            }
        }

        private double parseTerm() {
            double value = parseFactor();
            while (true) {
                skipSpaces();
                if (eat('*')) {
                    value *= parseFactor();
                } else if (eat('/')) {
                    double divisor = parseFactor();
                    if (divisor == 0d) {
                        throw new IllegalStateException("除数为 0");
                    }
                    value /= divisor;
                } else {
                    return value;
                }
            }
        }

        private double parseFactor() {
            skipSpaces();
            if (eat('(')) {
                double value = parseExpression();
                skipSpaces();
                if (!eat(')')) {
                    throw new IllegalStateException("缺少右括号，位置 " + pos);
                }
                return value;
            }
            if (eat('-')) {
                return -parseFactor();
            }
            if (eat('+')) {
                return parseFactor();
            }
            return parseNumber();
        }

        private double parseNumber() {
            skipSpaces();
            int start = pos;
            while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.')) {
                pos++;
            }
            if (start == pos) {
                throw new IllegalStateException("期望数字，位置 " + pos + "：" + src);
            }
            return Double.parseDouble(src.substring(start, pos));
        }

        private boolean eat(char c) {
            if (pos < src.length() && src.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        private void skipSpaces() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }
    }
}
