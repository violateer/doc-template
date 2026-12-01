package io.github.violateer.doctemplate.starter.convert;

import cn.hutool.core.convert.Convert;
import cn.hutool.core.util.StrUtil;
import io.github.violateer.doctemplate.core.convert.DocTemplateValueConverter;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * {@code date}：把时间值按 {@code pattern} 格式化。
 *
 * <p>入参很杂：SQL 里 {@code DATE} / {@code DATETIME} 取出来可能是 {@link java.sql.Timestamp}、
 * {@link LocalDateTime}、{@link Date}，Provider 也可能直接给字符串或毫秒数，这里统一收口成
 * {@link LocalDateTime} 再格式化。认不出来的值原样返回，不会让整篇文档生成失败。</p>
 */
final class DateConverter implements DocTemplateValueConverter {

    static final String DEFAULT_PATTERN = "yyyy-MM-dd";

    /** 字符串入参的候选格式，按「信息量大的在前」顺序尝试。 */
    private static final List<DateTimeFormatter> INPUTS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyyMMddHHmmss"),
            DateTimeFormatter.ofPattern("yyyyMMdd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"));

    @Override
    public String code() {
        return "date";
    }

    @Override
    public Object convert(Object value, Map<String, Object> args) {
        if (value == null) return null;
        String pattern = StrUtil.blankToDefault(Convert.toStr(args.get("pattern")), DEFAULT_PATTERN).trim();
        DateTimeFormatter formatter;
        try {
            formatter = DateTimeFormatter.ofPattern(pattern);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("日期格式不合法：" + pattern, invalid);
        }
        LocalDateTime time = toLocalDateTime(value);
        if (time == null) return value;
        return formatter.format(time);
    }

    private LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime dateTime) return dateTime;
        if (value instanceof LocalDate date) return date.atStartOfDay();
        if (value instanceof LocalTime time) return LocalDateTime.of(LocalDate.EPOCH, time);
        if (value instanceof ZonedDateTime zoned) return zoned.toLocalDateTime();
        if (value instanceof OffsetDateTime offset) return offset.toLocalDateTime();
        if (value instanceof Instant instant) return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
        if (value instanceof java.util.Calendar calendar) {
            return LocalDateTime.ofInstant(calendar.toInstant(), ZoneId.systemDefault());
        }
        if (value instanceof Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
        }
        if (value instanceof Number number) {
            return LocalDateTime.ofInstant(Instant.ofEpochMilli(number.longValue()), ZoneId.systemDefault());
        }
        String text = Convert.toStr(value, "").trim();
        if (text.isEmpty()) return null;
        // 先按 ISO 标准格式（2026-10-30T14:16:35）解析，再退回常见的中式写法
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ignored) {
            // 继续尝试下面的候选格式
        }
        // 接口返回的时间常带时区偏移（2026-12-01T00:00:00.000+08:00），LocalDateTime 吃不下这一段；
        // 少了这一条，整串会被当成「认不出来的值」原样印到文档上
        try {
            return OffsetDateTime.parse(text).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            // 继续尝试下面的候选格式
        }
        for (DateTimeFormatter input : INPUTS) {
            try {
                return toDateTime(input.parse(text));
            } catch (RuntimeException ignored) {
                // 换下一个格式
            }
        }
        return null;
    }

    /**
     * 把解析结果补成 {@link LocalDateTime}。
     *
     * <p>只有日期的写法（{@code 2026-11-01}、{@code 20261101}）解析出来没有时间字段，
     * 直接 {@code LocalDateTime.from} 会抛「无法取得 LocalTime」—— Provider 把日期当字符串给回来时
     * 就会走到这里。日期补成当天零点，只有时间的补成纪元日。</p>
     */
    private static LocalDateTime toDateTime(TemporalAccessor parsed) {
        if (parsed.isSupported(ChronoField.HOUR_OF_DAY)) return LocalDateTime.from(parsed);
        if (parsed.isSupported(ChronoField.DAY_OF_MONTH)) return LocalDate.from(parsed).atStartOfDay();
        return LocalDateTime.of(LocalDate.EPOCH, LocalTime.from(parsed));
    }
}
