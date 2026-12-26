package com.example.tasks.task;

import com.example.tasks.error.RequestValidationException;
import com.example.tasks.error.RequestValidationException.FieldViolation;
import com.example.tasks.task.dto.CreateTaskRequest;
import com.example.tasks.task.dto.PageResponse;
import com.example.tasks.task.dto.PatchTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// Handler method mapping and ResponseEntity.created verified against:
// https://docs.spring.io/spring-boot/4.0/reference/web/servlet.html
@RestController
@RequestMapping("/tasks")
class TaskController {

	private final TaskService tasks;

	TaskController(TaskService tasks) {
		this.tasks = tasks;
	}

	@PostMapping
	ResponseEntity<TaskResponse> create(@Valid @RequestBody CreateTaskRequest request) {
		TaskResponse created = this.tasks.create(request.title());
		return ResponseEntity.created(URI.create("/tasks/" + created.id())).body(created);
	}

	@GetMapping
	PageResponse list(@RequestParam(name = "page", defaultValue = "0") int page,
			@RequestParam(name = "size", defaultValue = "20") int size) {
		List<FieldViolation> errors = new ArrayList<>();
		if (page < 0) {
			errors.add(new FieldViolation("page", "must be greater than or equal to 0"));
		}
		if (size < 1 || size > 100) {
			errors.add(new FieldViolation("size", "must be between 1 and 100"));
		}
		if (!errors.isEmpty()) {
			throw new RequestValidationException(errors);
		}
		return this.tasks.list(page, size);
	}

	@GetMapping("/{id}")
	TaskResponse get(@PathVariable("id") UUID id) {
		return this.tasks.get(id);
	}

	@PatchMapping("/{id}")
	TaskResponse patch(@PathVariable("id") UUID id, @RequestBody PatchTaskRequest request) {
		request.validate();
		return this.tasks.patch(id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
		this.tasks.delete(id);
		return ResponseEntity.noContent().build();
	}

}
