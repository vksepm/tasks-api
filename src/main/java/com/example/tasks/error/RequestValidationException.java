package com.example.tasks.error;

import java.io.Serializable;
import java.util.List;

public class RequestValidationException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	private final List<FieldViolation> errors;

	public RequestValidationException(List<FieldViolation> errors) {
		super("Request validation failed.");
		this.errors = List.copyOf(errors);
	}

	public List<FieldViolation> getErrors() {
		return this.errors;
	}

	public record FieldViolation(String field, String message) implements Serializable {
	}

}
