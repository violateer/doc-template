package io.github.violateer.doctemplate.starter.ai;

import io.github.violateer.doctemplate.starter.annotate.DocTemplateMarkPlan;
import io.github.violateer.doctemplate.starter.annotate.DocTemplateMockData;
import io.github.violateer.doctemplate.starter.annotate.DocTemplateSnapshot;
import io.github.violateer.doctemplate.starter.support.DocTemplateJson;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 长文档分片：结构快照超过单次输入上限时，按「段落 / 表格 / 工作表」切片，各片独立出计划再合并。
 *
 * <p><b>为什么不从末尾丢内容</b>：丢掉的是文档后半段的表格与段落，模型看不到就不会标，
 * 产出的模板会少一整块内容，而这件事在页面上看不出来（模板建成功了，只是缺东西）。
 * 切片多花几次调用，但每一段都标到了。</p>
 *
 * <p><b>坐标不重算</b>：每片都是原快照的一个子集，段落 / 表格 / 工作表的绝对下标原样保留，
 * 行号也是绝对值。所以落笔与自检仍然按整份文档做，不需要把分片坐标翻译回去。</p>
 *
 * <p><b>合并的难点是块编码</b>：不同片可能给同一个语义的块起了同一个编码（这是好事），
 * 也可能字段各写一半。合并规则是「按编码合并、按字段名合并」，字段的类型与格式取先出现的那一份 ——
 * 类型冲突说明两片理解不一致，保留第一份并记一条告警，让人知道这里需要看一眼。</p>
 */
final class DocTemplateAiChunks {

    /**
     * 一片：只含这一片里出现的段落 / 表格 / 工作表。
     *
     * @param label 人看的定位说明，例如「表格 3 第 40~79 行」，只用于日志、失败原因与提示词
     */
    record Part(String label, DocTemplateSnapshot snapshot) {
    }

    /** 打包时给外层的字段名、括号、警告数组留的余量（字符）。 */
    private static final int WRAPPER_RESERVE = 400;

    private DocTemplateAiChunks() {
    }

    /**
     * 按上限切片。整份文档装得下时返回单片，调用方据此保持原来的单次调用路径。
     *
     * @param limit 单次输入的字符上限
     */
    static List<Part> split(DocTemplateSnapshot snapshot, int limit) {
        List<Part> units = units(snapshot, limit);
        if (units.size() <= 1) return units;

        List<Part> parts = new ArrayList<>();
        List<DocTemplateSnapshot.Paragraph> paragraphs = new ArrayList<>();
        List<DocTemplateSnapshot.Table> tables = new ArrayList<>();
        List<DocTemplateSnapshot.Sheet> sheets = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        int size = 0;
        for (Part unit : units) {
            int unitSize = sizeOf(unit.snapshot());
            // 装不下就先把手上这段收口；单片本身超限时也要单独成片，否则会无限切下去
            if (size > 0 && size + unitSize > limit - WRAPPER_RESERVE) {
                parts.add(part(snapshot, labels, paragraphs, tables, sheets));
                paragraphs = new ArrayList<>();
                tables = new ArrayList<>();
                sheets = new ArrayList<>();
                labels = new ArrayList<>();
                size = 0;
            }
            paragraphs.addAll(orEmpty(unit.snapshot().paragraphs()));
            tables.addAll(orEmpty(unit.snapshot().tables()));
            sheets.addAll(orEmpty(unit.snapshot().sheets()));
            labels.add(unit.label());
            size += unitSize;
        }
        if (size > 0) parts.add(part(snapshot, labels, paragraphs, tables, sheets));
        return parts;
    }

    /**
     * 合并各片的计划：块按编码、字段按名字合并，标记与「不动区」直接接起来。
     *
     * @param warnings 合并时的告警（类型冲突、字段被合并），由调用方拼进自检结果
     */
    static DocTemplateMarkPlan merge(List<DocTemplateMarkPlan> plans, List<String> warnings) {
        Map<String, DocTemplateMarkPlan.Block> blocks = new LinkedHashMap<>();
        // 同一条标记在几片里各写一遍是常事（同一张表被切开时，模型会照着表头再标一次），
        // 按「位置 + 块 + 字段」去重；同一个位置指向不同字段才是真冲突，留给校验去报
        Set<String> targets = new LinkedHashSet<>();
        List<DocTemplateMarkPlan.Mark> marks = new ArrayList<>();
        List<DocTemplateMarkPlan.Ignored> ignore = new ArrayList<>();
        for (DocTemplateMarkPlan plan : plans) {
            for (DocTemplateMarkPlan.Block block : plan.blocks()) mergeBlock(blocks, block, warnings);
            for (DocTemplateMarkPlan.Mark mark : plan.marks()) {
                if (targets.add(target(mark))) marks.add(mark);
            }
            ignore.addAll(plan.ignore());
        }
        return new DocTemplateMarkPlan(new ArrayList<>(blocks.values()), marks, ignore);
    }

