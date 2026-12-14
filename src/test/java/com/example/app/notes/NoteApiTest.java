package com.example.app.notes;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NoteApiTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("delete from notes");
    }

    @Test
    void createNoteReturnsCreatedNote() {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                "/api/notes",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("title", "第一条笔记", "content", "正文内容")),
                new ParameterizedTypeReference<>() {
                });

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(((Number) body.get("id")).longValue()).isPositive();
        assertThat(body.get("title")).isEqualTo("第一条笔记");
        assertThat(body.get("content")).isEqualTo("正文内容");
        assertThat(body.get("createdAt")).isNotNull();
        assertThat(body.get("updatedAt")).isNotNull();
    }

    @Test
    void blankTitleIsRejectedWithFieldError() {
        ResponseEntity<Map<String, Object>> response = post(Map.of("title", "   ", "content", "正文内容"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("code")).isEqualTo("VALIDATION_ERROR");
        assertThat(fieldErrors(body)).containsKey("title");
    }

    @Test
    void oversizedTitleAndContentAreRejectedWithFieldErrors() {
        ResponseEntity<Map<String, Object>> response = post(Map.of(
                "title", "a".repeat(101),
                "content", "b".repeat(5001)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("code")).isEqualTo("VALIDATION_ERROR");
        assertThat(fieldErrors(body)).containsKeys("title", "content");
    }

    @Test
    @SuppressWarnings("unchecked")
    void listNotesUsesDefaultPaginationAndSortsByUpdatedAtDesc() {
        post(Map.of("title", "旧笔记", "content", "旧内容"));
        post(Map.of("title", "新笔记", "content", "新内容"));

        ResponseEntity<Map<String, Object>> response = get("/api/notes");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("page")).isEqualTo(1);
        assertThat(body.get("size")).isEqualTo(10);
        assertThat(((Number) body.get("total")).longValue()).isEqualTo(2);

        List<Map<String, Object>> items = (List<Map<String, Object>>) body.get("items");
        assertThat(items).hasSize(2);
        assertThat(items.get(0).get("title")).isEqualTo("新笔记");
        assertThat(items.get(1).get("title")).isEqualTo("旧笔记");
    }

    @Test
    void invalidPaginationParametersAreRejected() {
        ResponseEntity<Map<String, Object>> pageZero = get("/api/notes?page=0&size=10");
        assertThat(pageZero.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(pageZero.getBody()).isNotNull();
        assertThat(pageZero.getBody().get("code")).isEqualTo("VALIDATION_ERROR");

        ResponseEntity<Map<String, Object>> sizeTooLarge = get("/api/notes?page=1&size=101");
        assertThat(sizeTooLarge.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(sizeTooLarge.getBody()).isNotNull();
        assertThat(sizeTooLarge.getBody().get("code")).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void updateNoteReturnsUpdatedNote() {
        Map<String, Object> created = post(Map.of("title", "原标题", "content", "原内容")).getBody();
        assertThat(created).isNotNull();
        long id = ((Number) created.get("id")).longValue();
        Instant originalUpdatedAt = Instant.parse((String) created.get("updatedAt"));

        ResponseEntity<Map<String, Object>> response = put(
                "/api/notes/" + id,
                Map.of("title", "新标题", "content", "新内容"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(((Number) body.get("id")).longValue()).isEqualTo(id);
        assertThat(body.get("title")).isEqualTo("新标题");
        assertThat(body.get("content")).isEqualTo("新内容");
        assertThat((String) body.get("createdAt")).isEqualTo(created.get("createdAt"));
        assertThat(Instant.parse((String) body.get("updatedAt"))).isAfter(originalUpdatedAt);
    }

    @Test
    void updateMissingNoteReturnsNotFound() {
        ResponseEntity<Map<String, Object>> response = put(
                "/api/notes/999999",
                Map.of("title", "标题", "content", "内容"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("code")).isEqualTo("NOTE_NOT_FOUND");
        assertThat(body.get("message")).isEqualTo("笔记不存在");
    }

    @Test
    void deleteNoteRemovesItFromList() {
        Map<String, Object> created = post(Map.of("title", "待删除", "content", "内容")).getBody();
        assertThat(created).isNotNull();
        long id = ((Number) created.get("id")).longValue();

        ResponseEntity<Void> deleteResponse = restTemplate.exchange(
                "/api/notes/" + id,
                HttpMethod.DELETE,
                null,
                Void.class);

        assertThat(deleteResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        Map<String, Object> listBody = get("/api/notes").getBody();
        assertThat(listBody).isNotNull();
        assertThat(((Number) listBody.get("total")).longValue()).isZero();
    }

    @Test
    void deleteMissingNoteReturnsNotFound() {
        ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                "/api/notes/999999",
                HttpMethod.DELETE,
                null,
                new ParameterizedTypeReference<>() {
                });

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Map<String, Object> body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("code")).isEqualTo("NOTE_NOT_FOUND");
        assertThat(body.get("message")).isEqualTo("笔记不存在");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> fieldErrors(Map<String, Object> body) {
        return (Map<String, Object>) body.get("fieldErrors");
    }

    private ResponseEntity<Map<String, Object>> post(Map<String, Object> payload) {
        return restTemplate.exchange(
                "/api/notes",
                HttpMethod.POST,
                new HttpEntity<>(payload),
                new ParameterizedTypeReference<>() {
                });
    }

    private ResponseEntity<Map<String, Object>> get(String path) {
        return restTemplate.exchange(
                path,
                HttpMethod.GET,
                null,
                new ParameterizedTypeReference<>() {
                });
    }

    private ResponseEntity<Map<String, Object>> put(String path, Map<String, Object> payload) {
        return restTemplate.exchange(
                path,
                HttpMethod.PUT,
                new HttpEntity<>(payload),
                new ParameterizedTypeReference<>() {
                });
    }
}
