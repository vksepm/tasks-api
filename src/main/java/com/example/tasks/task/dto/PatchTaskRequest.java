package com.example.tasks.task.dto;

import com.example.tasks.error.RequestValidationException;
import com.example.tasks.error.RequestValidationException.FieldViolation;
import com.fasterxml.jackson.annotation.JsonSetter;
import java.util.ArrayList;
import java.util.List;

public class PatchTaskRequest {

	private boolean titlePresent;

	private String title;

	private boolean completedPresent;

	private Boolean completed;

	@JsonSetter("title")
	public void setTitle(String title) {
		this.titlePresent = true;
		this.title = (title == null) ? null : title.strip();
	}

	@JsonSetter("completed")
	public void setCompleted(Boolean completed) {
		this.completedPresent = true;
		this.completed = completed;
	}

	public boolean hasTitle() {
		return this.titlePresent;
	}

	public String getTitle() {
		return this.title;
	}

	public boolean hasCompleted() {
		return this.completedPresent;
	}

	public Boolean getCompleted() {
		return this.completed;
	}

	public void validate() {
		List<FieldViolation> errors = new ArrayList<>();
		if (!this.titlePresent && !this.completedPresent) {
			errors.add(new FieldViolation("$", "must contain at least one of title or completed"));
		}
		if (this.titlePresent) {
			if (this.title == null || this.title.isBlank()) {
				errors.add(new FieldViolation("title", "must not be blank"));
			} else if (this.title.length() > 255) {
				errors.add(new FieldViolation("title", "must be at most 255 characters"));
			}
		}
		if (this.completedPresent && this.completed == null) {
			errors.add(new FieldViolation("completed", "must be a boolean"));
		}
		if (!errors.isEmpty()) {
			throw new RequestValidationException(errors);
		}
	}

}