    /** 标记的唯一键：位置 + 类型 + 块 + 字段。 */
    private static String target(DocTemplateMarkPlan.Mark mark) {
        DocTemplateMarkPlan.At at = mark.at();
        String position = at == null ? "" : at.paragraph() + "/" + at.sheet() + "/" + at.table() + "/"
                + at.row() + "/" + at.rowTo() + "/" + at.cell() + "/" + at.p();
        return mark.kind() + "@" + position + "#" + mark.block() + "." + mark.field();
    }

    private static void mergeBlock(Map<String, DocTemplateMarkPlan.Block> blocks, DocTemplateMarkPlan.Block block,
                                   List<String> warnings) {
        DocTemplateMarkPlan.Block existing = blocks.get(block.code());
        if (existing == null) {
            blocks.put(block.code(), block);
            return;
        }
        if (!java.util.Objects.equals(existing.shape(), block.shape()))
            warnings.add("数据块 " + block.code() + " 在不同分片里的 shape 不一致（" + existing.shape() + " / "
                    + block.shape() + "），已按 " + existing.shape() + " 合并；这个块可能需要人工确认");

        Map<String, DocTemplateMarkPlan.Field> fields = new LinkedHashMap<>();
        for (DocTemplateMarkPlan.Field field : existing.fields()) fields.put(field.field(), field);
        for (DocTemplateMarkPlan.Field field : block.fields()) {
            DocTemplateMarkPlan.Field merged = fields.get(field.field());
            if (merged == null) {
                fields.put(field.field(), field);
                continue;
            }
            if (!merged.type().equals(field.type()))
                warnings.add("数据块 " + block.code() + " 的字段 " + field.field() + " 在不同分片里的 type 不一致（"
                        + merged.type() + " / " + field.type() + "），已按 " + merged.type() + " 合并");
            fields.put(field.field(), new DocTemplateMarkPlan.Field(merged.field(),
                    merged.label() == null || merged.label().isBlank() ? field.label() : merged.label(),
                    merged.type(), samples(merged.samples(), field.samples()),
                    merged.converters().isEmpty() ? field.converters() : merged.converters()));
        }
        blocks.put(block.code(), new DocTemplateMarkPlan.Block(existing.code(), existing.name(),
                existing.shape(), new ArrayList<>(fields.values())));
    }

    /**
     * 样例值按出现顺序合并，上限与模拟数据一致。
     *
     * <p>条数决定生成的数据块里铺几行模拟数据：原文数据区有几行，合并后就要能给出几行，
     * 否则预览出来的条数比原文少，看起来像漏了数据。</p>
     */
    private static List<String> samples(List<String> first, List<String> second) {
        Set<String> values = new LinkedHashSet<>(first);
        values.addAll(second);
        List<String> merged = new ArrayList<>(values);
        int max = DocTemplateMockData.MAX_ROWS;
        return merged.size() <= max ? merged : merged.subList(0, max);
    }

    /** 切出「每片都不超限」的最小单元：段落一段、一张表、一个工作表，超限的再按行切。 */
    private static List<Part> units(DocTemplateSnapshot snapshot, int limit) {
        List<Part> units = new ArrayList<>();
        List<DocTemplateSnapshot.Paragraph> paragraphs = orEmpty(snapshot.paragraphs());
        if (!paragraphs.isEmpty()) units.addAll(paragraphUnits(snapshot, paragraphs, limit));
        for (DocTemplateSnapshot.Table table : orEmpty(snapshot.tables())) {
            units.addAll(tableUnits(snapshot, table, limit));
        }
        for (DocTemplateSnapshot.Sheet sheet : orEmpty(snapshot.sheets())) {
            units.addAll(sheetUnits(snapshot, sheet, limit));
        }
        return units;
    }

