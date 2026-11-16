package io.github.violateer.doctemplate.starter.ai;

import io.github.violateer.doctemplate.starter.annotate.DocTemplateMarkPlan;
import io.github.violateer.doctemplate.starter.annotate.DocTemplateSnapshot;
import io.github.violateer.doctemplate.starter.autoconfigure.DocTemplateProperties;
import io.github.violateer.doctemplate.starter.service.DocTemplateAnnotateService;
import io.github.violateer.doctemplate.starter.support.DocTemplateJson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 让模型出标记计划，并把「模型写错了」这件事变成可重试的循环。
 *
 * <p>一次尝试是四步：拼提示词 → 调模型 → 解析成 {@link DocTemplateMarkPlan} → 落笔自检
 * （{@link DocTemplateAnnotateService#check}，内部会真的渲染一遍）。任何一步失败都把错误原文
 * 回灌给模型重来，最多 {@code doc-template.ai.max-attempts} 次。</p>
 *
 * <p><b>为什么失败要回灌而不是直接报错</b>：模型最常见的错误是坐标差一格、字段名写错、
 * 把表头也标了 —— 这些它看到错误信息就能自己改对。而渲染器的报错带行号/段号，是最有效的信号。
 * 反过来，一次就报错给用户看，用户除了「重试」也没别的选择。</p>
 *
 * <p><b>长文档分片</b>：快照超过 {@code max-input-chars} 时按段落 / 表格 / 工作表切成几片
 * （见 {@link DocTemplateAiChunks}），每片各走一遍上面的尝试循环，最后合并成一份计划再整体自检。
 * 以前是超限就从末尾丢内容，丢掉的表格不会出现在模板里，而页面上看不出来 —— 这比多花几次调用糟得多。</p>
 *
 * <p>全部尝试都失败时返回 {@code ok=false} 而不是抛异常：这是「模型没给出可用计划」，
 * 不是「接口出错了」，页面应该把每次的原因列出来，让人决定是补提示词还是自己手写计划。</p>
 *
 * <p><b>只认文件字节</b>，不认模板：AI 导入在落库前还没有模板，同步接口那条路自己把当前版本读成字节传进来。</p>
 */
public class DocTemplateAiPlanner {
    private static final Logger log = LoggerFactory.getLogger(DocTemplateAiPlanner.class);
    private static final int DEFAULT_MAX_INPUT = 60000;

    private final DocTemplateAnnotateService annotate;
    private final DocTemplateAiClient client;
    private final DocTemplateProperties.Ai config;

    /**
     * @param client 可以为 {@code null}：没有可用的模型客户端时，只有出计划不可用，
     *               快照、自检、预览、落库这些不依赖模型的能力照常工作
     */
    public DocTemplateAiPlanner(DocTemplateAnnotateService annotate, DocTemplateAiClient client,
                                DocTemplateProperties.Ai config) {
        this.annotate = annotate;
        this.client = client;
        this.config = config;
    }

    /**
     * 阶段与尝试的回调。
     *
     * <p>同步接口不需要它（传 {@link #NONE}）；AI 导入用它把阶段写进任务表、把每次尝试写进思维链表。</p>
     */
    public interface Listener {
        Listener NONE = new Listener() {
        };

        /** 进入某个阶段。 */
        default void stage(DocTemplateAiStage stage) {
        }

        /**
         * 一次尝试开始：提示词已经拼好、请求还没发出。
         *
         * <p>流式内容需要有地方落，所以思维链行要在调模型之前就建出来；一次性返回的实现
         * 可以忽略这个回调，等 {@link #attempt(Attempt)} 一次写全。</p>
         */
        default void attemptStarted(int attempt, String model, String systemPrompt, String userPrompt) {
        }

        /**
         * 流式增量：{@code reasoning} 与 {@code content} 是<b>到当前为止的全文</b>，不是本次新增的片段。
         *
         * <p>调用频率跟模型的输出节奏一致（每秒可能几十次），实现方必须自己节流，
         * 不要逐包写库。</p>
         */
        default void delta(int attempt, String reasoning, String content) {
        }

        /** 一次尝试结束（成功或失败各一次）。 */
        default void attempt(Attempt attempt) {
        }

        /** 返回 {@code true} 表示外部要求中止；每次调模型前检查一次。 */
        default boolean aborted() {
            return false;
        }
    }

    /**
     * 一次尝试的完整记录。
     *
     * @param stage 这次尝试结束在哪个阶段；成功时为 {@link DocTemplateAiStage#CHECK}
     * @param error 失败原因，成功时为 {@code null}
     */
    public record Attempt(int attempt, DocTemplateAiStage stage, String model, String systemPrompt,
                          String userPrompt, String reasoning, String content, Integer promptTokens,
                          Integer completionTokens, long elapsedMs, String error) {
    }

    /**
     * 一次出计划的上下文。
     *
     * <p>尝试序号与失败清单要跨片连续：页面上看到的是「第 1、2、3 次」，不该每一片都从 1 重新数。</p>
     */
    private record Run(DocTemplateAnnotateService.Source source, List<Map<String, Object>> failures, int[] attempts,
                       Listener listener, int maxTokens, long started) {
    }

    /** 一片的成果：计划 + 这一片的自检结果。 */
    private record PartResult(DocTemplateMarkPlan plan, Map<String, Object> check) {
    }

    public boolean available() {
        return client != null;
    }

    /** 页面用来决定「显示 AI 导入按钮，还是显示配置说明」。不返回 base-url 和 api-key。 */
    public Map<String, Object> status() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", available());
        result.put("model", available() ? config.getModel() : null);
        result.put("max_attempts", attempts());
        result.put("max_input_chars", maxInputChars());
        result.put("trace_enabled", config.isTraceEnabled());
        return result;
    }

    /** 出计划并自检（模板当前版本）。同步接口用，不带阶段回调。 */
    public Map<String, Object> plan(long templateId, String hint) throws Exception {
        Map<String, Object> result = plan(annotate.source(templateId), hint, Listener.NONE);
        result.put("template_id", templateId);
        return result;
    }

    /**
     * 出计划并自检（按文件字节）。
     *
     * @param hint     用户补充要求（例如「日期那栏要拆成开始和结束两个字段」），可为空
     * @param listener 阶段与尝试回调，可为 {@link Listener#NONE}
     * @return {@code ok=true} 时带 {@code plan} 与自检结果；{@code ok=false} 时带 {@code error}
     *         和每次尝试的失败原因
     */
    public Map<String, Object> plan(DocTemplateAnnotateService.Source source, String hint, Listener listener)
            throws Exception {
        if (client == null) {
            throw new IllegalArgumentException("AI 标注未启用：设置 doc-template.ai.enabled=true 并配好 base-url、"
                    + "api-key、model，或者自己注册一个 DocTemplateAiClient Bean");
        }
        // 输出上限一次给足：推理模型的思考也计入这里，从小往上涨每涨一档都要先跑满一次超时才失败
        Run run = new Run(source, new ArrayList<>(), new int[]{0},
                listener == null ? Listener.NONE : listener, config.getMaxTokens(), System.currentTimeMillis());

        run.listener().stage(DocTemplateAiStage.SNAPSHOT);
        DocTemplateSnapshot snapshot = annotate.readSnapshot(source.bytes(), source.fileType());
        List<DocTemplateAiChunks.Part> parts = DocTemplateAiChunks.split(snapshot, maxInputChars());
        if (parts.isEmpty()) {
            throw new IllegalArgumentException("文档里没有可标注的内容：没有非空段落、表格或工作表，"
                    + "检查文件是否为空壳或只有图片");
        }
        if (parts.size() > 1)
            log.info("文档结构超过 {} 字符，按 {} 片分别出计划", maxInputChars(), parts.size());

        List<DocTemplateMarkPlan> plans = new ArrayList<>();
        Map<String, Object> check = null;
        for (int i = 0; i < parts.size(); i++) {
            PartResult part = planPart(parts.get(i), i + 1, parts.size(), hint, run);
            if (part == null) return failure(i + 1, parts, run);
            plans.add(part.plan());
            check = part.check();
        }

        DocTemplateMarkPlan plan = plans.get(0);
        List<String> mergeWarnings = new ArrayList<>();
        if (plans.size() > 1) {
            plan = DocTemplateAiChunks.merge(plans, mergeWarnings);
            check = mergedCheck(plan, mergeWarnings, run);
            if (check == null) return mergeFailure(plan, parts, run);
        }

        log.info("出计划通过：{} 片，{} 个块，{} 条标记", parts.size(), plan.blocks().size(), plan.marks().size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", true);
        result.put("attempt", run.attempts()[0]);
        result.put("attempts", run.attempts()[0]);
        result.put("parts", parts.size());
        result.put("model", config.getModel());
        result.put("elapsed_ms", elapsed(run.started()));
        result.put("plan", plan.toMap());
        // 自检结果平铺进来：块清单、占位符、没绑上的占位符、告警、产出大小，页面直接照着渲染
        result.putAll(check);
        result.put("ok", true);
        return result;
    }

    /**
     * 一片的「调模型 → 解析 → 校验 → 自检」循环。
     *
     * @param index 第几片（1 起始），只用于提示词与失败原因
     * @return 这一片通过时的计划与自检结果；试满次数仍不通过时返回 {@code null}，失败原因已记进 {@code run}
     */
    private PartResult planPart(DocTemplateAiChunks.Part part, int index, int total, String hint, Run run)
            throws Exception {
        String snapshotJson = DocTemplateJson.toJson(part.snapshot());
        String note = total == 1 ? null : chunkNote(index, total, part.label());
        List<Map<String, Object>> failures = run.failures();
        String feedback = null;

        for (int local = 0; local < attempts(); local++) {
            int attempt = ++run.attempts()[0];
            long attemptStarted = System.currentTimeMillis();
            String systemPrompt = DocTemplatePrompts.system();
            String userPrompt = DocTemplatePrompts.user(snapshotJson, hint, feedback, note);

            if (run.listener().aborted()) throw new DocTemplateAiAbortedException();
            run.listener().stage(DocTemplateAiStage.PROMPT);
            run.listener().stage(DocTemplateAiStage.CALL);
            DocTemplateAiClient.Response response;
            try {
                // 先建思维链行，再发请求：流式内容才有地方写进去
                notifyStarted(run, attempt, systemPrompt, userPrompt);
                response = client.complete(new DocTemplateAiClient.Request(
                        systemPrompt, userPrompt, config.getModel(), config.getTemperature(), run.maxTokens()),
                        deltaOf(run, attempt));
            } catch (DocTemplateAiBudgetException error) {
                if (run.listener().aborted()) throw new DocTemplateAiAbortedException();
                // 上限已经给足还被截断，说明这个模型的思考比计划本身长得多。重问是同一个请求：
                // 上限不会再涨，只会再等一次超时，还会把剩下的尝试次数耗掉。
                String lastError = message(error);
                failures.add(failure(attempt, DocTemplateAiStage.CALL, lastError, attemptStarted));
                report(run, new Attempt(attempt, DocTemplateAiStage.CALL, config.getModel(), systemPrompt,
                        userPrompt, null, null, null, null, elapsed(attemptStarted), lastError));
                log.warn("第 {} 次输出被截断，停止重试：{}", attempt, lastError);
                return null;
            } catch (Exception error) {
                // 流式读取被取消时抛的是 IO 异常而不是 InterruptedException，靠这个标志区分「取消」和「失败」
                if (run.listener().aborted()) throw new DocTemplateAiAbortedException();
                // 调用失败和解析失败都归到这一步：对模型而言都属于「上次输出不可用」
                String lastError = message(error);
                failures.add(failure(attempt, DocTemplateAiStage.CALL, lastError, attemptStarted));
                report(run, new Attempt(attempt, DocTemplateAiStage.CALL, config.getModel(), systemPrompt,
                        userPrompt, null, null, null, null, elapsed(attemptStarted), lastError));
                feedback = "上一次的输出不能用：" + lastError;
                log.warn("第 {} 次出计划失败（调用）：{}", attempt, lastError);
                continue;
            }

            DocTemplateAiClient.Usage usage = response.usage();
            Integer promptTokens = usage == null ? null : usage.promptTokens();
            Integer completionTokens = usage == null ? null : usage.completionTokens();

            run.listener().stage(DocTemplateAiStage.PARSE);
            DocTemplateMarkPlan plan;
            try {
                plan = DocTemplateMarkPlan.parse(response.text());
            } catch (Exception error) {
                String lastError = message(error);
                failures.add(failure(attempt, DocTemplateAiStage.PARSE, lastError, attemptStarted));
                report(run, new Attempt(attempt, DocTemplateAiStage.PARSE, config.getModel(), systemPrompt,
                        userPrompt, response.reasoning(), response.text(), promptTokens, completionTokens,
                        elapsed(attemptStarted), lastError));
                feedback = "上一次的输出不能用：" + lastError;
                log.warn("第 {} 次出计划失败（解析）：{}", attempt, lastError);
                continue;
            }

            run.listener().stage(DocTemplateAiStage.VALIDATE);
            try {
                plan.validate();
            } catch (IllegalArgumentException error) {
                String lastError = error.getMessage();
                failures.add(failure(attempt, DocTemplateAiStage.VALIDATE, lastError, attemptStarted));
                report(run, new Attempt(attempt, DocTemplateAiStage.VALIDATE, config.getModel(), systemPrompt,
                        userPrompt, response.reasoning(), response.text(), promptTokens, completionTokens,
                        elapsed(attemptStarted), lastError));
                feedback = "计划校验没通过：" + lastError;
                log.warn("第 {} 次出计划失败（校验）：{}", attempt, lastError);
                continue;
            }

            run.listener().stage(DocTemplateAiStage.CHECK);
            Map<String, Object> check = annotate.check(run.source().bytes(), run.source().fileType(), plan);
            if (!Boolean.TRUE.equals(check.get("ok"))) {
                String lastError = String.valueOf(check.get("error"));
                failures.add(failure(attempt, DocTemplateAiStage.CHECK, lastError, attemptStarted));
                report(run, new Attempt(attempt, DocTemplateAiStage.CHECK, config.getModel(), systemPrompt,
                        userPrompt, response.reasoning(), response.text(), promptTokens, completionTokens,
                        elapsed(attemptStarted), lastError));
                feedback = "落笔或渲染没通过：" + lastError + loopSummary(plan);
                log.warn("第 {} 次出计划失败（自检）：{}", attempt, lastError);
                continue;
            }

            report(run, new Attempt(attempt, DocTemplateAiStage.CHECK, config.getModel(), systemPrompt,
                    userPrompt, response.reasoning(), response.text(), promptTokens, completionTokens,
                    elapsed(attemptStarted), null));
            log.info("第 {} 次出计划通过：{} 个块，{} 条标记", attempt, plan.blocks().size(), plan.marks().size());
            return new PartResult(plan, check);
        }
        return null;
    }

    /**
     * 分片计划合并后的整体自检：各片各自通过，不代表合起来也成立
     * （同一格被两片标了不同字段、块编码合并后类型冲突这类问题只在这一步暴露）。
     *
     * @return 自检结果；没通过时返回 {@code null}，原因已记进失败清单
     */
    private Map<String, Object> mergedCheck(DocTemplateMarkPlan plan, List<String> warnings, Run run) {
        int attempt = run.attempts()[0];
        long started = System.currentTimeMillis();
        run.listener().stage(DocTemplateAiStage.VALIDATE);
        Map<String, Object> check;
        try {
            plan.validate();
            run.listener().stage(DocTemplateAiStage.CHECK);
            check = annotate.check(run.source().bytes(), run.source().fileType(), plan);
        } catch (IllegalArgumentException error) {
            check = new LinkedHashMap<>();
            check.put("ok", false);
            check.put("error", error.getMessage());
        }
        if (!Boolean.TRUE.equals(check.get("ok"))) {
            String error = String.valueOf(check.get("error"));
            run.failures().add(failure(attempt, DocTemplateAiStage.CHECK, error, started));
            log.warn("分片计划合并后自检没通过：{}", error);
            return null;
        }
        // 合并时的告警并进自检告警：它们不影响落库，但都是「这里需要看一眼」的信息
        List<String> all = new ArrayList<>(warnings);
        if (check.get("warnings") instanceof List<?> existing) {
            for (Object item : existing) all.add(String.valueOf(item));
        }
        check.put("warnings", all);
        return check;
    }

    private Map<String, Object> failure(int index, List<DocTemplateAiChunks.Part> parts, Run run) {
        String last = run.failures().isEmpty() ? "（没有记录）" : String.valueOf(
                run.failures().get(run.failures().size() - 1).get("error"));
        String where = parts.size() == 1 ? "" : "（第 " + index + "/" + parts.size() + " 片："
                + parts.get(index - 1).label() + "）";
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", false);
        result.put("error", "尝试 " + attempts() + " 次仍未生成可用计划" + where + "，最后一次失败原因：" + last);
        result.put("attempts", run.attempts()[0]);
        result.put("parts", parts.size());
        result.put("failures", run.failures());
        result.put("elapsed_ms", elapsed(run.started()));
        return result;
    }

    private Map<String, Object> mergeFailure(DocTemplateMarkPlan plan, List<DocTemplateAiChunks.Part> parts, Run run) {
        String last = run.failures().isEmpty() ? "（没有记录）" : String.valueOf(
                run.failures().get(run.failures().size() - 1).get("error"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ok", false);
        result.put("error", parts.size() + " 片的计划各自通过，合并后自检没通过：" + last);
        result.put("attempts", run.attempts()[0]);
        result.put("parts", parts.size());
        result.put("failures", run.failures());
        // 合并后的计划一并回显：出问题的是跨片的组合，光看分片看不出来
        result.put("plan", plan.toMap());
        result.put("elapsed_ms", elapsed(run.started()));
        return result;
    }

    /**
     * 分片时附在提示词里的说明。
     *
     * <p>三件事必须说清楚：这是整份文档的一部分（别以为文档就这么点内容）、坐标用绝对值（别自己重排）、
     * 同一数据块在别的片里也出现时用同一个编码（合并靠编码对齐）。</p>
     */
    private static String chunkNote(int index, int total, String label) {
        return "整份文档的结构超过单次输入上限，已按位置切成 " + total + " 片，这是第 " + index + " 片（"
                + label + "）。只标注这一片里出现的段落与表格；坐标一律用快照里给出的绝对下标，不要重排。"
                + "同一个数据块在其他片里也出现时，用同一个 code 与字段名，程序会按 code 合并。";
    }

    private static void report(Run run, Attempt attempt) {
        try {
            run.listener().attempt(attempt);
        } catch (RuntimeException error) {
            // 记录失败不能反过来把「已经算出计划」这件事弄丢
            log.warn("写入导入任务的尝试记录失败：attempt={}", attempt.attempt(), error);
        }
    }

    private void notifyStarted(Run run, int attempt, String systemPrompt, String userPrompt) {
        try {
            run.listener().attemptStarted(attempt, config.getModel(), systemPrompt, userPrompt);
        } catch (RuntimeException error) {
            log.warn("记录导入任务的尝试开始失败：attempt={}", attempt, error);
        }
    }

    /** 流式回调：这里只转发，节流与落库都在监听方做；转发本身失败不能中断模型调用。 */
    private static DocTemplateAiClient.Delta deltaOf(Run run, int attempt) {
        return (reasoning, content) -> {
            try {
                run.listener().delta(attempt, reasoning, content);
            } catch (RuntimeException ignored) {
                // 过程记录是旁路，写不进去也不该把这次调用搞挂
            }
        };
    }

    private static long elapsed(long started) {
        return System.currentTimeMillis() - started;
    }

    private static Map<String, Object> failure(int attempt, DocTemplateAiStage stage, String error, long started) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("attempt", attempt);
        item.put("stage", stage.name().toLowerCase(java.util.Locale.ROOT));
        item.put("error", error);
        item.put("elapsed_ms", elapsed(started));
        return item;
    }

    /**
     * 把上一次写出的循环标记摘出来，跟在失败原因后面一起回灌。
     *
     * <p>重试时模型看不到自己的上一版输出，只拿到一句错误，于是按同一份快照重新推一遍 ——
     * 遇到「外层明细里套着一段子明细」这种表，它会稳定地再写一次嵌套，三次尝试一模一样。
     * 带上它自己写的范围和一行改法，才能让它就地改而不是重写。</p>
     */
    private static String loopSummary(DocTemplateMarkPlan plan) {
        List<String> loops = new ArrayList<>();
        for (DocTemplateMarkPlan.Mark mark : plan.marks()) {
            if (!"loop".equals(mark.kind()) && !"region".equals(mark.kind())) continue;
            DocTemplateMarkPlan.At at = mark.at();
            StringBuilder coords = new StringBuilder("{");
            if (at.paragraph() != null) coords.append("paragraph:").append(at.paragraph()).append(", ");
            if (at.sheet() != null) coords.append("sheet:").append(at.sheet()).append(", ");
            if (at.table() != null) coords.append("table:").append(at.table()).append(", ");
            if (at.row() != null) {
                coords.append("row:").append(at.row());
                if (at.rowTo() != null) coords.append(", rowTo:").append(at.rowTo());
            }
            coords.append('}');
            loops.add("- " + mark.kind() + " " + mark.block() + " " + coords);
        }
        if (loops.isEmpty()) return "";
        return "\n\n你上一次写的循环标记：\n" + String.join("\n", loops)
                + "\n两个范围互相包含时只能留一层，不要重写一份结构相同的计划。";
    }

    private int attempts() {
        return Math.max(1, config.getMaxAttempts());
    }

    private int maxInputChars() {
        return config.getMaxInputChars() <= 0 ? DEFAULT_MAX_INPUT : config.getMaxInputChars();
    }

    private static String message(Throwable error) {
        String text = error.getMessage();
        if (text != null && !text.isBlank()) return text;
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }
}
