package com.example.tasks.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.tasks.error.RequestValidationException.FieldViolation;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.NoHandlerFoundException;

@DisplayName("The one where MVC fallback exceptions use the single problem envelope")
class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	@Test
	@DisplayName("The one where a missing request parameter maps to a 400 problem")
	void missingServletRequestParameter_mapsTo400() {
		ResponseEntity<Object> response = this.handler.handleMissingServletRequestParameter(
				new MissingServletRequestParameterException("page", "int"), new HttpHeaders(), HttpStatus.BAD_REQUEST,
				webRequest());

		ProblemDetail body = problemDetail(response);
		assertEnvelope(body, 400, "urn:tasks-api:problem:bad-request", "Bad Request", "Request validation failed.");
		assertThat(body.getInstance()).isEqualTo(URI.create("/tasks"));
		assertThat(errors(body)).containsExactly(new FieldViolation("page", "is required"));
	}

	@Test
	@DisplayName("The one where NoHandlerFoundException maps to a 404 problem")
	void noHandlerFound_mapsTo404() {
		ResponseEntity<Object> response = this.handler.handleNoHandlerFoundException(
				new NoHandlerFoundException("GET", "/missing", new HttpHeaders()), new HttpHeaders(),
				HttpStatus.NOT_FOUND, webRequest());

		ProblemDetail body = problemDetail(response);
		assertEnvelope(body, 404, "urn:tasks-api:problem:not-found", "Not Found",
				"The requested resource was not found.");
		assertThat(body.getInstance()).isEqualTo(URI.create("/tasks"));
		assertThat(body.getProperties()).isNull();
	}

	@Test
	@DisplayName("The one where an ErrorResponseException maps to the envelope with a whole-body error")
	void errorResponseException_mapsToEnvelope() {
		ResponseEntity<Object> response = this.handler.handleErrorResponseException(
				new ErrorResponseException(HttpStatus.BAD_REQUEST), new HttpHeaders(), HttpStatus.BAD_REQUEST,
				webRequest());

		ProblemDetail body = problemDetail(response);
		assertEnvelope(body, 400, "urn:tasks-api:problem:bad-request", "Bad Request", "Request validation failed.");
		assertThat(errors(body)).containsExactly(new FieldViolation("$", "invalid request"));
	}

	@Test
	@DisplayName("The one where a 500 ErrorResponseException uses the fixed generic detail")
	void errorResponseException_serverErrorUsesFixedDetail() {
		ResponseEntity<Object> response = this.handler.handleErrorResponseException(
				new ErrorResponseException(HttpStatus.INTERNAL_SERVER_ERROR), new HttpHeaders(),
				HttpStatus.INTERNAL_SERVER_ERROR, webRequest());

		ProblemDetail body = problemDetail(response);
		assertEnvelope(body, 500, "urn:tasks-api:problem:internal-error", "Internal Server Error",
				"An unexpected error occurred.");
		assertThat(body.getInstance()).isEqualTo(URI.create("/tasks"));
		assertThat(body.getProperties()).isNull();
	}

	private static void assertEnvelope(ProblemDetail body, int status, String type, String title, String detail) {
		assertThat(body.getStatus()).isEqualTo(status);
		assertThat(body.getType()).isEqualTo(URI.create(type));
		assertThat(body.getTitle()).isEqualTo(title);
		assertThat(body.getDetail()).isEqualTo(detail);
	}

	private static ProblemDetail problemDetail(ResponseEntity<Object> response) {
		assertThat(response.getBody()).isInstanceOf(ProblemDetail.class);
		return (ProblemDetail) response.getBody();
	}

	private static List<FieldViolation> errors(ProblemDetail body) {
		assertThat(body.getProperties()).isNotNull();
		Object errors = body.getProperties().get("errors");
		assertThat(errors).isInstanceOf(List.class);
		return ((List<?>) errors).stream().map(FieldViolation.class::cast).toList();
	}

	private static ServletWebRequest webRequest() {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/tasks");
		request.setQueryString("x=1");
		return new ServletWebRequest(request);
	}

}
