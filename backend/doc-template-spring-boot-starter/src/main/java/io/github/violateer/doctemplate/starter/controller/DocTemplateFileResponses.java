package io.github.violateer.doctemplate.starter.controller;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/**
 * 文件响应的两种姿态：{@code inline} 给浏览器直接打开（预览），{@code attachment} 触发下载。
 *
 * <p>文件名按 UTF-8 编码，中文名在各浏览器下都能正确落盘；预览额外带 {@code no-store}，
 * 模板或导入任务被替换后不会拿到上一次的缓存。</p>
 */
final class DocTemplateFileResponses {

    private DocTemplateFileResponses() {
    }

    static ResponseEntity<byte[]> inline(byte[] bytes, String name, String contentType) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(name, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(bytes);
    }

    static ResponseEntity<byte[]> attachment(byte[] bytes, String name, String contentType) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }
}
