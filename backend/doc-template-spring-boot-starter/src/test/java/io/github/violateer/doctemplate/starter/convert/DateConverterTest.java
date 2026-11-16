package io.github.violateer.doctemplate.starter.convert;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@code date} 转换器的入参容错。
 *
 * <p>数据来源可能是 {@code java.sql.Date}、{@code Timestamp}，也可能是 Provider 直接给的字符串。
 * 只有日期的字符串（{@code 2026-11-01}）解析出来没有时间字段，早期实现会在这一步静默返回原值，
 * 看起来像「转换器没生效」。</p>
 */
class DateConverterTest {

    private final DateConverter converter = new DateConverter();

    @Test
    @DisplayName("只有日期的字符串也能按 pattern 格式化")
    void formatsDateOnlyString() {
        assertEquals("2026年11月1日",
                converter.convert("2026-11-01", Map.of("pattern", "yyyy年M月d日")));
        assertEquals("2026/11/01", converter.convert("20261101", Map.of("pattern", "yyyy/MM/dd")));
    }

    @Test
    void formatsTemporalValues() {
        assertEquals("2026-11-01", converter.convert(LocalDate.of(2026, 11, 1), Map.of()));
        assertEquals("2026-11-01 08:05", converter.convert("2026-11-01 08:05:00",
                Map.of("pattern", "yyyy-MM-dd HH:mm")));
    }

    @Test
    @DisplayName("认不出来的值原样返回，不让整篇文档失败")
    void keepsUnknownValue() {
        assertEquals("待定", converter.convert("待定", Map.of("pattern", "yyyy-MM-dd")));
    }
}
