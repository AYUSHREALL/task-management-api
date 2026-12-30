package com.ayush.taskapi.task;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.OptimisticLockException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TaskPersistenceTests {
    @Autowired EntityManagerFactory factory;
    @Autowired TaskRepository repository;

    @Test
    void twoTransactionsCannotOverwriteTheSameVersion() {
        Task task = repository.saveAndFlush(new Task("Concurrent update", ""));
        try (var first = factory.createEntityManager(); var second = factory.createEntityManager()) {
            first.getTransaction().begin();
            second.getTransaction().begin();
            try {
                Task firstCopy = first.find(Task.class, task.getId());
                Task secondCopy = second.find(Task.class, task.getId());
                assertEquals(firstCopy.getVersion(), secondCopy.getVersion());
                firstCopy.changeStatus(TaskStatus.IN_PROGRESS);
                first.getTransaction().commit();

                secondCopy.changeStatus(TaskStatus.DONE);
                assertThrows(OptimisticLockException.class, second::flush);
            } finally {
                if (first.getTransaction().isActive()) first.getTransaction().rollback();
                if (second.getTransaction().isActive()) second.getTransaction().rollback();
            }
        }
        Task stored = repository.findById(task.getId()).orElseThrow();
        assertEquals(TaskStatus.IN_PROGRESS, stored.getStatus());
        assertEquals(1, stored.getVersion());
        repository.deleteById(task.getId());
    }
}
