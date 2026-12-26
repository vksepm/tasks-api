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
import com.example.tasks.error.RequestValidationException.FieldViolation;
import com.example.tasks.task.dto.PageResponse;
import com.example.tasks.task.dto.PatchTaskRequest;
import com.example.tasks.task.dto.TaskResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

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

	@Test
	@DisplayName("The one where GET /tasks defaults to page 0 and size 20")
	void listTasks_usesDefaultPagination() {
		given(this.taskService.list(0, 20)).willReturn(new PageResponse(List.of(), 0, 20, 0));

		assertThat(this.mvc.get().uri("/tasks")).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON).bodyJson()
				.isStrictlyEqualTo("{\"items\":[],\"page\":0,\"size\":20,\"total\":0}");
		verify(this.taskService).list(0, 20);
	}

	@Test
	@DisplayName("The one where GET /tasks echoes explicit page and size")
	void listTasks_usesExplicitPageAndSize() {
		given(this.taskService.list(2, 5))
				.willReturn(new PageResponse(List.of(new TaskResponse(TASK_ID, "Buy milk", null)), 2, 5, 42));

		assertThat(this.mvc.get().uri("/tasks").param("page", "2").param("size", "5")).hasStatusOk().bodyJson()
				.isStrictlyEqualTo("{\"items\":[{\"id\":\"" + TASK_ID
						+ "\",\"title\":\"Buy milk\",\"completedAt\":null}],\"page\":2,\"size\":5,\"total\":42}");
		verify(this.taskService).list(2, 5);
	}

	@Test
	@DisplayName("The one where GET /tasks treats empty page and size as defaults")
	void listTasks_usesDefaultsForEmptyParameters() {
		given(this.taskService.list(0, 20)).willReturn(new PageResponse(List.of(), 0, 20, 0));

		assertThat(this.mvc.get().uri("/tasks").param("page", "").param("size", "")).hasStatusOk();
		verify(this.taskService).list(0, 20);
	}

	@Test
	@DisplayName("The one where GET /tasks accepts the maximum size of 100")
	void listTasks_acceptsMaximumSize() {
		given(this.taskService.list(0, 100)).willReturn(new PageResponse(List.of(), 0, 100, 0));

		assertThat(this.mvc.get().uri("/tasks").param("size", "100")).hasStatusOk().bodyJson()
				.isStrictlyEqualTo("{\"items\":[],\"page\":0,\"size\":100,\"total\":0}");
		verify(this.taskService).list(0, 100);
	}

	@Test
	@DisplayName("The one where GET /tasks returns an empty page with the real total past the end")
	void listTasks_returnsEmptyPageWithRealTotalPastTheEnd() {
		given(this.taskService.list(9, 20)).willReturn(new PageResponse(List.of(), 9, 20, 3));

		assertThat(this.mvc.get().uri("/tasks").param("page", "9")).hasStatusOk().bodyJson()
				.isStrictlyEqualTo("{\"items\":[],\"page\":9,\"size\":20,\"total\":3}");
	}

	@Test
	@DisplayName("The one where GET /tasks includes open and completed tasks in items and total")
	void listTasks_includesCompletedTasks() {
		given(this.taskService.list(0, 20))
				.willReturn(new PageResponse(
						List.of(new TaskResponse(TASK_ID, "Buy milk", null), new TaskResponse(
								UUID.fromString("9b2c4d6e-1f3a-4b5c-8d7e-6f0a1b2c3d4e"), "Pay rent", COMPLETED_AT)),
						0, 20, 2));

		assertThat(this.mvc.get().uri("/tasks")).hasStatusOk().bodyJson().isStrictlyEqualTo(
				"{\"items\":[{\"id\":\"" + TASK_ID + "\",\"title\":\"Buy milk\",\"completedAt\":null},{\"id\":"
						+ "\"9b2c4d6e-1f3a-4b5c-8d7e-6f0a1b2c3d4e\",\"title\":\"Pay rent\","
						+ "\"completedAt\":\"2026-12-25T10:15:30Z\"}],\"page\":0,\"size\":20,\"total\":2}");
	}

	@Test
	@DisplayName("The one where GET /tasks ignores unknown query parameters")
	void listTasks_ignoresUnknownQueryParameters() {
		given(this.taskService.list(0, 20)).willReturn(new PageResponse(List.of(), 0, 20, 0));

		assertThat(this.mvc.get().uri("/tasks").param("sort", "title").param("completed", "true")).hasStatusOk();
		verify(this.taskService).list(0, 20);
	}

	@Test
	@DisplayName("The one where GET /tasks rejects a negative page")
	void listTasks_rejectsNegativePage() {
		assertListValidationFails("page", "-1");
	}

	@Test
	@DisplayName("The one where GET /tasks rejects size below 1")
	void listTasks_rejectsSizeBelowOne() {
		assertListValidationFails("size", "0");
	}

	@Test
	@DisplayName("The one where GET /tasks rejects size above 100")
	void listTasks_rejectsSizeAbove100() {
		assertListValidationFails("size", "101");
	}

	@Test
	@DisplayName("The one where GET /tasks reports both pagination errors at once")
	void listTasks_rejectsBothInvalidParameters() {
		MvcTestResult result = this.mvc.get().uri("/tasks").param("page", "-1").param("size", "101").exchange();

		assertValidationFailure(result, "page", "size");
		verifyNoInteractions(this.taskService);
	}

	@ParameterizedTest(name = "The one where GET /tasks rejects non-integer {0}")
	@ValueSource(strings = {"page", "size"})
	@DisplayName("The one where GET /tasks rejects non-integer pagination")
	void listTasks_rejectsNonIntegerParameter(String parameter) {
		assertThat(this.mvc.get().uri("/tasks").param(parameter, "abc")).hasStatus4xxClientError();
		verifyNoInteractions(this.taskService);
	}

	private void assertListValidationFails(String parameter, String value) {
		MvcTestResult result = this.mvc.get().uri("/tasks").param(parameter, value).exchange();

		assertValidationFailure(result, parameter);
		verifyNoInteractions(this.taskService);
	}

	private static void assertValidationFailure(MvcTestResult result, String... expectedFields) {
		Throwable failure = result.getUnresolvedException();
		while (failure != null && !(failure instanceof RequestValidationException)) {
			failure = failure.getCause();
		}
		assertThat(failure).isInstanceOf(RequestValidationException.class);
		assertThat(((RequestValidationException) failure).getErrors()).extracting(FieldViolation::field)
				.containsExactly(expectedFields);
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
