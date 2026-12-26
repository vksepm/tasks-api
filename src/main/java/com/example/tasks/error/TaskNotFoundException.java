package com.example.tasks.error;

import java.util.UUID;

public class TaskNotFoundException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final UUID taskId;

	public TaskNotFoundException(UUID taskId) {
		super("Task " + taskId + " was not found.");
		this.taskId = taskId;
	}

	public UUID getTaskId() {
		return this.taskId;
	}

}
