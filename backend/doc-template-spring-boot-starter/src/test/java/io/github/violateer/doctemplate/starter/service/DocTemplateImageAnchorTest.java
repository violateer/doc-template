package io.github.violateer.doctemplate.starter.service;

import io.github.violateer.doctemplate.starter.support.DocTemplateImageSpec;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 图片字段在 XLSX 里的落点。
 *
 * <p>三个坑都在这条路径上，所以断言的是<b>渲染出来的矩形</b>（绝对像素），不是锚点上的 dx/dy：</p>
 * <ul>
 *   <li>基准必须是整块合并区，不是左上角那一格 —— 否则 {@code D5:F9} 这种大格子里的图片贴左上角；</li>
 *   <li>右下角必须换算成真实的列 / 行 —— 都写在同一格、只把 dx2 撑大的话，渲染器会把偏移夹在
 *       该列宽度内，图片被压成一条；</li>
 *   <li>锚点必须是 {@code oneCellAnchor} —— {@code twoCellAnchor} 上写 {@code editAs="oneCell"}
 *       和 {@code a:ext} 不够，WPS 一律按起止两格的范围出图，图片被拉成单元格的形状。</li>
 * </ul>
 */
class DocTemplateImageAnchorTest {

    private static final int IMAGE_SIZE = 140;
    private static final int PADDING = 4;
    /** 模板里图片占位符所在的合并区：第 4–8 行、第 3–5 列（0 起始）。 */
    private static final int FIRST_ROW = 4;
    private static final int LAST_ROW = 8;
    /** 第二块合并区的起始行，多图场景用。 */
    private static final int SECOND_ROW = 10;
    private static final int FIRST_COL = 3;
    private static final int LAST_COL = 5;
    private static final float ROW_HEIGHT_POINTS = 30f;

