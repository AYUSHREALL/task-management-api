package com.ayush.taskapi.task;

public enum TaskStatus {
    TODO, IN_PROGRESS, DONE;

    public boolean canTransitionTo(TaskStatus next) {
        return this == next || switch (this) {
            case TODO -> next == IN_PROGRESS;
            case IN_PROGRESS -> next == TODO || next == DONE;
            case DONE -> next == IN_PROGRESS;
        };
    }
}
