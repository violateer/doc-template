package io.github.violateer.doctemplate.starter.controller;

import io.github.violateer.doctemplate.starter.auth.DocTemplateGuard;
import io.github.violateer.doctemplate.starter.service.DocTemplateService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/doc-template/templates")
public class DocTemplateTemplateController {
    private final DocTemplateService service;
    private final DocTemplateGuard guard;

    public DocTemplateTemplateController(DocTemplateService service, DocTemplateGuard guard) {
        this.service = service;
        this.guard = guard;
    }

    /**
     * 模板列表。
     *
     * <p>带 {@code page} 参数时返回 {@code {records,total,page,size,pages}} 分页结构，
     * 支持 {@code keyword}（模板名称 / 编码）与 {@code status} 过滤；
     * 不带 {@code page} 时保持旧行为，返回完整数组。</p>
     */
    @GetMapping
    public Object list(
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "size", required = false, defaultValue = "20") Integer size,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "status", required = false) String status) {
        if (page == null) return service.templates();
        return service.templatesPage(page, size == null ? 20 : size, keyword, status);
    }

    /** 模板总览统计，供列表页顶部的统计卡片使用（与分页无关）。 */
    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return service.templateStats();
    }

    @GetMapping("/{id}")
    public Map<String, Object> get(@PathVariable("id") long id) {
        return service.template(id);
    }

    @PostMapping
    public Map<String, Object> create(@RequestBody Map<String, Object> body) {
        return service.createTemplate(body);
    }

    @PutMapping("/{id}")
    public Map<String, Object> update(@PathVariable("id") long id, @RequestBody Map<String, Object> body) {
        return service.updateTemplate(id, body);
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable("id") long id) {
        service.deleteTemplate(id);
        return Map.of("success", true);
    }

    /**
     * 批量删除模板，请求体 {@code {"ids":[1,2,3]}}。
     *
     * <p>逐条删除，单条失败不影响其他条；返回 {@code {deleted, failed:[{id, message}]}}，
     * 前端按它提示「成功 n 条 / 失败 m 条」。用 POST 而不是带 body 的 DELETE，
     * 是因为不少网关和客户端会丢掉 DELETE 的请求体。</p>
     */
    @PostMapping("/batch-delete")
    public Map<String, Object> batchDelete(@RequestBody Map<String, Object> body) {
        return service.deleteTemplates(body);
    }

    @PostMapping(value = "/{id}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> upload(@PathVariable("id") long id, @RequestPart("file") MultipartFile file) throws Exception {
        return service.upload(id, file);
    }

    @GetMapping("/{id}/versions")
    public List<Map<String, Object>> versions(@PathVariable("id") long id) {
        return service.versions(id);
    }

    @DeleteMapping("/{id}/versions/{versionId}")
    public Map<String, Object> deleteVersion(@PathVariable("id") long id, @PathVariable("versionId") long versionId) {
        service.deleteVersion(id, versionId);
        return Map.of("success", true);
    }

    /**
     * 把历史版本切换为当前版本：后续生成都用这一版模板文件。
     */
    @PutMapping("/{id}/versions/{versionId}/current")
    public Map<String, Object> useVersion(@PathVariable("id") long id, @PathVariable("versionId") long versionId) {
        return service.setCurrentVersion(id, versionId);
    }

    /**
     * 改版本名称：只改列表展示与下载用的文件名，不动文件内容与版本号。
     *
     * <p>请求体接受 {@code {"fileName":"..."}}，也接受 {@code {"name":"..."}}；
     * 不写扩展名时沿用原文件的扩展名。</p>
     */
    @PutMapping("/{id}/versions/{versionId}")
    public Map<String, Object> renameVersion(@PathVariable("id") long id,
                                             @PathVariable("versionId") long versionId,
                                             @RequestBody Map<String, Object> body) {
        Object name = body == null ? null : (body.get("fileName") != null ? body.get("fileName") : body.get("name"));
        return service.renameVersion(id, versionId, name == null ? null : String.valueOf(name));
    }

    /**
     * 覆盖更新：用上传的文件替换该版本的内容，版本号与版本名称都不变，不新增版本。
     *
     * <p>存储上写的是同一个对象，下载地址不变；文件类型必须与当前版本一致，要换类型请上传新版本。</p>
     */
    @PutMapping(value = "/{id}/versions/{versionId}/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> replaceVersion(@PathVariable("id") long id,
                                              @PathVariable("versionId") long versionId,
                                              @RequestPart("file") MultipartFile file) throws Exception {
        return service.replaceVersion(id, versionId, file);
    }

    @GetMapping("/versions/{versionId}/download")
    public ResponseEntity<byte[]> download(@PathVariable("versionId") long versionId) throws Exception {
        return DocTemplateFileResponses.attachment(service.versionFileBytes(versionId), service.versionFileName(versionId), service.versionContentType(versionId));
    }

    /**
     * 以 inline 方式返回存储的模板文件，供管理页直接预览。
     */
    @GetMapping("/versions/{versionId}/preview")
    public ResponseEntity<byte[]> preview(@PathVariable("versionId") long versionId) throws Exception {
        return DocTemplateFileResponses.inline(service.versionFileBytes(versionId), service.versionFileName(versionId), service.versionContentType(versionId));
    }

    /**
     * 列出当前模板文件里出现的 ${placeholder} 键。
     */
    @GetMapping("/{id}/placeholders")
    public Map<String, Object> placeholders(@PathVariable("id") long id) throws Exception {
        return service.placeholders(id);
    }

    /**
     * 用前端手填的参数模拟生成，并保存渲染结果。
     */
    @PostMapping("/{id}/generate")
    public Map<String, Object> generate(@PathVariable("id") long id, @RequestBody Map<String, Object> body) {
        return service.generate(id, body, guard.currentUser());
    }
}
