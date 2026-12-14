package com.example.app.notes;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.app.common.PageResponse;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class NoteService {

    private final NoteMapper noteMapper;

    public NoteService(NoteMapper noteMapper) {
        this.noteMapper = noteMapper;
    }

    public Note create(NoteRequest request) {
        Instant now = now();
        Note note = new Note();
        note.setTitle(request.title());
        note.setContent(request.content());
        note.setCreatedAt(now);
        note.setUpdatedAt(now);
        noteMapper.insert(note);
        return note;
    }

    public PageResponse<NoteResponse> list(int page, int size) {
        Page<Note> result = noteMapper.selectPage(
                new Page<>(page, size),
                Wrappers.<Note>lambdaQuery()
                        .orderByDesc(Note::getUpdatedAt)
                        .orderByDesc(Note::getId));
        List<NoteResponse> items = result.getRecords().stream().map(NoteResponse::from).toList();
        return new PageResponse<>(items, page, size, result.getTotal());
    }

    public Note update(long id, NoteRequest request) {
        Note note = noteMapper.selectById(id);
        if (note == null) {
            throw new NoteNotFoundException(id);
        }
        note.setTitle(request.title());
        note.setContent(request.content());
        note.setUpdatedAt(now());
        noteMapper.updateById(note);
        return note;
    }

    public void delete(long id) {
        if (noteMapper.deleteById(id) == 0) {
            throw new NoteNotFoundException(id);
        }
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