    /**
     * 快照只填自己那种格式的列表：DOCX 的 {@code sheets} 是 {@code null}，XLSX 的
     * {@code paragraphs} / {@code tables} 是 {@code null}。分片同时处理两种格式，统一按空列表读。
     */
    private static <T> List<T> orEmpty(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static List<Part> paragraphUnits(DocTemplateSnapshot snapshot, List<DocTemplateSnapshot.Paragraph> paragraphs,
                                             int limit) {
        List<Part> units = new ArrayList<>();
        if (fits(snapshot, paragraphs, List.of(), List.of(), limit)) {
            units.add(new Part("正文 " + paragraphs.size() + " 段", fragment(snapshot, paragraphs, List.of(), List.of())));
            return units;
        }
        if (paragraphs.size() == 1) {
            // 单段就超限：只能原样送出去，交给调用方按字符裁剪
            units.add(new Part("正文第 " + paragraphs.get(0).index() + " 段", fragment(snapshot, paragraphs, List.of(), List.of())));
            return units;
        }
        int middle = paragraphs.size() / 2;
        units.addAll(paragraphUnits(snapshot, paragraphs.subList(0, middle), limit));
        units.addAll(paragraphUnits(snapshot, paragraphs.subList(middle, paragraphs.size()), limit));
        return units;
    }

    private static List<Part> tableUnits(DocTemplateSnapshot snapshot, DocTemplateSnapshot.Table table, int limit) {
        if (fits(snapshot, List.of(), List.of(table), List.of(), limit))
            return List.of(new Part("表格 " + table.index(), fragment(snapshot, List.of(), List.of(table), List.of())));

        List<Part> units = new ArrayList<>();
        List<DocTemplateSnapshot.Row> rows = orEmpty(table.rows());
        int from = 0;
        while (from < rows.size()) {
            int start = from;
            int count = fitCount(rows.size() - start, size -> fits(snapshot, List.of(),
                    List.of(slice(table, rows.subList(start, start + size))), List.of(), limit));
            List<DocTemplateSnapshot.Row> slice = rows.subList(start, start + count);
            units.add(new Part("表格 " + table.index() + " 第 " + slice.get(0).index() + "~"
                    + slice.get(slice.size() - 1).index() + " 行",
                    fragment(snapshot, List.of(), List.of(slice(table, slice)), List.of())));
            from += count;
        }
        return units;
    }

    private static List<Part> sheetUnits(DocTemplateSnapshot snapshot, DocTemplateSnapshot.Sheet sheet, int limit) {
        if (fits(snapshot, List.of(), List.of(), List.of(sheet), limit))
            return List.of(new Part("工作表「" + sheet.name() + "」",
                    fragment(snapshot, List.of(), List.of(), List.of(sheet))));

        List<Part> units = new ArrayList<>();
        List<DocTemplateSnapshot.SheetRow> rows = orEmpty(sheet.rows());
        int from = 0;
        while (from < rows.size()) {
            int start = from;
            int count = fitCount(rows.size() - start, size -> fits(snapshot, List.of(), List.of(),
                    List.of(slice(sheet, rows.subList(start, start + size))), limit));
            List<DocTemplateSnapshot.SheetRow> slice = rows.subList(start, start + count);
            units.add(new Part("工作表「" + sheet.name() + "」第 " + slice.get(0).index() + "~"
                    + slice.get(slice.size() - 1).index() + " 行",
                    fragment(snapshot, List.of(), List.of(), List.of(slice(sheet, slice)))));
            from += count;
        }
        return units;
    }

    /** 从一个总数往下折半，找到「序列化后装得下」的最大条数；最少 1 条。 */
    private static int fitCount(int total, java.util.function.IntPredicate fits) {
        int count = total;
        while (count > 1 && !fits.test(count)) count /= 2;
        return Math.max(1, count);
    }

    private static DocTemplateSnapshot.Table slice(DocTemplateSnapshot.Table table, List<DocTemplateSnapshot.Row> rows) {
        return new DocTemplateSnapshot.Table(table.index(), table.cols(), rows.size(), new ArrayList<>(rows));
    }

    private static DocTemplateSnapshot.Sheet slice(DocTemplateSnapshot.Sheet sheet, List<DocTemplateSnapshot.SheetRow> rows) {
        return new DocTemplateSnapshot.Sheet(sheet.index(), sheet.name(), rows.size(), new ArrayList<>(rows));
    }

    private static boolean fits(DocTemplateSnapshot snapshot, List<DocTemplateSnapshot.Paragraph> paragraphs,
                                List<DocTemplateSnapshot.Table> tables, List<DocTemplateSnapshot.Sheet> sheets,
                                int limit) {
        return sizeOf(fragment(snapshot, paragraphs, tables, sheets)) <= limit - WRAPPER_RESERVE;
    }

    /** 一片（或一个单元）序列化后的字符数：和提示词里真正送出去的那段 JSON 同一个算法。 */
    private static int sizeOf(DocTemplateSnapshot fragment) {
        return DocTemplateJson.toJson(fragment).length();
    }

    private static DocTemplateSnapshot fragment(DocTemplateSnapshot snapshot, List<DocTemplateSnapshot.Paragraph> paragraphs,
                                                List<DocTemplateSnapshot.Table> tables,
                                                List<DocTemplateSnapshot.Sheet> sheets) {
        return new DocTemplateSnapshot(snapshot.fileType(), snapshot.coordinateBase(),
                new ArrayList<>(paragraphs), new ArrayList<>(tables), new ArrayList<>(sheets), List.of());
    }

    private static Part part(DocTemplateSnapshot snapshot, List<String> labels,
                             List<DocTemplateSnapshot.Paragraph> paragraphs,
                             List<DocTemplateSnapshot.Table> tables,
                             List<DocTemplateSnapshot.Sheet> sheets) {
        return new Part(String.join("、", labels), fragment(snapshot, paragraphs, tables, sheets));
    }
}
