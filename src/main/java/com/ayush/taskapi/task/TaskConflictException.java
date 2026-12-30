package com.ayush.taskapi.task;

public class TaskConflictException extends RuntimeException {
    public TaskConflictException(String message) { super(message); }
}
