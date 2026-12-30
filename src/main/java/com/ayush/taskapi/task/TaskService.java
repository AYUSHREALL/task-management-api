package com.ayush.taskapi.task;

import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.ayush.taskapi.task.TaskDtos.*;

@Service
@Transactional
public class TaskService {
    private final TaskRepository repository;

    public TaskService(TaskRepository repository) { this.repository = repository; }

    @Transactional
    public TaskResponse create(CreateTask request) {
        String description = request.description() == null ? "" : request.description().strip();
        return TaskResponse.from(repository.saveAndFlush(new Task(request.title().strip(), description)));
    }

    public TaskResponse get(UUID id) { return TaskResponse.from(find(id)); }

    public TaskPage list(TaskStatus status, String query, int page, int size) {
        Specification<Task> filter = (root, criteria, builder) -> builder.conjunction();
        if (status != null) {
            filter = filter.and((root, criteria, builder) -> builder.equal(root.get("status"), status));
        }
        if (query != null && !query.isBlank()) {
            // Escape LIKE wildcards so a search for '%' or '_' is treated literally.
            String pattern = "%" + query.strip().toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            filter = filter.and((root, criteria, builder) -> builder.like(
                builder.lower(root.get("title")), pattern, '\\'));
        }
        var paging = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return TaskPage.from(repository.findAll(filter, paging));
    }

    @Transactional
    public TaskResponse updateStatus(UUID id, UpdateStatus request) {
        Task task = find(id);
        if (task.getVersion() != request.version()) {
            throw new TaskConflictException("Task has changed; fetch the latest version and retry");
        }
        if (!task.getStatus().canTransitionTo(request.status())) {
            throw new TaskConflictException("Cannot change status from " + task.getStatus() + " to " + request.status());
        }
        task.changeStatus(request.status());
        return TaskResponse.from(repository.saveAndFlush(task));
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(find(id));
        repository.flush();
    }

    private Task find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new TaskNotFoundException(id));
    }
}
