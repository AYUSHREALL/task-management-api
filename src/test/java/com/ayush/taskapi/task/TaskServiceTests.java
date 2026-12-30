package com.ayush.taskapi.task;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskServiceTests {
    @Mock TaskRepository repository;
    @InjectMocks TaskService service;

    @Test
    void normalizesTitleAndOptionalDescription() {
        when(repository.saveAndFlush(any(Task.class))).thenAnswer(call -> call.getArgument(0));
        var response = service.create(new TaskDtos.CreateTask("  Write tests  ", null));
        assertEquals("Write tests", response.title());
        assertEquals("", response.description());
        assertEquals(TaskStatus.TODO, response.status());
    }

    @Test
    void missingTaskDoesNotTriggerAWrite() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());
        assertThrows(TaskNotFoundException.class,
            () -> service.updateStatus(id, new TaskDtos.UpdateStatus(TaskStatus.IN_PROGRESS, 0L)));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void staleVersionDoesNotChangeTask() {
        UUID id = UUID.randomUUID();
        Task task = new Task("Test", "");
        when(repository.findById(id)).thenReturn(Optional.of(task));
        assertThrows(TaskConflictException.class,
            () -> service.updateStatus(id, new TaskDtos.UpdateStatus(TaskStatus.IN_PROGRESS, 9L)));
        assertEquals(TaskStatus.TODO, task.getStatus());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void validStatusUpdateIsPersisted() {
        UUID id = UUID.randomUUID();
        Task task = new Task("Test", "");
        when(repository.findById(id)).thenReturn(Optional.of(task));
        when(repository.saveAndFlush(task)).thenReturn(task);
        var response = service.updateStatus(id, new TaskDtos.UpdateStatus(TaskStatus.IN_PROGRESS, 0L));
        assertEquals(TaskStatus.IN_PROGRESS, response.status());
        verify(repository).saveAndFlush(task);
    }

    @ParameterizedTest
    @CsvSource({"TODO,TODO,true", "TODO,IN_PROGRESS,true", "TODO,DONE,false",
        "IN_PROGRESS,TODO,true", "IN_PROGRESS,IN_PROGRESS,true", "IN_PROGRESS,DONE,true",
        "DONE,TODO,false", "DONE,IN_PROGRESS,true", "DONE,DONE,true"})
    void checksEveryStatusTransition(TaskStatus from, TaskStatus to, boolean allowed) {
        assertEquals(allowed, from.canTransitionTo(to));
    }
}
