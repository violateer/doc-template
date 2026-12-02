package io.github.violateer.doctemplate.starter.service;

import io.github.violateer.doctemplate.starter.support.DocTemplateMergeAlign;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STMerge;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 明细行循环的写法约束：开始标记和结束标记**必须成对**。
 *
 * <p>行内循环把两个标记写在同一行（{@code {{#each items}}…{{/each}}}），区域循环让两个标记各占一行。
 * 只写开始标记不再按单行循环兜底，直接报错 —— 少写一个 {@code {{/each}}} 时静默出一份少了几行的文档，
 * 比报错难查得多。</p>
 */
class DocTemplateRowLoopTest {

    private static List<Map<String, Object>> items() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 1; i <= 2; i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sku", "SKU-" + i);
            item.put("qty", i * 10);
            items.add(item);
        }
        return items;
    }

    /** 表格固定 3 列，{@code rows} 每一项是一行的单元格文字，短的补空。 */
    private static byte[] template(String[]... rows) throws Exception {
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = document.createTable(rows.length, 3);
            for (int r = 0; r < rows.length; r++) {
                for (int c = 0; c < 3 && c < rows[r].length; c++) {
                    if (!rows[r][c].isEmpty()) table.getRow(r).getCell(c).setText(rows[r][c]);
                }
            }
            document.write(out);
            return out.toByteArray();
        }
    }

    private static final String[] HEADER = {"编码", "数量", "备注"};

    private static XWPFTable render(String[]... rows) throws Exception {
        byte[] rendered = new DocTemplateRenderer().render(template(rows), "DOCX",
                Map.of("items", items()), List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        return new XWPFDocument(new ByteArrayInputStream(rendered)).getTables().get(0);
    }

    private static IllegalArgumentException fails(String[]... rows) throws Exception {
        return assertThrows(IllegalArgumentException.class, () -> render(rows));
    }

    @Test
    void repeatsRowWhenBothMarkersAreOnSameRow() throws Exception {
        XWPFTable table = render(HEADER,
                new String[]{"{{#each items}}${sku}", "${qty} 件", "{{/each}}"});
        assertEquals(3, table.getRows().size(), "表头 1 行 + 数据 2 行");
        assertEquals("SKU-1", table.getRow(1).getCell(0).getText());
        assertEquals("10 件", table.getRow(1).getCell(1).getText(), "标记被清掉，不留痕迹");
        assertEquals("SKU-2", table.getRow(2).getCell(0).getText());
        assertEquals("20 件", table.getRow(2).getCell(1).getText());
    }

    /** 区域循环：两个标记各占一行，中间的行整体重复。 */
    @Test
    void repeatsRegionWhenMarkersOwnTheirRows() throws Exception {
        XWPFTable table = render(HEADER,
                new String[]{"{{#each items}}"},
                new String[]{"${sku}", "${qty}"},
                new String[]{"{{/each}}"});
        assertEquals(3, table.getRows().size(), "表头 1 行 + 区域展开 2 行，两个标记行被删掉");
        assertEquals("SKU-1", table.getRow(1).getCell(0).getText());
        assertEquals("20", table.getRow(2).getCell(1).getText());
    }

    @Test
    void reportsInlineLoopWithoutEnd() throws Exception {
        IllegalArgumentException error = fails(HEADER,
                new String[]{"{{#each items}}${sku}", "${qty}", "备注"});
        assertTrue(error.getMessage().contains("没有配对的 {{/each}}"), error.getMessage());
    }

    @Test
    void reportsRegionStartWithoutEnd() throws Exception {
        IllegalArgumentException error = fails(HEADER,
                new String[]{"{{#each items}}"},
                new String[]{"${sku}", "${qty}"});
        assertTrue(error.getMessage().contains("没有配对的 {{/each}}"), error.getMessage());
    }

    @Test
    void reportsStrayLoopEnd() throws Exception {
        IllegalArgumentException error = fails(HEADER,
                new String[]{"${sku}", "${qty}"},
                new String[]{"{{/each}}"});
        assertTrue(error.getMessage().contains("没有配对的 {{#each}}"), error.getMessage());
    }

    /** XLSX 的行循环同样要求成对：只多写一个结束标记也报错，不会把标记原样留在单元格里。 */
    @Test
    void reportsStrayLoopEndInSheet() throws Exception {
        byte[] template;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("明细");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("编码");
            header.createCell(1).setCellValue("数量");
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("${sku}");
            data.createCell(1).setCellValue("${qty}");
            sheet.createRow(2).createCell(0).setCellValue("{{/each}}");
            workbook.write(out);
            template = out.toByteArray();
        }
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DocTemplateRenderer().render(template, "XLSX", Map.of("items", items()),
                        List.of(), DocTemplateMergeAlign.DEFAULT, Map.of()));
        assertTrue(error.getMessage().contains("没有配对的 {{#each}}"), error.getMessage());
    }

    /** 段落块循环也一样：单独一段 `{{/each}}` 直接报错。 */
    @Test
    void reportsStrayLoopEndInBodyParagraph() throws Exception {
        byte[] template;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("明细：");
            document.createParagraph().createRun().setText("{{/each}}");
            document.write(out);
            template = out.toByteArray();
        }
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> new DocTemplateRenderer().render(template, "DOCX", Map.of("items", items()),
                        List.of(), DocTemplateMergeAlign.DEFAULT, Map.of()));
        assertTrue(error.getMessage().contains("没有配对的 {{#each}}"), error.getMessage());
    }

    /**
     * 左侧分类列合并、右侧逐行写明细的版式：循环行与下方的静态行是同一个竖向合并区，
     * 循环展开后合并区要跟着变长，静态行仍留在里面。
     */
    @Test
    void growsVerticalMergeAcrossExpandedRows() throws Exception {
        byte[] source;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = document.createTable(3, 3);
            table.getRow(0).getCell(0).setText("分类");
            table.getRow(0).getCell(1).setText("编码");
            table.getRow(0).getCell(2).setText("数量");
            table.getRow(1).getCell(0).setText("A 类");
            table.getRow(1).getCell(1).setText("{{#each items}}${sku}");
            table.getRow(1).getCell(2).setText("${qty}{{/each}}");
            table.getRow(2).getCell(0).setText("小计");
            table.getRow(2).getCell(1).setText("—");
            // A2:A3 竖向合并：循环行是 restart，静态行是 continue
            setVMerge(table.getRow(1).getCell(0), STMerge.RESTART);
            setVMerge(table.getRow(2).getCell(0), STMerge.CONTINUE);
            document.write(out);
            source = out.toByteArray();
        }

        byte[] rendered = new DocTemplateRenderer().render(source, "DOCX", Map.of("items", items()),
                List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        XWPFTable table = new XWPFDocument(new ByteArrayInputStream(rendered)).getTables().get(0);
        assertEquals(4, table.getRows().size(), "表头 + 两条明细 + 小计");
        assertEquals(STMerge.RESTART, vMergeOf(table, 1, 0), "合并区从第一份明细开始");
        assertEquals(STMerge.CONTINUE, vMergeOf(table, 2, 0), "复制出来的第二份接着合");
        assertEquals("", table.getRow(2).getCell(0).getText(), "continue 那格不留内容");
        assertEquals(STMerge.CONTINUE, vMergeOf(table, 3, 0), "静态行仍是 continue，合并区盖住它");
        assertEquals("小计", table.getRow(3).getCell(0).getText());
    }

    /** Excel 里同样的版式：合并区跨过循环块边界，块展开后按行数拉长。 */
    @Test
    void growsMergedRegionAcrossExpandedSheetRows() throws Exception {
        byte[] source;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("明细");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("分类");
            header.createCell(1).setCellValue("编码");
            header.createCell(2).setCellValue("数量");
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("A 类");
            data.createCell(1).setCellValue("{{#each items}}${sku}");
            data.createCell(2).setCellValue("${qty}{{/each}}");
            Row summary = sheet.createRow(2);
            summary.createCell(0).setCellValue("小计");
            summary.createCell(1).setCellValue("—");
            sheet.addMergedRegion(new CellRangeAddress(1, 2, 0, 0));
            workbook.write(out);
            source = out.toByteArray();
        }

        byte[] rendered = new DocTemplateRenderer().render(source, "XLSX", Map.of("items", items()),
                List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        Sheet sheet = new XSSFWorkbook(new ByteArrayInputStream(rendered)).getSheetAt(0);
        assertEquals(4, sheet.getLastRowNum() + 1, "表头 + 两条明细 + 小计");
        List<CellRangeAddress> regions = sheet.getMergedRegions();
        assertEquals(1, regions.size(), "只保留左侧那一块合并区");
        assertEquals(1, regions.get(0).getFirstRow());
        assertEquals(3, regions.get(0).getLastRow(), "合并区从明细行拉到小计行");
        assertEquals(0, regions.get(0).getFirstColumn());
    }

    /** 区域循环里块内部的竖向合并：每份产出各自合一段，restart / continue 的顺序原样保留。 */
    @Test
    void keepsVerticalMergeInsideRegionLoop() throws Exception {
        byte[] source;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = document.createTable(5, 2);
            table.getRow(0).getCell(0).setText("分类");
            table.getRow(0).getCell(1).setText("编码");
            table.getRow(1).getCell(0).setText("{{#each items}}");
            table.getRow(2).getCell(0).setText("A 类");
            table.getRow(2).getCell(1).setText("${sku}");
            table.getRow(3).getCell(0).setText("备注");
            table.getRow(4).getCell(0).setText("{{/each}}");
            // 块内 A3:A4 竖向合并：第一行 restart、第二行 continue
            setVMerge(table.getRow(2).getCell(0), STMerge.RESTART);
            setVMerge(table.getRow(3).getCell(0), STMerge.CONTINUE);
            document.write(out);
            source = out.toByteArray();
        }

        byte[] rendered = new DocTemplateRenderer().render(source, "DOCX", Map.of("items", items()),
                List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        XWPFTable table = new XWPFDocument(new ByteArrayInputStream(rendered)).getTables().get(0);
        assertEquals(5, table.getRows().size(), "表头 + 每项两行 × 两项");
        assertEquals(STMerge.RESTART, vMergeOf(table, 1, 0), "第一份从合并区开始");
        assertEquals(STMerge.CONTINUE, vMergeOf(table, 2, 0));
        assertEquals(STMerge.RESTART, vMergeOf(table, 3, 0), "第二份是新的合并区，不能接上一份");
        assertEquals(STMerge.CONTINUE, vMergeOf(table, 4, 0));
    }

    /**
     * Word 的对照：区域循环的产出行整行复制明细行，标记行不参与产出，所以行高天然按明细行算。
     *
     * <p>Excel 那边因为原地改写踩了坑（见 {@link #usesDetailRowHeightForExpandedSheetRows()}），
     * 这条留着防退化：以后 DOCX 若改成原地改写，这里会先炸。</p>
     */
    @Test
    void usesDetailRowHeightForExpandedRows() throws Exception {
        byte[] source;
        try (XWPFDocument document = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFTable table = document.createTable(4, 2);
            table.getRow(0).getCell(0).setText("编码");
            table.getRow(0).getCell(1).setText("数量");
            table.getRow(1).getCell(0).setText("{{#each items}}");
            table.getRow(2).getCell(0).setText("${sku}");
            table.getRow(2).getCell(1).setText("${qty}");
            table.getRow(3).getCell(0).setText("{{/each}}");
            table.getRow(1).setHeight(600);
            table.getRow(2).setHeight(300);
            table.getRow(3).setHeight(500);
            document.write(out);
            source = out.toByteArray();
        }

        byte[] rendered = new DocTemplateRenderer().render(source, "DOCX", Map.of("items", items()),
                List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        XWPFTable table = new XWPFDocument(new ByteArrayInputStream(rendered)).getTables().get(0);
        assertEquals(3, table.getRows().size(), "表头 + 两条明细");
        assertEquals(300, table.getRow(1).getHeight(), "第一份明细不能沿用标记行的高度");
        assertEquals(300, table.getRow(2).getHeight());
    }

    /**
     * Excel 区域循环：标记行被拖高过（600），明细行没设行高，展开出来的每一行都得是明细行的默认高度。
     *
     * <p>循环是原地改写，第一份产出行复用的就是标记行本身，行高属性会留在上面 —— 不显式清掉的话，
     * 第一行 600、后面几行默认高度。</p>
     */
    @Test
    void usesDetailRowHeightForExpandedSheetRows() throws Exception {
        byte[] source;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("明细");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("编码");
            header.createCell(1).setCellValue("数量");
            sheet.createRow(1).createCell(0).setCellValue("{{#each items}}");
            Row data = sheet.createRow(2);
            data.createCell(0).setCellValue("${sku}");
            data.createCell(1).setCellValue("${qty}");
            sheet.createRow(3).createCell(0).setCellValue("{{/each}}");
            sheet.getRow(1).setHeight((short) 600);
            sheet.getRow(3).setHeight((short) 500);
            workbook.write(out);
            source = out.toByteArray();
        }

        byte[] rendered = new DocTemplateRenderer().render(source, "XLSX", Map.of("items", items()),
                List.of(), DocTemplateMergeAlign.DEFAULT, Map.of());
        Sheet sheet = new XSSFWorkbook(new ByteArrayInputStream(rendered)).getSheetAt(0);
        assertEquals(3, sheet.getLastRowNum() + 1, "表头 + 两条明细");
        short expected = sheet.getDefaultRowHeight();
        assertEquals(expected, sheet.getRow(1).getHeight(), "第一份明细不能沿用标记行的高度");
        assertEquals(expected, sheet.getRow(2).getHeight());
    }

    private static void setVMerge(XWPFTableCell cell, STMerge.Enum value) {
        CTTcPr properties = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
        properties.addNewVMerge().setVal(value);
    }

    private static STMerge.Enum vMergeOf(XWPFTable table, int row, int cell) {
        return table.getRow(row).getCell(cell).getCTTc().getTcPr().getVMerge().getVal();
    }
}
