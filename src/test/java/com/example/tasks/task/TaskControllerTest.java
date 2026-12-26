package com.example.tasks.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.tasks.config.JacksonConfig;
import com.example.tasks.error.TaskNotFoundException;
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
import org.junit.jupiter.params.provider.Arguments;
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
	@DisplayName("The one where invalid PATCH bodies return a 400 problem before the service")
	void patchTask_rejectsInvalidBodyBeforeCallingService(String body, String field, String message) {
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.APPLICATION_JSON).content(body))
				.hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(badRequestProblem("/tasks/" + TASK_ID, error(field, message)));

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
		assertThat(this.mvc.get().uri("/tasks").param("page", "-1")).hasStatus(HttpStatus.BAD_REQUEST)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(badRequestProblem("/tasks", error("page", "must be greater than or equal to 0")));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where GET /tasks rejects size below 1")
	void listTasks_rejectsSizeBelowOne() {
		assertThat(this.mvc.get().uri("/tasks").param("size", "0")).hasStatus(HttpStatus.BAD_REQUEST)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(badRequestProblem("/tasks", error("size", "must be between 1 and 100")));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where GET /tasks rejects size above 100")
	void listTasks_rejectsSizeAbove100() {
		assertThat(this.mvc.get().uri("/tasks").param("size", "101")).hasStatus(HttpStatus.BAD_REQUEST)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(badRequestProblem("/tasks", error("size", "must be between 1 and 100")));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where GET /tasks reports both pagination errors at once")
	void listTasks_rejectsBothInvalidParameters() {
		assertThat(this.mvc.get().uri("/tasks").param("page", "-1").param("size", "101"))
				.hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(badRequestProblem("/tasks", error("page", "must be greater than or equal to 0"),
						error("size", "must be between 1 and 100")));
		verifyNoInteractions(this.taskService);
	}

	@ParameterizedTest(name = "The one where GET /tasks rejects non-integer {0}")
	@ValueSource(strings = {"page", "size"})
	@DisplayName("The one where GET /tasks rejects non-integer pagination")
	void listTasks_rejectsNonIntegerParameter(String parameter) {
		assertThat(this.mvc.get().uri("/tasks").param(parameter, "abc")).hasStatus4xxClientError();
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where GET /tasks/{id} returns a 404 problem for a missing task")
	void getTask_returnsNotFoundProblemWhenMissing() {
		given(this.taskService.get(TASK_ID)).willThrow(new TaskNotFoundException(TASK_ID));

		assertThat(this.mvc.get().uri("/tasks/{id}", TASK_ID)).hasStatus(HttpStatus.NOT_FOUND)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:not-found", "Not Found", 404,
						"Task " + TASK_ID + " was not found.", "/tasks/" + TASK_ID));
	}

	@Test
	@DisplayName("The one where an unmatched path returns a 404 problem envelope")
	void unmatchedPath_returnsNotFoundProblem() {
		assertThat(this.mvc.get().uri("/healthz")).hasStatus(HttpStatus.NOT_FOUND)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:not-found", "Not Found", 404,
						"The requested resource was not found.", "/healthz"));
	}

	@Test
	@DisplayName("The one where a nested unmatched path returns a 404 problem with only the path as instance")
	void nestedUnmatchedPath_returnsNotFoundProblemWithoutQueryString() {
		assertThat(this.mvc.get().uri("/tasks/" + TASK_ID + "/sub").param("x", "1")).hasStatus(HttpStatus.NOT_FOUND)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:not-found", "Not Found", 404,
						"The requested resource was not found.", "/tasks/" + TASK_ID + "/sub"));
	}

	@Test
	@DisplayName("The one where PUT /tasks/{id} returns a 405 problem with an Allow header")
	void putTask_returnsMethodNotAllowedProblem() {
		MvcTestResult result = this.mvc.put().uri("/tasks/{id}", TASK_ID).exchange();

		assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
				.bodyJson().isStrictlyEqualTo(problem("urn:tasks-api:problem:method-not-allowed", "Method Not Allowed",
						405, "Method PUT is not supported for this resource.", "/tasks/" + TASK_ID));
		assertAllow(result, "GET", "PATCH", "DELETE");
	}

	@Test
	@DisplayName("The one where PUT /tasks returns a 405 problem with an Allow header")
	void putTasks_returnsMethodNotAllowedProblem() {
		MvcTestResult result = this.mvc.put().uri("/tasks").exchange();

		assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
				.bodyJson().isStrictlyEqualTo(problem("urn:tasks-api:problem:method-not-allowed", "Method Not Allowed",
						405, "Method PUT is not supported for this resource.", "/tasks"));
		assertAllow(result, "GET", "POST");
	}

	@Test
	@DisplayName("The one where POST /tasks rejects a non-JSON content type")
	void postTask_rejectsNonJsonContentType() {
		assertThat(this.mvc.post().uri("/tasks").contentType(MediaType.TEXT_PLAIN).content("{\"title\":\"Buy milk\"}"))
				.hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
				.bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:unsupported-media-type", "Unsupported Media Type",
						415, "Content type is not supported. Use application/json.", "/tasks"));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where POST /tasks rejects a missing content type")
	void postTask_rejectsMissingContentType() {
		assertThat(this.mvc.post().uri("/tasks").content("{\"title\":\"Buy milk\"}"))
				.hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
				.bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:unsupported-media-type", "Unsupported Media Type",
						415, "Content type is not supported. Use application/json.", "/tasks"));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where PATCH /tasks/{id} rejects a non-JSON content type")
	void patchTask_rejectsNonJsonContentType() {
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).contentType(MediaType.TEXT_PLAIN)
				.content("{\"completed\":true}")).hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:unsupported-media-type", "Unsupported Media Type",
						415, "Content type is not supported. Use application/json.", "/tasks/" + TASK_ID));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where PATCH /tasks/{id} rejects a missing content type")
	void patchTask_rejectsMissingContentType() {
		assertThat(this.mvc.patch().uri("/tasks/{id}", TASK_ID).content("{\"completed\":true}"))
				.hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
				.bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:unsupported-media-type", "Unsupported Media Type",
						415, "Content type is not supported. Use application/json.", "/tasks/" + TASK_ID));
		verifyNoInteractions(this.taskService);
	}

	@Test
	@DisplayName("The one where an unexpected failure returns a generic 500 problem without internals")
	void getTask_returnsGenericProblemOnUnexpectedFailure() {
		given(this.taskService.get(TASK_ID)).willThrow(new IllegalStateException("secret SQL SELECT * FROM tasks"));

		MvcTestResult result = this.mvc.get().uri("/tasks/{id}", TASK_ID).exchange();

		assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
				.hasContentType(MediaType.APPLICATION_PROBLEM_JSON).bodyJson()
				.isStrictlyEqualTo(problem("urn:tasks-api:problem:internal-error", "Internal Server Error", 500,
						"An unexpected error occurred.", "/tasks/" + TASK_ID));
		assertThat(result).bodyText().doesNotContain("secret", "IllegalStateException", "SQL", "SELECT");
	}

	private static void assertAllow(MvcTestResult result, String... methods) {
		String allow = result.getResponse().getHeader("Allow");
		assertThat(allow).as("Allow header").isNotNull();
		assertThat(allow.split(",\\s*")).containsExactlyInAnyOrder(methods);
	}

	private static String problem(String type, String title, int status, String detail, String instance) {
		return "{\"type\":\"" + type + "\",\"title\":\"" + title + "\",\"status\":" + status + ",\"detail\":\"" + detail
				+ "\",\"instance\":\"" + instance + "\"}";
	}

	private static String badRequestProblem(String instance, String... errorEntries) {
		return "{\"type\":\"urn:tasks-api:problem:bad-request\",\"title\":\"Bad Request\",\"status\":400,"
				+ "\"detail\":\"Request validation failed.\",\"instance\":\"" + instance + "\",\"errors\":["
				+ String.join(",", errorEntries) + "]}";
	}

	private static String error(String field, String message) {
		return "{\"field\":\"" + field + "\",\"message\":\"" + message + "\"}";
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

	private static Stream<Arguments> invalidValidatedPatchBodies() {
		String max = "a".repeat(256);
		return Stream.of(Arguments.of("{}", "$", "must contain at least one of title or completed"),
				Arguments.of("{\"title\":null}", "title", "must not be blank"),
				Arguments.of("{\"title\":\"   \"}", "title", "must not be blank"),
				Arguments.of("{\"title\":\"" + max + "\"}", "title", "must be at most 255 characters"),
				Arguments.of("{\"completed\":null}", "completed", "must be a boolean"));
	}

	private static Stream<String> invalidBindingPatchBodies() {
		return Stream.of("{\"completed\":\"true\"}", "{\"completed\":1}", "{\"completedAt\":\"2026-12-25T10:15:30Z\"}");
	}

}
