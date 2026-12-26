package com.example.tasks.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.tasks.config.JacksonConfig;
import com.example.tasks.error.RequestValidationException;
import com.example.tasks.task.dto.PatchTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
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

	@Test
	@DisplayName("The one where PATCH /tasks/{id} completes a task and returns the updated representation")
	void patchTask_completedTrueDelegatesAndReturnsUpdatedTask() {
		given(this.taskService.patch(eq(TASK_ID), any(PatchTaskRequest.class)))
				.willReturn(new TaskResponse(TASK_ID, "Buy milk", COMPLETED_AT));

		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"completed\":true}")).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON).bodyJson()
				.isStrictlyEqualTo(completedJson());

		PatchTaskRequest request = capturedPatchRequest();
		assertThat(request.hasTitle()).isFalse();
		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isTrue();
	}

	@Test
	@DisplayName("The one where PATCH /tasks/{id} reopens a task")
	void patchTask_completedFalseDelegatesAndReturnsOpenTask() {
		given(this.taskService.patch(eq(TASK_ID), any(PatchTaskRequest.class)))
				.willReturn(new TaskResponse(TASK_ID, "Buy milk", null));

		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"completed\":false}")).hasStatusOk().bodyJson().isStrictlyEqualTo(openJson());

		PatchTaskRequest request = capturedPatchRequest();
		assertThat(request.hasTitle()).isFalse();
		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isFalse();
	}

	@Test
	@DisplayName("The one where PATCH /tasks/{id} trims a title-only update before delegating")
	void patchTask_titleOnlyTrimsTitleBeforeDelegating() {
		given(this.taskService.patch(eq(TASK_ID), any(PatchTaskRequest.class)))
				.willReturn(new TaskResponse(TASK_ID, "Buy oat milk", COMPLETED_AT));

		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"  Buy oat milk  \"}")).hasStatusOk().bodyJson()
				.isStrictlyEqualTo("{\"id\":\"" + TASK_ID
						+ "\",\"title\":\"Buy oat milk\",\"completedAt\":\"2026-12-25T10:15:30Z\"}");

		PatchTaskRequest request = capturedPatchRequest();
		assertThat(request.hasTitle()).isTrue();
		assertThat(request.getTitle()).isEqualTo("Buy oat milk");
		assertThat(request.hasCompleted()).isFalse();
	}

	@Test
	@DisplayName("The one where PATCH /tasks/{id} accepts title and completed together")
	void patchTask_titleAndCompletedTogether() {
		given(this.taskService.patch(eq(TASK_ID), any(PatchTaskRequest.class)))
				.willReturn(new TaskResponse(TASK_ID, "Buy oat milk", COMPLETED_AT));

		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"  Buy oat milk  \",\"completed\":true}")).hasStatusOk().bodyJson()
				.isStrictlyEqualTo("{\"id\":\"" + TASK_ID
						+ "\",\"title\":\"Buy oat milk\",\"completedAt\":\"2026-12-25T10:15:30Z\"}");

		PatchTaskRequest request = capturedPatchRequest();
		assertThat(request.hasTitle()).isTrue();
		assertThat(request.getTitle()).isEqualTo("Buy oat milk");
		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isTrue();
	}

	@Test
	@DisplayName("The one where repeating the same PATCH delegates again and returns the same representation")
	void patchTask_repeatedRequestReturnsSameRepresentation() {
		given(this.taskService.patch(eq(TASK_ID), any(PatchTaskRequest.class)))
				.willReturn(new TaskResponse(TASK_ID, "Buy milk", COMPLETED_AT));

		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"completed\":true}")).hasStatusOk().bodyJson().isStrictlyEqualTo(completedJson());
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON)
				.content("{\"completed\":true}")).hasStatusOk().bodyJson().isStrictlyEqualTo(completedJson());

		verify(this.taskService, times(2)).patch(eq(TASK_ID), any(PatchTaskRequest.class));
	}

	@Test
	@DisplayName("The one where DELETE /tasks/{id} returns 204 with an empty body")
	void deleteTask_returns204WithEmptyBody() {
		assertThat(this.mvc.delete().uri("/tasks/{id}", TASK_ID)).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();

		verify(this.taskService).delete(TASK_ID);
	}

	@ParameterizedTest(name = "The one where an invalid PATCH body {0} is rejected before the service")
	@MethodSource("invalidValidatedPatchBodies")
	@DisplayName("The one where invalid PATCH bodies fail validation before the service")
	void patchTask_rejectsInvalidBodyBeforeCallingService(String body) {
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON).content(body))
				.failure().hasRootCauseInstanceOf(RequestValidationException.class);

		verifyNoInteractions(this.taskService);
	}

	@ParameterizedTest(name = "The one where an unparseable PATCH body {0} is rejected before the service")
	@MethodSource("invalidBindingPatchBodies")
	@DisplayName("The one where unparseable PATCH bodies are rejected before the service")
	void patchTask_rejectsUnparseableBodyBeforeCallingService(String body) {
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus4xxClientError();

		verifyNoInteractions(this.taskService);
	}

	private PatchTaskRequest capturedPatchRequest() {
		ArgumentCaptor<PatchTaskRequest> request = ArgumentCaptor.forClass(PatchTaskRequest.class);
		verify(this.taskService).patch(eq(TASK_ID), request.capture());
		return request.getValue();
	}

	private static String openJson() {
		return "{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":null}";
	}

	private static String completedJson() {
		return "{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":\"2026-12-25T10:15:30Z\"}";
	}

	private static Stream<String> invalidValidatedPatchBodies() {
		return Stream.of("{}", "{\"title\":null}", "{\"title\":\"   \"}", "{\"title\":\"" + "a".repeat(256) + "\"}",
				"{\"completed\":null}");
	}

	private static Stream<String> invalidBindingPatchBodies() {
		return Stream.of("{\"completed\":\"true\"}", "{\"completed\":1}", "{\"completedAt\":\"2026-12-25T10:15:30Z\"}");
	}

}
