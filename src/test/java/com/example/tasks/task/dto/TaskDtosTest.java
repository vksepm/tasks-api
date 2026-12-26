package com.example.tasks.task.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.tasks.config.JacksonConfig;
import com.example.tasks.error.RequestValidationException;
import com.example.tasks.error.RequestValidationException.FieldViolation;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import org.springframework.context.annotation.Import;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

@JsonTest
@Import(JacksonConfig.class)
@DisplayName("The one where task DTOs guard the API boundary")
class TaskDtosTest {

	private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

	@Autowired
	private JsonMapper mapper;

	@Test
	@DisplayName("The one where an open task serializes with all three fields")
	void taskResponse_serializesOpenTaskWithNullCompletedAt() {
		TaskResponse response = new TaskResponse(UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6"), "Buy milk",
				null);

		String json = this.mapper.writeValueAsString(response);

		assertThat(json).isEqualTo(
				"{\"id\":\"3fa85f64-5717-4562-b3fc-2c963f66afa6\",\"title\":\"Buy milk\",\"completedAt\":null}");
	}

	@Test
	@DisplayName("The one where a completed task serializes its timestamp as UTC with Z")
	void taskResponse_serializesCompletedAtAsUtcInstant() {
		Instant completedAt = OffsetDateTime.parse("2026-12-25T12:15:30+02:00").toInstant();
		TaskResponse response = new TaskResponse(UUID.fromString("3fa85f64-5717-4562-b3fc-2c963f66afa6"), "Buy milk",
				completedAt);

		String json = this.mapper.writeValueAsString(response);

		assertThat(json).isEqualTo(
				"{\"id\":\"3fa85f64-5717-4562-b3fc-2c963f66afa6\",\"title\":\"Buy milk\",\"completedAt\":\"2026-12-25T10:15:30Z\"}");
	}

	@Test
	@DisplayName("The one where create trims surrounding whitespace before validation")
	void createTaskRequest_trimsSurroundingWhitespaceBeforeValidation() {
		CreateTaskRequest request = this.mapper.readValue("{\"title\":\"  Buy milk  \"}", CreateTaskRequest.class);

		assertThat(request.title()).isEqualTo("Buy milk");
		assertThat(VALIDATOR.validate(request)).isEmpty();
	}

	@Test
	@DisplayName("The one where create rejects a whitespace-only title")
	void createTaskRequest_rejectsWhitespaceOnlyTitleAfterTrimming() {
		CreateTaskRequest request = this.mapper.readValue("{\"title\":\"   \"}", CreateTaskRequest.class);

		assertThat(request.title()).isEmpty();
		Set<ConstraintViolation<CreateTaskRequest>> violations = VALIDATOR.validate(request);
		assertThat(violations).extracting((violation) -> violation.getPropertyPath().toString())
				.containsExactly("title");
		assertThat(violations).extracting(ConstraintViolation::getMessage).containsExactly("must not be blank");
	}

	@Test
	@DisplayName("The one where create rejects a missing title")
	void createTaskRequest_rejectsMissingTitle() {
		CreateTaskRequest request = this.mapper.readValue("{}", CreateTaskRequest.class);

		Set<ConstraintViolation<CreateTaskRequest>> violations = VALIDATOR.validate(request);
		assertThat(violations).extracting((violation) -> violation.getPropertyPath().toString())
				.containsExactly("title");
	}

	@Test
	@DisplayName("The one where create accepts exactly 255 characters after trimming")
	void createTaskRequest_accepts255CharactersAfterTrimming() {
		String title = "a".repeat(255);
		CreateTaskRequest request = this.mapper.readValue("{\"title\":\"  " + title + "  \"}", CreateTaskRequest.class);

		assertThat(request.title()).isEqualTo(title);
		assertThat(request.title()).hasSize(255);
		assertThat(VALIDATOR.validate(request)).isEmpty();
	}

