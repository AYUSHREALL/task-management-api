package com.ayush.taskapi.task;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;

public final class TaskDtos {
    private TaskDtos() { }

    public record CreateTask(
        @NotBlank(message = "Title is required") @Size(max = 200) String title,
        @Size(max = 2000) String description
    ) { }

    public record UpdateStatus(
        @NotNull TaskStatus status,
        @NotNull @PositiveOrZero Long version
    ) { }

    public record TaskResponse(UUID id, String title, String description, TaskStatus status,
                               Instant createdAt, Instant updatedAt, long version) {
        public static TaskResponse from(Task task) {
            return new TaskResponse(task.getId(), task.getTitle(), task.getDescription(),
                task.getStatus(), task.getCreatedAt(), task.getUpdatedAt(), task.getVersion());
        }
    }

    public record TaskPage(List<TaskResponse> content, int page, int size,
                           long totalElements, int totalPages) {
        public static TaskPage from(Page<Task> page) {
            return new TaskPage(page.getContent().stream().map(TaskResponse::from).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }
}
