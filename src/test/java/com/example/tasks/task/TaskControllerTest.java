package com.example.tasks.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import com.example.tasks.config.JacksonConfig;
import com.example.tasks.task.dto.TaskResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(TaskController.class)
@Import(JacksonConfig.class)
@DisplayName("The one where task HTTP requests behave as specified")
class TaskControllerTest {

	private static final UUID TASK_ID = UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6");

	private static final Instant COMPLETED_AT = Instant.parse("2026-12-25T10:15:30Z");

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private TaskService taskService;

	@Test
	@DisplayName("The one where POST /tasks returns 201 with Location and the created open task")
	void createTask_returns201WithLocationAndOpenTask() {
		given(this.taskService.create("Buy milk")).willReturn(new TaskResponse(TASK_ID, "Buy milk", null));

		assertThat(this.mvc.post().uri("/tasks").contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"Buy milk\"}")).hasStatus(HttpStatus.CREATED)
				.hasContentType(MediaType.APPLICATION_JSON).hasHeader("Location", "/tasks/" + TASK_ID).bodyJson()
				.isStrictlyEqualTo("{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":null}");
		verify(this.taskService).create("Buy milk");
	}

	@Test
	@DisplayName("The one where POST /tasks trims surrounding whitespace before delegating")
	void createTask_trimsTitleBeforeDelegating() {
		given(this.taskService.create("Buy milk")).willReturn(new TaskResponse(TASK_ID, "Buy milk", null));

		assertThat(this.mvc.post().uri("/tasks").contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"  Buy milk  \"}")).hasStatus(HttpStatus.CREATED).bodyJson()
				.isStrictlyEqualTo("{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":null}");
		verify(this.taskService).create("Buy milk");
	}

	@Test
	@DisplayName("The one where GET /tasks/{id} returns the stored open task")
	void getTask_returnsOpenTask() {
		given(this.taskService.get(TASK_ID)).willReturn(new TaskResponse(TASK_ID, "Buy milk", null));

		assertThat(this.mvc.get().uri("/tasks/{id}", TASK_ID)).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON)
				.bodyJson()
				.isStrictlyEqualTo("{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":null}");
		verify(this.taskService).get(TASK_ID);
	}

	@Test
	@DisplayName("The one where GET /tasks/{id} renders completedAt as a UTC timestamp with Z")
	void getTask_rendersCompletedAtAsUtcInstant() {
		given(this.taskService.get(TASK_ID)).willReturn(new TaskResponse(TASK_ID, "Buy milk", COMPLETED_AT));

		assertThat(this.mvc.get().uri("/tasks/{id}", TASK_ID)).hasStatusOk().bodyJson().isStrictlyEqualTo(
				"{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":\"2026-12-25T10:15:30Z\"}");
	}

}