	@Test
	@DisplayName("The one where create rejects 256 characters after trimming")
	void createTaskRequest_rejectsTitleLongerThan255CharactersAfterTrimming() {
		CreateTaskRequest request = this.mapper.readValue("{\"title\":\"  " + "a".repeat(256) + "  \"}",
				CreateTaskRequest.class);

		assertThat(request.title()).hasSize(256);
		assertThat(VALIDATOR.validate(request)).extracting(ConstraintViolation::getMessage)
				.containsExactly("must be at most 255 characters");
	}

	@ParameterizedTest(name = "The one where create rejects unknown field {0}")
	@MethodSource("unknownCreateFields")
	@DisplayName("The one where create rejects unknown JSON fields")
	void createTaskRequest_rejectsUnknownFields(String field, String jsonValue) {
		String json = "{\"title\":\"Buy milk\",\"" + field + "\":" + jsonValue + "}";

		assertThatThrownBy(() -> this.mapper.readValue(json, CreateTaskRequest.class))
				.isInstanceOf(UnrecognizedPropertyException.class)
				.satisfies((exception) -> assertThat(((UnrecognizedPropertyException) exception).getPropertyName())
						.isEqualTo(field));
	}

	@ParameterizedTest(name = "The one where create rejects non-string title {0}")
	@CsvSource({"123", "true", "[]", "{}"})
	@DisplayName("The one where create rejects a non-string title")
	void createTaskRequest_rejectsNonStringTitle(String titleJson) {
		assertBindingFailsAt("{\"title\":" + titleJson + "}", CreateTaskRequest.class, "title");
	}

