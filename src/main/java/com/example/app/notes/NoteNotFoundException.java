package com.example.app.notes;

public class NoteNotFoundException extends RuntimeException {

    public NoteNotFoundException(long id) {
        super("笔记不存在: " + id);
    }
}
