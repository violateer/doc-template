package io.github.violateer.doctemplate.starter.annotate;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 行级改动时合并区的搬移。
 *
 * <p>删掉合并区里的行会让它缩成一格，而单格合并区在 POI 里是非法的
 * （{@code Merged region A8 must contain 2 or more cells}）。这里锁住三种情况：
 * 缩成单格要消失、还剩多行要保留、整行合并随行一起消失。</p>
 *
 * <p>另外锁住「只搬一次」：{@code shiftRows} 自己也会搬平移范围内的合并区，
 * 合并区必须先摘下来再交给行位移，否则下方合并区会被搬两次。</p>
 */
class DocTemplateMergedRegionTest {

    /** 摘下来再按行位移加回去，与 {@code applyRowOpsXlsx} 里合并区的处理同一套动作。 */
    private static void shiftMerges(Sheet sheet, int at, int delta) {
        List<CellRangeAddress> regions = DocTemplateAnnotator.detachMerges(sheet);
        DocTemplateAnnotator.reattachMerges(sheet, regions, at, delta);
    }

    @Test
    @DisplayName("删掉纵向合并区的最后一行后，合并区消失而不是变成单格")
    void dropsRegionThatWouldBecomeASingleCell() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("占位符");
            sheet.createRow(7).createCell(0).setCellValue("a");
            sheet.createRow(8).createCell(0).setCellValue("b");
            sheet.addMergedRegion(new CellRangeAddress(7, 8, 0, 0));

            shiftMerges(sheet, 8, -1);

