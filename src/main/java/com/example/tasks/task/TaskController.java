package com.example.tasks.task;

import com.example.tasks.task.dto.CreateTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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

	@GetMapping("/{id}")
	TaskResponse get(@PathVariable("id") UUID id) {
		return this.tasks.get(id);
	}

}
