package com.ayush.taskapi.task;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskApiIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired TaskRepository repository;

    @BeforeEach
    void resetDatabase() { repository.deleteAll(); }

    @Test
    void createTrimsInputAndReturnsLocation() throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"title":"  Write tests  ","description":"  API coverage  "}
                    """))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", startsWith("/api/tasks/")))
            .andExpect(jsonPath("$.id").isString())
            .andExpect(jsonPath("$.title").value("Write tests"))
            .andExpect(jsonPath("$.description").value("API coverage"))
            .andExpect(jsonPath("$.status").value("TODO"))
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.createdAt").isString());
    }

    @Test
    void descriptionIsOptionalAndTitlesNeedNotBeUnique() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"Review\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.description").value(""));
        }
        mvc.perform(get("/api/tasks")).andExpect(jsonPath("$.totalElements").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"title\":null}", "{\"title\":\"\"}", "{\"title\":\"   \"}"})
    void rejectsMissingOrBlankTitle(String body) throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.errors.title").exists());
    }

    @Test
    void rejectsOversizedFields() throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"" + "x".repeat(201) + "\"}"))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"Valid\",\"description\":\"" + "x".repeat(2001) + "\"}"))
            .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"title\":123}", "{\"title\":true}", "{\"title\":[]}",
        "{\"title\":\"Valid\",\"description\":123}"})
    void rejectsNonStringTextFields(String body) throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());
        mvc.perform(get("/api/tasks")).andExpect(jsonPath("$.totalElements").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"status\":0,\"version\":0}",
        "{\"status\":\"IN_PROGRESS\",\"version\":0.9}",
        "{\"status\":\"IN_PROGRESS\",\"version\":\"0\"}"})
    void rejectsCoercedStatusOrVersion(String body) throws Exception {
        Task task = seed("Validate JSON types");
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
            .content(body)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/tasks/{id}", task.getId()))
            .andExpect(jsonPath("$.status").value("TODO"))
            .andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void acceptsExactFieldLengthLimits() throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
            .content("{\"title\":\"" + "x".repeat(200) + "\",\"description\":\"" + "y".repeat(2000) + "\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value("x".repeat(200)))
            .andExpect(jsonPath("$.description").value("y".repeat(2000)));
    }

    @Test
    void repeatingCurrentStatusPreservesVersion() throws Exception {
        Task task = seed("Repeat status");
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"TODO\",\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
    }

    @Test
    void methodAndMediaTypeErrorsUseProblemDetails() throws Exception {
        mvc.perform(put("/api/tasks").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string("Allow", containsString("POST")))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/tasks").contentType(MediaType.TEXT_PLAIN).content("hello"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"title\":\"Valid\",\"unexpected\":true}"})
    void rejectsMalformedOrUnknownFields(String body) throws Exception {
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isBadRequest());
    }

    @Test
    void emptyListIsSuccessful() throws Exception {
        mvc.perform(get("/api/tasks")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(0)))
            .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void retrievesExistingTask() throws Exception {
        Task task = seed("Review pull request");
        mvc.perform(get("/api/tasks/{id}", task.getId()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Review pull request"));
    }

    @Test
    void filtersByStatusAndCaseInsensitiveTitle() throws Exception {
        Task match = seed("Review API tests");
        match.changeStatus(TaskStatus.IN_PROGRESS);
        repository.saveAndFlush(match);
        seed("Review docs");
        mvc.perform(get("/api/tasks").param("status", "IN_PROGRESS").param("q", "API"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(match.getId().toString()));
    }

    @Test
    void searchTreatsSqlWildcardsLiterally() throws Exception {
        seed("100% coverage_under_test");
        seed("ordinary task");
        for (String query : new String[]{"%", "_"}) {
            mvc.perform(get("/api/tasks").param("q", query))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        }
    }

    @Test
    void paginatesAndReturnsEmptyPageBeyondTheEnd() throws Exception {
        seed("First"); seed("Second"); seed("Third");
        mvc.perform(get("/api/tasks").param("size", "2"))
            .andExpect(jsonPath("$.content", hasSize(2)))
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/tasks").param("page", "9").param("size", "2"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "size=0", "size=101", "status=UNKNOWN", "page=abc"})
    void rejectsInvalidQueryParameters(String query) throws Exception {
        mvc.perform(get("/api/tasks?" + query)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOversizedSearch() throws Exception {
        mvc.perform(get("/api/tasks").param("q", "x".repeat(201))).andExpect(status().isBadRequest());
    }

    @Test
    void statusUpdateIncrementsVersionAndRejectsStaleClient() throws Exception {
        Task task = seed("Implement API");
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"IN_PROGRESS\",\"version\":0}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.version").value(1));
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DONE\",\"version\":0}"))
            .andExpect(status().isConflict());
        mvc.perform(get("/api/tasks/{id}", task.getId()))
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void rejectsSkippedStatusTransition() throws Exception {
        Task task = seed("Implement API");
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"DONE\",\"version\":0}"))
            .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"status\":\"DONE\"}", "{\"status\":\"BOGUS\",\"version\":0}",
        "{\"status\":\"IN_PROGRESS\",\"version\":-1}", "{\"status\":null,\"version\":0}"})
    void rejectsInvalidStatusBody(String body) throws Exception {
        Task task = seed("Implement API");
        mvc.perform(patch("/api/tasks/{id}/status", task.getId()).contentType(MediaType.APPLICATION_JSON)
            .content(body)).andExpect(status().isBadRequest());
    }

    @Test
    void deleteReturnsNoContentAndIsThenNotFound() throws Exception {
        Task task = seed("Remove me");
        mvc.perform(delete("/api/tasks/{id}", task.getId())).andExpect(status().isNoContent());
        mvc.perform(get("/api/tasks/{id}", task.getId())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/tasks/{id}", task.getId())).andExpect(status().isNotFound());
    }

    @Test
    void validButMissingIdsReturn404() throws Exception {
        UUID missing = UUID.randomUUID();
        mvc.perform(get("/api/tasks/{id}", missing)).andExpect(status().isNotFound());
        mvc.perform(patch("/api/tasks/{id}/status", missing).contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"IN_PROGRESS\",\"version\":0}"))
            .andExpect(status().isNotFound());
        mvc.perform(delete("/api/tasks/{id}", missing)).andExpect(status().isNotFound());
    }

    @Test
    void malformedIdReturns400() throws Exception {
        mvc.perform(get("/api/tasks/not-a-uuid")).andExpect(status().isBadRequest());
    }

    @Test
    void openApiDocumentIsAvailable() throws Exception {
        mvc.perform(get("/openapi.yaml")).andExpect(status().isOk())
            .andExpect(content().string(containsString("openapi: 3.0.3")));
    }

    private Task seed(String title) { return repository.saveAndFlush(new Task(title, "")); }
}
