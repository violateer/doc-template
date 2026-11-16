package io.github.violateer.doctemplate.starter.controller;

import io.github.violateer.doctemplate.starter.ai.DocTemplateAiImportService;
import io.github.violateer.doctemplate.starter.auth.DocTemplateGuard;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * AI 导入任务接口：上传即执行，后台分析完建模板。
 *
 * <p>接口是异步的，不是同步的：分析要几十秒到几分钟，同步接口只能让页面一直转圈。
 * 创建任务后立刻返回，进度靠轮询详情；失败不留半截模板。</p>
 */
@RestController
@RequestMapping("/api/doc-template/ai/imports")
public class DocTemplateAiImportController {

    private final DocTemplateAiImportService imports;
    private final DocTemplateGuard guard;

    public DocTemplateAiImportController(DocTemplateAiImportService imports, DocTemplateGuard guard) {
        this.imports = imports;
        this.guard = guard;
    }

    /** 新建任务：文件 + 模板名 + 编码 + 补充要求。落一条任务并立即开始分析，不建模板。 */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> create(@RequestPart("file") MultipartFile file,
                                      @RequestParam(value = "templateName", required = false) String templateName,
                                      @RequestParam(value = "templateCode", required = false) String templateCode,
                                      @RequestParam(value = "hint", required = false) String hint) throws Exception {
        return imports.create(file, templateName, templateCode, hint, guard.currentUser());
    }

    /** 任务列表，服务端分页。 */
    @GetMapping
    public Map<String, Object> list(@RequestParam(value = "page", required = false, defaultValue = "1") Integer page,
                                    @RequestParam(value = "size", required = false, defaultValue = "10") Integer size,
                                    @RequestParam(value = "status", required = false) String status,
                                    @RequestParam(value = "keyword", required = false) String keyword) {
        return imports.page(page == null ? 1 : page, size == null ? 10 : size, status, keyword);
    }

    /** 详情：状态、阶段、阶段顺序、失败原因、每次尝试的思维链。 */
    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable("id") long id) {
        return imports.detail(id);
    }

    /** 轮询用的轻量进度：状态、阶段、思维链正文（含流式中间结果），不含提示词。 */
    @GetMapping("/{id}/progress")
    public Map<String, Object> progress(@PathVariable("id") long id) {
        return imports.progress(id);
    }

    /**
     * 下载上传的原文件。
     *
     * <p>详情页的「下载原文件」用它：分析结果对不对，要拿原稿比对。任务删除后文件一起清掉。</p>
     */
    @GetMapping("/{id}/file")
    public ResponseEntity<byte[]> file(@PathVariable("id") long id) throws Exception {
        DocTemplateAiImportService.OriginalFile file = imports.originalFile(id);
        return DocTemplateFileResponses.attachment(file.bytes(), file.name(), file.contentType());
    }

    /** 以 inline 方式返回原文件，供详情页直接预览。 */
    @GetMapping("/{id}/preview")
    public ResponseEntity<byte[]> preview(@PathVariable("id") long id) throws Exception {
        DocTemplateAiImportService.OriginalFile file = imports.originalFile(id);
        return DocTemplateFileResponses.inline(file.bytes(), file.name(), file.contentType());
    }

    /** 取消：未开始的直接取消，正在跑的下一次调模型前停下。 */
    @PostMapping("/{id}/cancel")
    public Map<String, Object> cancel(@PathVariable("id") long id) {
        return imports.cancel(id);
    }

    /**
     * 重新分析：清掉上一次的结果，再走一遍完整流程。
     *
     * <p>已经生成过模板的任务也能用，结果写回原来那个模板（新增一个版本、重建数据块），
     * 不会新建一个编码相同、内容重复的模板。</p>
     */
    @PostMapping("/{id}/rerun")
    public Map<String, Object> rerun(@PathVariable("id") long id) {
        return imports.rerun(id);
    }

    /** 删除任务（执行中的不能删），文件与思维链一起清掉；已生成的模板保留。 */
    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable("id") long id) {
        imports.delete(id);
        return Map.of("success", true);
    }

    /** 批量删除：逐条删，单条失败不影响其他条；已生成的模板保留。 */
    @PostMapping("/batch-delete")
    public Map<String, Object> batchDelete(@RequestBody Map<String, Object> body) {
        return imports.deleteBatch(body);
    }
}
