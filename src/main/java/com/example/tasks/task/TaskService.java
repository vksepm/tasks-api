package com.example.tasks.task;

import com.example.tasks.error.TaskNotFoundException;
import com.example.tasks.task.dto.PageResponse;
import com.example.tasks.task.dto.PatchTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TaskService {

	private final TaskRepository repository;

	private final Clock clock;

	public TaskService(TaskRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	// Declarative transaction boundaries on service methods; read-only for reads.
	// Source:
	// https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html
	@Transactional
	public TaskResponse create(String title) {
		Task task = new Task(UUID.randomUUID(), title, null, this.clock.instant());
		return toResponse(this.repository.save(task));
	}

	@Transactional(readOnly = true)
	public TaskResponse get(UUID id) {
		return toResponse(findTask(id));
	}

	@Transactional(readOnly = true)
	public PageResponse list(int page, int size) {
		Page<Task> tasks = this.repository.findAllByOrderByCreatedAtAscIdAsc(PageRequest.of(page, size));
		return new PageResponse(tasks.getContent().stream().map(TaskService::toResponse).toList(), page, size,
				tasks.getTotalElements());
	}

	@Transactional
	public TaskResponse patch(UUID id, PatchTaskRequest request) {
		Task task = findTask(id);
		boolean changed = false;
		if (request.hasTitle() && !request.getTitle().equals(task.getTitle())) {
			task.setTitle(request.getTitle());
			changed = true;
		}
		if (request.hasCompleted()) {
			if (Boolean.TRUE.equals(request.getCompleted())) {
				if (task.getCompletedAt() == null) {
					task.setCompletedAt(this.clock.instant());
					changed = true;
				}
			} else if (task.getCompletedAt() != null) {
				task.setCompletedAt(null);
				changed = true;
			}
		}
		if (changed) {
			task = this.repository.save(task);
		}
		return toResponse(task);
	}

	@Transactional
	public void delete(UUID id) {
		this.repository.delete(findTask(id));
	}

	private Task findTask(UUID id) {
		return this.repository.findById(id).orElseThrow(() -> new TaskNotFoundException(id));
	}

	private static TaskResponse toResponse(Task task) {
		return new TaskResponse(task.getId(), task.getTitle(), task.getCompletedAt());
	}

}