    private static String pngDataUri() throws Exception {
        BufferedImage image = new BufferedImage(IMAGE_SIZE, IMAGE_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, IMAGE_SIZE, IMAGE_SIZE);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    /** 一个 5 行 3 列的合并区，占位符写在左上角那一格。 */
    private static byte[] template() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("标签");
            for (int r = FIRST_ROW; r <= LAST_ROW; r++) {
                Row row = sheet.createRow(r);
                row.setHeightInPoints(ROW_HEIGHT_POINTS);
            }
            sheet.getRow(FIRST_ROW).createCell(FIRST_COL).setCellValue("${form.logo}");
            sheet.addMergedRegion(new CellRangeAddress(FIRST_ROW, LAST_ROW, FIRST_COL, LAST_COL));
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static byte[] render() throws Exception {
        return new DocTemplateRenderer().render(template(), "XLSX",
                Map.of("form", Map.of("logo", pngDataUri())),
                List.of(new DocTemplateImageSpec("logo", IMAGE_SIZE, IMAGE_SIZE, "CENTER", PADDING)));
    }

    /**
     * 锚点偏移量的单位是 EMU，但 {@code ST_Coordinate} 是 xs:long 的联合类型，XmlBeans 把取值方法
     * 摊成了 {@code Object}（实际是 {@code Long}），这里统一按 {@code Number} 换算回像素。
     */
    private static int offsetPx(Object emu) {
        return Math.round(((Number) emu).floatValue() / DocTemplateImageLoader.EMU_PER_PIXEL);
    }

    /**
     * 单列宽度，像素，按渲染器的算法换算：{@code 字符数 × 最大数字宽度}，不加内边距。
     *
     * <p>不能用 {@code sheet.getColumnWidthInPixels()} —— 它写死按 7px 字宽算，中文字体的模板会算窄。</p>
     */
    private static int columnWidthPx(XSSFSheet sheet, int column) {
        float characters = sheet.getColumnWidth(column) / 256f;
        return Math.max(1, Math.round(characters * 7));
    }

    private static int columnStart(XSSFSheet sheet, int column) {
        int x = 0;
        for (int c = 0; c < column; c++) x += columnWidthPx(sheet, c);
        return x;
    }

    private static int rowStart(XSSFSheet sheet, int row) {
        int y = 0;
        for (int r = 0; r < row; r++) {
            Row rowObject = sheet.getRow(r);
            float points = rowObject == null ? sheet.getDefaultRowHeightInPoints() : rowObject.getHeightInPoints();
            y += Math.round(points * 4f / 3f);
        }
        return y;
    }

    @Test
    @DisplayName("合并区里的图片按整块区域居中，尺寸固定不被拉伸")
    void centersInsideMergedRegion() throws Exception {
        byte[] output = render();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            XSSFSheet sheet = workbook.getSheetAt(0);
            XSSFDrawing drawing = sheet.getDrawingPatriarch();
            assertNotNull(drawing, "图片没有插进去");
            assertEquals(1, drawing.getShapes().size(), "应当只插一张图");

            var ctDrawing = drawing.getCTDrawing();
            assertEquals(0, ctDrawing.sizeOfTwoCellAnchorArray(),
                    "不能留 twoCellAnchor —— WPS 会按起止两格的范围出图");
            assertEquals(1, ctDrawing.sizeOfOneCellAnchorArray(), "应当换成 oneCellAnchor");
            var anchor = ctDrawing.getOneCellAnchorArray(0);

            assertEquals(IMAGE_SIZE * DocTemplateImageLoader.EMU_PER_PIXEL, anchor.getExt().getCx(), 1,
                    "写入的宽度必须等于配置值");
            assertEquals(IMAGE_SIZE * DocTemplateImageLoader.EMU_PER_PIXEL, anchor.getExt().getCy(), 1,
                    "写入的高度必须等于配置值");

            int areaWidth = 0;
            for (int c = FIRST_COL; c <= LAST_COL; c++) {
                areaWidth += columnWidthPx(sheet, c);
            }
            int areaHeight = Math.round((LAST_ROW - FIRST_ROW + 1) * ROW_HEIGHT_POINTS * 4f / 3f);

            // 锚点只有起点，尺寸看 ext；起点可能落在合并区内任意一列 / 一行，所以按列 / 行起点加偏移换算
            int fromX = columnStart(sheet, anchor.getFrom().getCol()) + offsetPx(anchor.getFrom().getColOff());
            int fromY = rowStart(sheet, anchor.getFrom().getRow()) + offsetPx(anchor.getFrom().getRowOff());
            int regionStartX = columnStart(sheet, FIRST_COL);
            int regionStartY = rowStart(sheet, FIRST_ROW);

            assertEquals(regionStartX + Math.round((areaWidth - IMAGE_SIZE) / 2f), fromX, 1,
                    "水平方向应当按合并区总宽居中");
            assertEquals(regionStartY + Math.round((areaHeight - IMAGE_SIZE) / 2f), fromY, 1,
                    "垂直方向应当按合并区总高居中");
            // 居中的判据：左右留白相等。少算列宽内边距时左边会比右边窄，图片看着偏左
            assertEquals(fromX - regionStartX, regionStartX + areaWidth - (fromX + IMAGE_SIZE), 1,
                    "左右留白必须相等");
            assertEquals(fromY - regionStartY, regionStartY + areaHeight - (fromY + IMAGE_SIZE), 1,
                    "上下留白必须相等");
        }
    }