            assertEquals(0, sheet.getNumMergedRegions(),
                    "A8:A9 删掉第 9 行只剩 A8，单格合并区必须去掉");
        }
    }

    @Test
    @DisplayName("合并区还剩多行时照常保留，只是收缩一行")
    void keepsRegionWithMoreThanOneRow() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("占位符");
            for (int row = 5; row <= 8; row++) sheet.createRow(row).createCell(0).setCellValue("x");
            sheet.addMergedRegion(new CellRangeAddress(5, 8, 0, 0));

            shiftMerges(sheet, 8, -1);

            assertEquals(1, sheet.getNumMergedRegions());
            CellRangeAddress region = sheet.getMergedRegion(0);
            assertEquals(5, region.getFirstRow());
            assertEquals(7, region.getLastRow(), "删掉最后一行后合并区收缩一行");
        }
    }

    @Test
    @DisplayName("整行合并的那一行被删掉时，合并区一起消失")
    void dropsHorizontalRegionWhenItsRowIsRemoved() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("占位符");
            sheet.createRow(8).createCell(0).setCellValue("a");
            sheet.addMergedRegion(new CellRangeAddress(8, 8, 0, 1));

            shiftMerges(sheet, 8, -1);

            assertEquals(0, sheet.getNumMergedRegions(), "这一行没了，横向合并区也不该留下");
        }
    }

    @Test
    @DisplayName("插行时合并区整体下移，不丢也不缩")
    void movesRegionDownWhenARowIsInserted() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("占位符");
            for (int row = 5; row <= 6; row++) sheet.createRow(row).createCell(0).setCellValue("x");
            sheet.addMergedRegion(new CellRangeAddress(5, 6, 0, 0));

            shiftMerges(sheet, 5, 1);

            assertEquals(1, sheet.getNumMergedRegions());
            CellRangeAddress region = sheet.getMergedRegion(0);
            assertEquals(6, region.getFirstRow());
            assertEquals(7, region.getLastRow());
        }
    }

    @Test
    @DisplayName("行内循环删掉样例行后，下方合并区只上移一行")
    void shiftsRegionsBelowExactlyOnceWhenSampleRowIsRemoved() throws Exception {
        byte[] source = sheetWithSummaryBelow(2);
        DocTemplateMarkPlan plan = new DocTemplateMarkPlan(List.of(itemsBlock()), List.of(
                new DocTemplateMarkPlan.Mark("loop", new DocTemplateMarkPlan.At(null, 0, null, 1, 2, null, null),
                        "items", null, null, List.of(), null, null),
                new DocTemplateMarkPlan.Mark("value", new DocTemplateMarkPlan.At(null, 0, null, 1, null, 0, null),
                        "items", "sample_no", "1#", List.of(), null, null),
                new DocTemplateMarkPlan.Mark("value", new DocTemplateMarkPlan.At(null, 0, null, 2, null, 0, null),
                        "items", "sample_no", "2#", List.of(), null, null)), List.of());

        byte[] annotated = new DocTemplateAnnotator().apply(source, "XLSX", plan).bytes();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(annotated))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(1, sheet.getNumMergedRegions(), "下方合并区只搬位置，不该丢");
            CellRangeAddress region = sheet.getMergedRegion(0);
            assertEquals(3, region.getFirstRow(), "删掉样例行后合并区上移一行：A5:C6 → A4:C5（0 起始是 3）");
            assertEquals(4, region.getLastRow());
        }
    }

    @Test
    @DisplayName("区域循环插两行后，下方合并区整体下移两行")
    void shiftsRegionsBelowForBothInsertedRows() throws Exception {
        byte[] source = sheetWithSummaryBelow(2);
        DocTemplateMarkPlan plan = new DocTemplateMarkPlan(List.of(itemsBlock()), List.of(
                new DocTemplateMarkPlan.Mark("region", new DocTemplateMarkPlan.At(null, 0, null, 1, 2, null, null),
                        "items", null, null, List.of(), null, null),
                new DocTemplateMarkPlan.Mark("value", new DocTemplateMarkPlan.At(null, 0, null, 1, null, 0, null),
                        "items", "sample_no", "1#", List.of(), null, null),
                new DocTemplateMarkPlan.Mark("value", new DocTemplateMarkPlan.At(null, 0, null, 2, null, 0, null),
                        "items", "sample_no", "2#", List.of(), null, null)), List.of());

        byte[] annotated = new DocTemplateAnnotator().apply(source, "XLSX", plan).bytes();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(annotated))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertEquals(1, sheet.getNumMergedRegions());
            CellRangeAddress region = sheet.getMergedRegion(0);
            assertEquals(6, region.getFirstRow(), "区域前后各插一行，合并区下移两行：A5:C6 → A7:C8（0 起始是 6）");
            assertEquals(7, region.getLastRow());
        }
    }

    /**
     * 表头 + 模板行 + 样例行，末尾留 {@code gap} 个空行，再放一块跨两行的「合计」合并区。
     * 合并区在样例数据下方，专门用来看行位移之后它被搬了几次。
     */
    private static byte[] sheetWithSummaryBelow(int gap) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("明细");
            String[] header = {"样品编号", "结果", "判定"};
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < header.length; c++) headerRow.createCell(c).setCellValue(header[c]);
            String[][] rows = {{"1#", "合格", "合格"}, {"2#", "不合格", "不合格"}};
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) row.createCell(c).setCellValue(rows[r][c]);
            }
            int first = 2 + gap;
            sheet.createRow(first).createCell(0).setCellValue("合计");
            sheet.createRow(first + 1).createCell(0).setCellValue("");
            sheet.addMergedRegion(new CellRangeAddress(first, first + 1, 0, 2));
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static DocTemplateMarkPlan.Block itemsBlock() {
        return new DocTemplateMarkPlan.Block("items", "明细", "array", List.of(
                new DocTemplateMarkPlan.Field("sample_no", "样品编号", "string", List.of("1#", "2#"), List.of()),
                new DocTemplateMarkPlan.Field("result", "结果", "string", List.of("合格", "合格"), List.of()),
                new DocTemplateMarkPlan.Field("judge", "判定", "string", List.of("合格", "合格"), List.of())));
    }
}
