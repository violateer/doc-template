package io.github.violateer.doctemplate.starter.annotate;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 字段级转换器：校验计划里声明的 {@code converters}，并把它们拼成占位符里的转换链。
 *
 * <p>只收参数简单的内置转换器，参数一律走白名单：多一个键、类型不对、格式串写错，都在计划校验阶段报错。
 * 原因是这条链会把参数原样写进模板文件 —— 模板一旦入库，写错的格式串要等到生成文档时才炸，
 * 那时已经没人记得它是从哪来的了。</p>
 *
 * <p>拼出来的写法与渲染器一致：{@code ${block.field|date(pattern=yyyy年M月d日)}}，多个转换器按声明顺序
 * 依次作用（{@code |number(scale=2)|mask(mode=phone)}）。用具名参数而不是位置参数，是因为位置参数
 * 的对应关系要看注册表里的 {@code POSITIONAL} 表，写进模板后没人看得懂第几个逗号是什么意思。</p>
 *
 * <p>参数值里不能出现 {@code { } $ | ( ) ,} 与换行：这些字符会把占位符或参数切分弄坏，
 * 结果是模板看着正常、渲染时出错。</p>
 */
final class DocTemplateFieldConverters {

    /** 参数值里不能出现的字符：占位符边界、转换链分隔符、参数分隔符。 */
    private static final Pattern UNSAFE = Pattern.compile("[{}$|(),\\r\\n]");

    private static final int MAX_SCALE = 6;
    private static final int MAX_KEEP = 20;
    private static final Set<String> ROUNDINGS = Set.of("half_up", "half_even", "down", "up");
    private static final Set<String> MASK_MODES = Set.of("phone", "idcard");

    /** 支持的转换器与它们的参数：顺序即拼接顺序，也是报错时列出的顺序。 */
    private static final Map<String, Map<String, Kind>> SPEC = spec();

    private enum Kind {
        /** 整数（带范围）。 */
        INTEGER,
        /** 布尔。 */
        BOOLEAN,
        /** 普通文本（不能含占位符分隔符）。 */
        TEXT,
        /** 日期格式串（既要能解析，也不能含分隔符）。 */
        PATTERN,
        /** 枚举值。 */
        ENUM
    }

    private DocTemplateFieldConverters() {
    }

    private static Map<String, Map<String, Kind>> spec() {
        Map<String, Map<String, Kind>> spec = new LinkedHashMap<>();
        spec.put("date", args("pattern", Kind.PATTERN));
        spec.put("number", args("scale", Kind.INTEGER, "grouping", Kind.BOOLEAN,
                "rounding", Kind.ENUM, "prefix", Kind.TEXT, "suffix", Kind.TEXT));
        spec.put("percent", args("scale", Kind.INTEGER, "symbol", Kind.TEXT, "multiply", Kind.BOOLEAN));
        spec.put("boolean", args("trueText", Kind.TEXT, "falseText", Kind.TEXT));
        spec.put("mask", args("mode", Kind.ENUM, "keepStart", Kind.INTEGER, "keepEnd", Kind.INTEGER,
                "mask", Kind.TEXT));
        return spec;
    }

    private static Map<String, Kind> args(Object... pairs) {
        Map<String, Kind> args = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) args.put((String) pairs[i], (Kind) pairs[i + 1]);
        return args;
    }

    /** 支持的转换器编码，用于提示词与报错。 */
    static String supported() {
        return String.join(" / ", SPEC.keySet());
    }

    /**
     * 校验一个字段的转换器配置。
     *
     * @param block 数据块编码，只用于报错定位
     */
    static void validate(String block, DocTemplateMarkPlan.Field field) {
        String where = "数据块 " + block + " 的字段 " + field.field();
        for (DocTemplateMarkPlan.Converter converter : field.converters()) {
            String type = converter.type();
            Map<String, Kind> allowed = type == null ? null : SPEC.get(type);
            if (allowed == null)
                throw new IllegalArgumentException(where + " 的转换器「" + type + "」不支持：这条链路只写 "
                        + supported() + " 这几种，参数简单的内置转换器；其余转换器请在模板里手工写占位符");
            for (Map.Entry<String, Object> arg : converter.args().entrySet()) {
                Kind kind = allowed.get(arg.getKey());
                if (kind == null)
                    throw new IllegalArgumentException(where + " 的转换器 " + type + " 没有参数「" + arg.getKey()
                            + "」，可用参数：" + String.join("、", allowed.keySet()));
                check(where, type, arg.getKey(), kind, arg.getValue());
            }
        }
    }

    private static void check(String where, String type, String key, Kind kind, Object value) {
        String text = value == null ? "" : String.valueOf(value).trim();
        switch (kind) {
            case BOOLEAN -> {
                if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text))
                    throw new IllegalArgumentException(where + " 的转换器 " + type + " 参数 " + key
                            + " 只能写 true 或 false，收到「" + text + "」");
            }
            case INTEGER -> {
                int number = integer(where, type, key, text);
                int max = key.startsWith("keep") ? MAX_KEEP : MAX_SCALE;
                if (number < 0 || number > max)
                    throw new IllegalArgumentException(where + " 的转换器 " + type + " 参数 " + key
                            + " 应在 0 到 " + max + " 之间，收到「" + text + "」");
            }
            case ENUM -> {
                Set<String> options = "mask".equals(type) ? MASK_MODES : ROUNDINGS;
                if (!options.contains(text.toLowerCase(Locale.ROOT)))
                    throw new IllegalArgumentException(where + " 的转换器 " + type + " 参数 " + key
                            + " 只能是 " + String.join(" / ", options) + "，收到「" + text + "」");
            }
            case PATTERN -> {
                if (UNSAFE.matcher(text).find())
                    throw new IllegalArgumentException(where + " 的日期格式「" + text
                            + "」含有不能写进占位符的字符（{ } $ | ( ) , 与换行）");
                try {
                    DateTimeFormatter.ofPattern(text);
                } catch (IllegalArgumentException invalid) {
                    throw new IllegalArgumentException(where + " 的日期格式「" + text + "」不合法："
                            + invalid.getMessage(), invalid);
                }
            }
            case TEXT -> {
                if (UNSAFE.matcher(text).find())
                    throw new IllegalArgumentException(where + " 的转换器 " + type + " 参数 " + key
                            + " 含有不能写进占位符的字符（{ } $ | ( ) , 与换行），收到「" + text + "」");
            }
            default -> throw new IllegalStateException("未处理的参数类型：" + kind);
        }
    }

    private static int integer(String where, String type, String key, String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(where + " 的转换器 " + type + " 参数 " + key
                    + " 要写整数，收到「" + text + "」", error);
        }
    }

    /**
     * 拼成占位符里的转换链（含前导 {@code |}）；没有配置时返回空串。
     *
     * <p>参数按白名单顺序输出，同一个计划每次拼出来的写法都一样，便于 diff 与人工核对。</p>
     */
    static String chain(DocTemplateMarkPlan.Field field) {
        if (field == null || field.converters().isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (DocTemplateMarkPlan.Converter converter : field.converters()) {
            sb.append('|').append(converter.type());
            List<String> args = new ArrayList<>();
            for (String key : SPEC.get(converter.type()).keySet()) {
                if (!converter.args().containsKey(key)) continue;
                Object value = converter.args().get(key);
                if (value == null) continue;
                String text = String.valueOf(value).trim();
                if (text.isEmpty()) continue;
                args.add(key + "=" + text);
            }
            if (!args.isEmpty()) sb.append('(').append(String.join(",", args)).append(')');
        }
        return sb.toString();
    }
}