    @Test
    @DisplayName("合并区已经够高时不再抬行高")
    void keepsRowHeightWhenRegionIsTallEnough() throws Exception {
        byte[] output = render();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            Row row = workbook.getSheetAt(0).getRow(FIRST_ROW);
            assertEquals(ROW_HEIGHT_POINTS, row.getHeightInPoints(), 0.01f);
        }
    }

    /**
     * 一张表里放两张图（真实模板就是两个二维码）。
     *
     * <p>转换单格锚点时按「最后一个两格锚点」定位，插第二张图之后数组里只剩刚建的那一条，
     * 下标必须仍然是 0 而不是累加。这里断言两张图都换成了单格锚点、尺寸各自正确。</p>
     */
    @Test
    @DisplayName("多张图片各自换成单格锚点，互不干扰")
    void convertsEveryPicture() throws Exception {
        byte[] template;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("标签");
            for (int r : new int[]{FIRST_ROW, FIRST_ROW + 1, SECOND_ROW, SECOND_ROW + 1}) {
                sheet.createRow(r).setHeightInPoints(ROW_HEIGHT_POINTS);
            }
            sheet.getRow(FIRST_ROW).createCell(FIRST_COL).setCellValue("${form.logo}");
            sheet.addMergedRegion(new CellRangeAddress(FIRST_ROW, FIRST_ROW + 1, FIRST_COL, LAST_COL));
            sheet.getRow(SECOND_ROW).createCell(FIRST_COL).setCellValue("${form.qr}");
            sheet.addMergedRegion(new CellRangeAddress(SECOND_ROW, SECOND_ROW + 1, FIRST_COL, LAST_COL));
            workbook.write(out);
            template = out.toByteArray();
        }

        String image = pngDataUri();
        byte[] output = new DocTemplateRenderer().render(template, "XLSX",
                Map.of("form", Map.of("logo", image, "qr", image)),
                List.of(new DocTemplateImageSpec("logo", IMAGE_SIZE, IMAGE_SIZE, "CENTER", PADDING),
                        new DocTemplateImageSpec("qr", IMAGE_SIZE, IMAGE_SIZE, "CENTER", PADDING)));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            XSSFDrawing drawing = workbook.getSheetAt(0).getDrawingPatriarch();
            assertNotNull(drawing, "图片没有插进去");
            assertEquals(2, drawing.getShapes().size(), "两张图都要在");
            var ctDrawing = drawing.getCTDrawing();
            assertEquals(0, ctDrawing.sizeOfTwoCellAnchorArray(), "不能留 twoCellAnchor");
            assertEquals(2, ctDrawing.sizeOfOneCellAnchorArray(), "两张图都要换成 oneCellAnchor");
            for (int i = 0; i < 2; i++) {
                assertEquals(IMAGE_SIZE * DocTemplateImageLoader.EMU_PER_PIXEL,
                        ctDrawing.getOneCellAnchorArray(i).getExt().getCx(), 1, "第 " + i + " 张宽度不对");
                assertEquals(IMAGE_SIZE * DocTemplateImageLoader.EMU_PER_PIXEL,
                        ctDrawing.getOneCellAnchorArray(i).getExt().getCy(), 1, "第 " + i + " 张高度不对");
            }
            assertEquals(FIRST_ROW, ctDrawing.getOneCellAnchorArray(0).getFrom().getRow(), "第一张应在第一块合并区");
            assertEquals(SECOND_ROW, ctDrawing.getOneCellAnchorArray(1).getFrom().getRow(), "第二张应在第二块合并区");
        }
    }

    /**
     * 中文字体的列宽换算：宋体 11 磅的最大数字宽度是 8px，不是拉丁字体的 7px。
     *
     * <p>实测依据：列宽 11 / 9 / 17 字符的模板，WPS 渲染出来分别是 88 / 72 / 136 像素，
     * 三处都严格等于 {@code 字符数 × 8}，也不额外加内边距。按 7 算会把合并区算窄 37px。</p>
     */
    @Test
    @DisplayName("中文字体按 8px 字宽换算列宽")
    void usesWiderDigitWidthForCjkFont() throws Exception {
        byte[] template;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.getFontAt(0).setFontName("宋体");
            XSSFSheet sheet = workbook.createSheet("标签");
            // 照真实模板的列宽：D = 11、E = 9、F = 17 字符
            sheet.setColumnWidth(FIRST_COL, 11 * 256);
            sheet.setColumnWidth(FIRST_COL + 1, 9 * 256);
            sheet.setColumnWidth(FIRST_COL + 2, 17 * 256);
            for (int r = FIRST_ROW; r <= LAST_ROW; r++) {
                sheet.createRow(r).setHeightInPoints(ROW_HEIGHT_POINTS);
            }
            sheet.getRow(FIRST_ROW).createCell(FIRST_COL).setCellValue("${form.logo}");
            sheet.addMergedRegion(new CellRangeAddress(FIRST_ROW, LAST_ROW, FIRST_COL, LAST_COL));
            workbook.write(out);
            template = out.toByteArray();
        }

        byte[] output = new DocTemplateRenderer().render(template, "XLSX",
                Map.of("form", Map.of("logo", pngDataUri())),
                List.of(new DocTemplateImageSpec("logo", IMAGE_SIZE, IMAGE_SIZE, "CENTER", PADDING)));

        // 88 + 72 + 136 = 296px，居中偏移 (296 - 140) / 2 = 78
        int expectedOffset = 78;
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            var anchor = workbook.getSheetAt(0).getDrawingPatriarch().getCTDrawing().getOneCellAnchorArray(0);
            assertEquals(expectedOffset, offsetPx(anchor.getFrom().getColOff()),
                    "宋体 11 磅应按 8px 字宽换算，且不加内边距");
        }
    }

    /**
     * 真实模板的字体表：第 0 项是工作簿默认字体 Calibri，宋体排在后面。
     *
     * <p>Excel 存出来的中文模板都是这个样子 —— 默认字体是 Calibri，单元格却用宋体。
     * 只看字体表第 0 项会一律按 7px 折算，合并区算窄 37px，图片偏左 18px 以上。</p>
     */
    @Test
    @DisplayName("默认字体是 Calibri、单元格用宋体时，仍按 8px 字宽换算")
    void usesCjkFontEvenWhenDefaultFontIsLatin() throws Exception {
        byte[] template;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // 第 0 项保持 POI 新建工作簿的 Calibri，宋体作为另一项追加到字体表
            assertEquals("Calibri", workbook.getFontAt(0).getFontName(), "前提：默认字体是 Calibri");
            var cjkFont = workbook.createFont();
            cjkFont.setFontName("宋体");
            cjkFont.setFontHeightInPoints((short) 11);
            var cjkStyle = workbook.createCellStyle();
            cjkStyle.setFont(cjkFont);

            XSSFSheet sheet = workbook.createSheet("标签");
            sheet.setColumnWidth(FIRST_COL, 11 * 256);
            sheet.setColumnWidth(FIRST_COL + 1, 9 * 256);
            sheet.setColumnWidth(FIRST_COL + 2, 17 * 256);
            for (int r = FIRST_ROW; r <= LAST_ROW; r++) {
                sheet.createRow(r).setHeightInPoints(ROW_HEIGHT_POINTS);
            }
            var cell = sheet.getRow(FIRST_ROW).createCell(FIRST_COL);
            cell.setCellValue("${form.logo}");
            cell.setCellStyle(cjkStyle);
            sheet.addMergedRegion(new CellRangeAddress(FIRST_ROW, LAST_ROW, FIRST_COL, LAST_COL));
            workbook.write(out);
            template = out.toByteArray();
        }

        byte[] output = new DocTemplateRenderer().render(template, "XLSX",
                Map.of("form", Map.of("logo", pngDataUri())),
                List.of(new DocTemplateImageSpec("logo", IMAGE_SIZE, IMAGE_SIZE, "CENTER", PADDING)));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            var anchor = workbook.getSheetAt(0).getDrawingPatriarch().getCTDrawing().getOneCellAnchorArray(0);
            // 按 7 折算时合并区只有 259px，偏移是 (259-140)/2 = 60；按 8 才是 78
            assertEquals(78, offsetPx(anchor.getFrom().getColOff()),
                    "单元格用宋体就应按 8px 字宽换算，不能跟着默认字体走 7px");
            assertEquals(0, offsetPx(anchor.getPic().getSpPr().getXfrm().getOff().getX()),
                    "oneCellAnchor 的图形偏移应为 0，位置只由 xdr:from 决定");
            assertEquals(0, offsetPx(anchor.getPic().getSpPr().getXfrm().getOff().getY()),
                    "oneCellAnchor 的图形偏移应为 0，位置只由 xdr:from 决定");
        }
    }
}
