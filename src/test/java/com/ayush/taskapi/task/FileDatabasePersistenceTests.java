package com.ayush.taskapi.task;

import com.ayush.taskapi.TaskManagementApiApplication;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import static org.junit.jupiter.api.Assertions.*;

class FileDatabasePersistenceTests {
    @TempDir Path directory;

    @Test
    void retainsTaskAndAllowsWritesAfterContextRestart() {
        UUID id;
        long version;
        try (var first = start()) {
            TaskService service = first.getBean(TaskService.class);
            var task = service.create(new TaskDtos.CreateTask("Persist across restart", null));
            var updated = service.updateStatus(task.id(),
                new TaskDtos.UpdateStatus(TaskStatus.IN_PROGRESS, task.version()));
            id = updated.id();
            version = updated.version();
        }
        try (var second = start()) {
            TaskService service = second.getBean(TaskService.class);
            var restored = service.get(id);
            assertEquals("Persist across restart", restored.title());
            assertEquals(TaskStatus.IN_PROGRESS, restored.status());
            assertEquals(version, restored.version());
            var completed = service.updateStatus(id, new TaskDtos.UpdateStatus(TaskStatus.DONE, version));
            assertEquals(TaskStatus.DONE, completed.status());
            service.delete(id);
            assertThrows(TaskNotFoundException.class, () -> service.get(id));
        }
    }

    private ConfigurableApplicationContext start() {
        String database = directory.resolve("tasks").toAbsolutePath().toString().replace('\\', '/');
        return new SpringApplicationBuilder(TaskManagementApiApplication.class)
            .web(WebApplicationType.NONE)
            .run("--spring.profiles.active=local", "--spring.main.banner-mode=off",
                "--spring.datasource.url=jdbc:h2:file:" + database
                    + ";MODE=PostgreSQL;DB_CLOSE_ON_EXIT=FALSE;WRITE_DELAY=0");
    }
}
