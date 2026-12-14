package com.example.app.notes;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record NoteRequest(
        @NotBlank(message = "标题不能为空")
        @Size(max = 100, message = "标题长度不能超过 100 字符")
        String title,
        @Size(max = 5000, message = "正文长度不能超过 5000 字符")
        String content) {
}
