package io.github.violateer.doctemplate.starter.support;

import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;

import java.util.List;

/**
 * DOCX 段落级的文本读写：按「整段文本 + 字符偏移」定位，再按 run 边界切开写回。
 *
 * <p>Word 经常把一个词拆到好几个 run 里（{@code 2026-} + {@code 0011}），所以两边都得先拼出整段文字
 * 再按偏移算，不能逐个 run 做字符串替换。写回时只改文本真的变了的 run，被标记吃掉的 run 归并成空串清掉，
 * 没被覆盖的 run（制表符、换行、域代码）一个字节都不动。</p>
 *
 * <p><b>一处实现，两个方向</b>：渲染器做「占位符 → 值」，标注做「原文 → 标记」，方向相反，
 * 但用的都是这里的偏移计算与写回。以前各留一份，改一处忘一处就会出现「落笔能过、渲染不过」
 * 这种最难查的不一致。</p>
 */
public final class DocxRuns {

    private DocxRuns() {
    }

    /** 整段文本（只拼 {@code w:t}，不含制表符和换行）。 */
    public static String text(XWPFParagraph paragraph) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (XWPFRun run : runs) sb.append(text(run));
        return sb.toString();
    }

    /** 单个 run 的文字；POI 的 {@code run.text()} 可能返回 {@code null}。 */
    public static String text(XWPFRun run) {
        String text = run.text();
        return text == null ? "" : text;
    }

    /**
     * 把 {@code [from, to)} 这段文字换成 {@code replacement}。
     *
     * @return 是否真的改了内容；段落没有 run 且替换为空时返回 {@code false}
     */
    public static boolean replaceRange(XWPFParagraph paragraph, int from, int to, String replacement) {
        List<XWPFRun> runs = paragraph.getRuns();
        String old = text(paragraph);
        if (from < 0 || to > old.length() || from > to)
            throw new IllegalArgumentException("替换范围 [" + from + ", " + to + ") 超出了段落长度 " + old.length());
        if (runs == null || runs.isEmpty()) {
            if (replacement.isEmpty()) return false;
            paragraph.createRun().setText(replacement);
            return true;
        }
        int[] starts = starts(runs);
        int owner = owner(starts, from, old.length());
        String[] next = new String[runs.size()];
        boolean changed = false;
        for (int i = 0; i < runs.size(); i++) {
            StringBuilder sb = new StringBuilder();
            int start = starts[i];
            int end = starts[i + 1];
            if (start < from) sb.append(old, start, Math.min(end, from));
            if (i == owner) sb.append(replacement);
            if (end > to) sb.append(old, Math.max(start, to), end);
            next[i] = sb.toString();
            if (!next[i].equals(text(runs.get(i)))) changed = true;
        }
        if (!changed) return false;
        for (int i = 0; i < runs.size(); i++) setText(runs.get(i), next[i]);
        return true;
    }

    /** 在段首插入文字，沿用第一个 run 的格式。 */
    public static void prepend(XWPFParagraph paragraph, String text) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) {
            paragraph.createRun().setText(text);
            return;
        }
        XWPFRun first = runs.get(0);
        setText(first, text + text(first));
    }

    /** 在段尾追加文字，沿用最后一个 run 的格式。 */
    public static void append(XWPFParagraph paragraph, String text) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) {
            paragraph.createRun().setText(text);
            return;
        }
        XWPFRun last = runs.get(runs.size() - 1);
        setText(last, text(last) + text);
    }

    /** 每个 run 的起始字符偏移；末尾多一个元素是整段长度，方便直接取 run 的结束位置。 */
    public static int[] starts(List<XWPFRun> runs) {
        int[] starts = new int[runs.size() + 1];
        for (int i = 0; i < runs.size(); i++) starts[i + 1] = starts[i] + text(runs.get(i)).length();
        return starts;
    }

    /** 字符偏移落在第几个 run。空 run 会被跳过，落到后面第一个有文本的 run；段尾归最后一个 run。 */
    public static int runAt(int[] starts, int offset) {
        int last = starts.length - 2;
        if (offset >= starts[last + 1]) return last;
        int run = 0;
        while (run < last && starts[run + 1] <= offset) run++;
        return run;
    }

    /**
     * 整体换掉一个 run 的文字，只留一个 {@code w:t}。
     *
     * <p>POI 的 {@code setText(value, 0)} 只改第 0 个 {@code w:t}，一个 run 里有多段文本
     * （Word 另存、跨版本复制常见）时后面的会残留成重影，所以多出来的手动删掉。</p>
     */
    public static void setText(XWPFRun run, String text) {
        run.setText(text, 0);
        CTR ctr = run.getCTR();
        for (int i = ctr.sizeOfTArray() - 1; i >= 1; i--) ctr.removeT(i);
    }

    /** 偏移 {@code offset} 落在第几个 run；落在段尾时归最后一个 run。 */
    private static int owner(int[] starts, int offset, int length) {
        int last = starts.length - 2;
        if (offset >= length) return last;
        int run = 0;
        while (run < last && starts[run + 1] <= offset) run++;
        return run;
    }
}
