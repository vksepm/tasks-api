package com.example.tasks.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateTaskRequest(
		@NotBlank(message = "must not be blank") @Size(max = 255, message = "must be at most 255 characters") String title) {

	public CreateTaskRequest {
		title = (title == null) ? null : title.strip();
	}

}
