package io.github.violateer.doctemplate.starter.ai;

import io.github.violateer.doctemplate.starter.annotate.DocTemplateMarkPlan;
import io.github.violateer.doctemplate.starter.annotate.DocTemplateSnapshot;
import io.github.violateer.doctemplate.starter.support.DocTemplateJson;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 长文档分片：切片边界、行号连续、合并规则。
 *
 * <p>这三件事任何一件错了，产出的模板都会「看着正常、实际缺内容」，所以逐条钉住。</p>
 */
class DocTemplateAiChunksTest {

    /** 一张 40 行的表，每行 3 列，用来把上限撑爆。 */
    private static DocTemplateSnapshot table(int rows) {
        List<DocTemplateSnapshot.Row> body = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            List<DocTemplateSnapshot.Cell> cells = new ArrayList<>();
            for (int c = 0; c < 3; c++) {
                cells.add(new DocTemplateSnapshot.Cell(c, 1, "值" + r + "-" + c, null, null, null));
            }
            body.add(new DocTemplateSnapshot.Row(r, cells));
        }
        return new DocTemplateSnapshot("DOCX", "0", List.of(),
                List.of(new DocTemplateSnapshot.Table(0, 3, rows, body)), List.of(), List.of());
    }

    private static int size(DocTemplateSnapshot snapshot) {
        return DocTemplateJson.toJson(snapshot).length();
    }

    @Test
    @DisplayName("装得下就保持单片，内容一个字节都不动")
    void keepsOnePartWhenItFits() {
        DocTemplateSnapshot snapshot = table(5);

        List<DocTemplateAiChunks.Part> parts = DocTemplateAiChunks.split(snapshot, size(snapshot) * 2);

        assertEquals(1, parts.size());
        assertSame(snapshot.tables().get(0).rows().size(), parts.get(0).snapshot().tables().get(0).rows().size());
    }

    @Test
    @DisplayName("超限时按行切片：每片都不超限，行号连续且覆盖全部行")
    void splitsTableByRows() {
        DocTemplateSnapshot snapshot = table(40);
        int limit = size(snapshot) / 4;

        List<DocTemplateAiChunks.Part> parts = DocTemplateAiChunks.split(snapshot, limit);

        assertTrue(parts.size() > 1, "这么小的上限必须切片：" + parts.size());
        int next = 0;
        for (DocTemplateAiChunks.Part part : parts) {
            assertTrue(size(part.snapshot()) <= limit, "每一片都要在上限内：" + size(part.snapshot()));
            assertEquals(1, part.snapshot().tables().size(), "切片不能把表拆成两张");
            List<DocTemplateSnapshot.Row> rows = part.snapshot().tables().get(0).rows();
            assertEquals(next, rows.get(0).index(), "行号必须接着上一片，不能从 0 重排");
            next = rows.get(rows.size() - 1).index() + 1;
            // 坐标是绝对值：落笔与自检都按整份文档做，不需要翻译回去
            assertEquals(0, part.snapshot().tables().get(0).index(), "表的绝对下标要保留");
        }
        assertEquals(40, next, "所有行都要被某一片覆盖");
    }

    @Test
    @DisplayName("段落超限时对半切，段号保持原值")
    void splitsParagraphs() {
        List<DocTemplateSnapshot.Paragraph> paragraphs = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            paragraphs.add(new DocTemplateSnapshot.Paragraph(i, "第 " + i + " 段" + "很长的内容".repeat(5), null, 1));
        }
        DocTemplateSnapshot snapshot = new DocTemplateSnapshot("DOCX", "0", paragraphs, List.of(), List.of(), List.of());
        int limit = size(snapshot) / 3;

        List<DocTemplateAiChunks.Part> parts = DocTemplateAiChunks.split(snapshot, limit);

        assertTrue(parts.size() > 1, "这么小的上限必须切片：" + parts.size());
        int next = 0;
        for (DocTemplateAiChunks.Part part : parts) {
            List<DocTemplateSnapshot.Paragraph> slice = part.snapshot().paragraphs();
            assertEquals(next, slice.get(0).index(), "段号必须接着上一片");
            next = slice.get(slice.size() - 1).index() + 1;
        }
        assertEquals(30, next);
    }

    @Test
    @DisplayName("XLSX 快照没有段落与表格（字段为 null），分片照常按行切")
    void splitsXlsxSnapshotWithNullParagraphs() {
        List<DocTemplateSnapshot.SheetRow> rows = new ArrayList<>();
        for (int r = 0; r < 20; r++) {
            rows.add(new DocTemplateSnapshot.SheetRow(r,
                    List.of(new DocTemplateSnapshot.SheetCell(0, "第 " + r + " 行" + "很长的内容".repeat(3), "s", 1))));
        }
        // 快照读取器只填自己那种格式的列表：XLSX 的 paragraphs / tables 就是 null
        DocTemplateSnapshot snapshot = new DocTemplateSnapshot("XLSX", "0", null, null,
                List.of(new DocTemplateSnapshot.Sheet(0, "明细", rows.size(), rows)), List.of());
        int limit = size(snapshot) / 3;

        List<DocTemplateAiChunks.Part> parts = DocTemplateAiChunks.split(snapshot, limit);

        assertTrue(parts.size() > 1, "这么小的上限必须切片：" + parts.size());
        int next = 0;
        for (DocTemplateAiChunks.Part part : parts) {
            assertTrue(part.snapshot().paragraphs().isEmpty(), "片段里的段落是空列表，不是 null");
            List<DocTemplateSnapshot.SheetRow> slice = part.snapshot().sheets().get(0).rows();
            assertEquals(next, slice.get(0).index(), "行号必须接着上一片");
            next = slice.get(slice.size() - 1).index() + 1;
        }
        assertEquals(20, next);
    }

    @Test
    @DisplayName("空文档不产出任何片，由调用方给出「没有可标注的内容」")
    void returnsNoPartsForEmptySnapshot() {
        DocTemplateSnapshot empty = new DocTemplateSnapshot("DOCX", "0", List.of(), List.of(), List.of(), List.of());

        assertTrue(DocTemplateAiChunks.split(empty, 1000).isEmpty());
    }

    @Test
    @DisplayName("合并：块按编码合并、字段按名字合并，样例值并起来")
    void mergesBlocksByCode() {
        DocTemplateMarkPlan first = new DocTemplateMarkPlan(List.of(
                block("items", "array", field("no", "string", List.of("1#"), List.of()),
                        field("amount", "number", List.of("1"), List.of()))),
                List.of(mark("no", "1#")), List.of());
        DocTemplateMarkPlan second = new DocTemplateMarkPlan(List.of(
                block("items", "array", field("no", "string", List.of("2#"), List.of()),
                        field("remark", "string", List.of("合格"), List.of()))),
                List.of(mark("remark", "合格")), List.of());

        List<String> warnings = new ArrayList<>();
        DocTemplateMarkPlan merged = DocTemplateAiChunks.merge(List.of(first, second), warnings);

        assertEquals(1, merged.blocks().size(), "同一个编码只能留一个块");
        List<String> fields = merged.blocks().get(0).fields().stream().map(DocTemplateMarkPlan.Field::field).toList();
        assertEquals(List.of("no", "amount", "remark"), fields, "字段取并集，顺序按先出现的来");
        assertEquals(List.of("1#", "2#"), merged.blocks().get(0).fields().get(0).samples(), "样例值要合并");
        assertEquals(2, merged.marks().size(), "标记全部保留");
        assertTrue(warnings.isEmpty(), warnings.toString());
    }

    @Test
    @DisplayName("合并：shape 与 type 冲突保留第一份并告警，不静默改掉")
    void warnsOnConflict() {
        DocTemplateMarkPlan first = new DocTemplateMarkPlan(List.of(
                block("items", "array", field("amount", "number", List.of("1"), List.of()))), List.of(), List.of());
        DocTemplateMarkPlan second = new DocTemplateMarkPlan(List.of(
                block("items", "object", field("amount", "string", List.of("一"), List.of()))), List.of(), List.of());

        List<String> warnings = new ArrayList<>();
        DocTemplateMarkPlan merged = DocTemplateAiChunks.merge(List.of(first, second), warnings);

        assertEquals("array", merged.blocks().get(0).shape());
        assertEquals("number", merged.blocks().get(0).fields().get(0).type());
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("shape"), warnings.toString());
        assertFalse(warnings.get(1).isBlank());
    }

    @Test
    @DisplayName("合并：样例值最多留 5 个，够铺满原文的数据行")
    void keepsAtMostFiveSamples() {
        List<String> five = List.of("1", "2", "3", "4", "5");
        DocTemplateMarkPlan first = new DocTemplateMarkPlan(List.of(
                block("items", "array", field("no", "string", five, List.of()))), List.of(), List.of());
        DocTemplateMarkPlan second = new DocTemplateMarkPlan(List.of(
                block("items", "array", field("no", "string", List.of("6"), List.of()))), List.of(), List.of());

        DocTemplateMarkPlan merged = DocTemplateAiChunks.merge(List.of(first, second), new ArrayList<>());

        assertEquals(five, merged.blocks().get(0).fields().get(0).samples(), "最多留 5 个，多余的丢掉");
    }

    @Test
    @DisplayName("合并：同一条标记在几片里各写一遍只留一条，同一位置不同字段仍交给校验报错")
    void dedupesIdenticalMarks() {
        DocTemplateMarkPlan.Block items = block("items", "array",
                field("no", "string", List.of("1#"), List.of()),
                field("amount", "number", List.of("1"), List.of()));
        DocTemplateMarkPlan first = new DocTemplateMarkPlan(List.of(items), List.of(mark("no", "1#")), List.of());
        DocTemplateMarkPlan second = new DocTemplateMarkPlan(List.of(items), List.of(mark("no", "1#")), List.of());

        DocTemplateMarkPlan merged = DocTemplateAiChunks.merge(List.of(first, second), new ArrayList<>());
        assertEquals(1, merged.marks().size(), "同位置同字段的重复标记只留一条");

        DocTemplateMarkPlan conflict = new DocTemplateMarkPlan(List.of(items), List.of(mark("amount", "1")), List.of());
        DocTemplateMarkPlan both = DocTemplateAiChunks.merge(List.of(first, conflict), new ArrayList<>());
        assertEquals(2, both.marks().size(), "同一格标了两个字段要保留下来，由校验去报错");
    }

    private static DocTemplateMarkPlan.Block block(String code, String shape, DocTemplateMarkPlan.Field... fields) {
        return new DocTemplateMarkPlan.Block(code, code, shape, List.of(fields));
    }

    private static DocTemplateMarkPlan.Field field(String name, String type, List<String> samples,
                                                   List<DocTemplateMarkPlan.Converter> converters) {
        return new DocTemplateMarkPlan.Field(name, name, type, samples, converters);
    }

    private static DocTemplateMarkPlan.Mark mark(String field, String replace) {
        return new DocTemplateMarkPlan.Mark("value",
                new DocTemplateMarkPlan.At(null, null, 0, 1, null, 0, null), "items", field, replace,
                List.of(), null, null);
    }
}