	@Test
	@DisplayName("The one where an empty patch is reported as a whole-body error")
	void patchTaskRequest_emptyBodyIsAWholeBodyError() {
		PatchTaskRequest request = this.mapper.readValue("{}", PatchTaskRequest.class);

		assertThat(request.hasTitle()).isFalse();
		assertThat(request.hasCompleted()).isFalse();
		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("$"));
	}

	@Test
	@DisplayName("The one where an explicit null patch title is present and rejected")
	void patchTaskRequest_explicitNullTitleIsPresentAndRejected() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":null}", PatchTaskRequest.class);

		assertThat(request.hasTitle()).isTrue();
		assertThat(request.getTitle()).isNull();
		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("title"));
	}

	@Test
	@DisplayName("The one where an explicit null patch completed is present and rejected")
	void patchTaskRequest_explicitNullCompletedIsPresentAndRejected() {
		PatchTaskRequest request = this.mapper.readValue("{\"completed\":null}", PatchTaskRequest.class);

		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isNull();
		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("completed"));
	}

	@Test
	@DisplayName("The one where a title-only patch is trimmed and valid")
	void patchTaskRequest_acceptsTrimmedTitleOnly() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"  Buy oat milk  \"}", PatchTaskRequest.class);

		assertThat(request.hasTitle()).isTrue();
		assertThat(request.getTitle()).isEqualTo("Buy oat milk");
		assertThat(request.hasCompleted()).isFalse();
		assertThatCode(request::validate).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("The one where a completed-only patch is valid")
	void patchTaskRequest_acceptsCompletedOnly() {
		PatchTaskRequest request = this.mapper.readValue("{\"completed\":true}", PatchTaskRequest.class);

		assertThat(request.hasTitle()).isFalse();
		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isTrue();
		assertThatCode(request::validate).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("The one where a patch with title and completed is valid")
	void patchTaskRequest_acceptsTitleAndCompletedTogether() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"  Buy oat milk  \",\"completed\":true}",
				PatchTaskRequest.class);

		assertThat(request.hasTitle()).isTrue();
		assertThat(request.getTitle()).isEqualTo("Buy oat milk");
		assertThat(request.hasCompleted()).isTrue();
		assertThat(request.getCompleted()).isTrue();
		assertThatCode(request::validate).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("The one where a whitespace-only patch title is rejected")
	void patchTaskRequest_rejectsWhitespaceOnlyTitle() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"   \"}", PatchTaskRequest.class);

		assertThat(request.getTitle()).isEmpty();
		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("title"));
	}

	@Test
	@DisplayName("The one where a patch title of 255 characters is accepted")
	void patchTaskRequest_accepts255CharacterTitleAfterTrimming() {
		String title = "a".repeat(255);
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"  " + title + "  \"}", PatchTaskRequest.class);

		assertThat(request.getTitle()).isEqualTo(title);
		assertThatCode(request::validate).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("The one where a patch title longer than 255 characters is rejected")
	void patchTaskRequest_rejectsTitleLongerThan255CharactersAfterTrimming() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"  " + "a".repeat(256) + "  \"}",
				PatchTaskRequest.class);

		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("title"));
	}

	@Test
	@DisplayName("The one where a patch reports every invalid field at once")
	void patchTaskRequest_collectsAllFieldErrors() {
		PatchTaskRequest request = this.mapper.readValue("{\"title\":\"   \",\"completed\":null}",
				PatchTaskRequest.class);

		assertThatThrownBy(request::validate).isInstanceOf(RequestValidationException.class)
				.satisfies((exception) -> assertThat(((RequestValidationException) exception).getErrors())
						.extracting(FieldViolation::field).containsExactly("title", "completed"));
	}

	@ParameterizedTest(name = "The one where a patch rejects non-boolean completed value {0}")
	@CsvSource({"'\"true\"'", "1", "1.5"})
	@DisplayName("The one where a patch rejects a non-boolean completed value")
	void patchTaskRequest_rejectsNonBooleanCompleted(String completedJson) {
		assertBindingFailsAt("{\"completed\":" + completedJson + "}", PatchTaskRequest.class, "completed");
	}

	@ParameterizedTest(name = "The one where a patch rejects non-string title {0}")
	@CsvSource({"123", "true", "[]", "{}"})
	@DisplayName("The one where a patch rejects a non-string title")
	void patchTaskRequest_rejectsNonStringTitle(String titleJson) {
		assertBindingFailsAt("{\"title\":" + titleJson + "}", PatchTaskRequest.class, "title");
	}

	@ParameterizedTest(name = "The one where a patch rejects unknown field {0}")
	@MethodSource("unknownPatchFields")
	@DisplayName("The one where a patch rejects unknown JSON fields")
	void patchTaskRequest_rejectsUnknownFields(String field, String jsonValue) {
		String json = "{\"title\":\"Buy milk\",\"" + field + "\":" + jsonValue + "}";

		assertThatThrownBy(() -> this.mapper.readValue(json, PatchTaskRequest.class))
				.isInstanceOf(UnrecognizedPropertyException.class)
				.satisfies((exception) -> assertThat(((UnrecognizedPropertyException) exception).getPropertyName())
						.isEqualTo(field));
	}

	private void assertBindingFailsAt(String json, Class<?> type, String propertyName) {
		assertThatThrownBy(() -> this.mapper.readValue(json, type)).isInstanceOf(JacksonException.class)
				.satisfies((exception) -> assertThat(((JacksonException) exception).getPath())
						.extracting(JacksonException.Reference::getPropertyName).containsExactly(propertyName));
	}

	private static Stream<Arguments> unknownCreateFields() {
		return Stream.of(Arguments.of("id", "\"3fa85f64-5717-4562-b3fc-2c963f66afa6\""),
				Arguments.of("completed", "true"), Arguments.of("completedAt", "\"2026-12-25T10:15:30Z\""));
	}

	private static Stream<Arguments> unknownPatchFields() {
		return Stream.of(Arguments.of("completedAt", "\"2026-12-25T10:15:30Z\""),
				Arguments.of("id", "\"3fa85f64-5717-4562-b3fc-2c963f66afa6\""));
	}

}
