package com.example.tasks.error;

import com.example.tasks.error.RequestValidationException.FieldViolation;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

// RFC 9457 ProblemDetail envelope and ResponseEntityExceptionHandler extension points verified against:
// https://docs.spring.io/spring-framework/reference/7.0/web/webmvc/mvc-ann-rest-exceptions.html
// https://docs.spring.io/spring-boot/4.0/reference/web/servlet.html#web.servlet.spring-mvc.error-handling
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(TaskNotFoundException.class)
	public ResponseEntity<Object> handleTaskNotFound(TaskNotFoundException ex, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
				"Task " + ex.getTaskId() + " was not found.");
		return handleExceptionInternal(ex, body, new HttpHeaders(), HttpStatus.NOT_FOUND, request);
	}

	@ExceptionHandler(RequestValidationException.class)
	public ResponseEntity<Object> handleRequestValidation(RequestValidationException ex, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
		body.setProperty("errors", ex.getErrors());
		return handleExceptionInternal(ex, body, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.METHOD_NOT_ALLOWED,
				"Method " + ex.getMethod() + " is not supported for this resource.");
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
				"Content type is not supported. Use application/json.");
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		return notFound(ex, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleNoHandlerFoundException(NoHandlerFoundException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		return notFound(ex, headers, status, request);
	}

	@Override
	protected ResponseEntity<Object> handleErrorResponseException(ErrorResponseException ex, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(status, defaultDetail(status));
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
				"An unexpected error occurred.");
		return handleExceptionInternal(ex, body, new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR, request);
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		if (statusCode.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
			this.logger.error("Unexpected error while handling request", ex);
		}
		return super.handleExceptionInternal(ex, toEnvelope(body, statusCode, request), headers, statusCode, request);
	}

	private ResponseEntity<Object> notFound(Exception ex, HttpHeaders headers, HttpStatusCode status,
			WebRequest request) {
		ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
				"The requested resource was not found.");
		return handleExceptionInternal(ex, body, headers, status, request);
	}

	private static ProblemDetail toEnvelope(Object body, HttpStatusCode statusCode, WebRequest request) {
		ProblemDetail envelope = ProblemDetail.forStatus(statusCode);
		applyProblemType(envelope, statusCode);
		envelope.setDetail(resolveDetail(body, statusCode));
		envelope.setInstance(instance(request));
		if (statusCode.value() == HttpStatus.BAD_REQUEST.value()) {
			envelope.setProperty("errors", resolveErrors(body));
		}
		return envelope;
	}

	private static void applyProblemType(ProblemDetail problem, HttpStatusCode statusCode) {
		switch (statusCode.value()) {
			case 400 -> {
				problem.setType(URI.create("urn:tasks-api:problem:bad-request"));
				problem.setTitle("Bad Request");
			}
			case 404 -> {
				problem.setType(URI.create("urn:tasks-api:problem:not-found"));
				problem.setTitle("Not Found");
			}
			case 405 -> {
				problem.setType(URI.create("urn:tasks-api:problem:method-not-allowed"));
				problem.setTitle("Method Not Allowed");
			}
			case 415 -> {
				problem.setType(URI.create("urn:tasks-api:problem:unsupported-media-type"));
				problem.setTitle("Unsupported Media Type");
			}
			case 500 -> {
				problem.setType(URI.create("urn:tasks-api:problem:internal-error"));
				problem.setTitle("Internal Server Error");
			}
			default -> {
				// Statuses outside the V1 contract keep the RFC 9457 default problem type and
				// title.
			}
		}
	}

	private static String resolveDetail(Object body, HttpStatusCode statusCode) {
		if (statusCode.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
			return "An unexpected error occurred.";
		}
		if (body instanceof ProblemDetail problem && problem.getDetail() != null) {
			return problem.getDetail();
		}
		return defaultDetail(statusCode);
	}

	private static String defaultDetail(HttpStatusCode statusCode) {
		return switch (statusCode.value()) {
			case 400 -> "Request validation failed.";
			case 404 -> "The requested resource was not found.";
			case 405 -> "Method is not supported for this resource.";
			case 415 -> "Content type is not supported. Use application/json.";
			case 500 -> "An unexpected error occurred.";
			default -> "Request failed.";
		};
	}

	private static List<FieldViolation> resolveErrors(Object body) {
		if (body instanceof ProblemDetail problem) {
			Map<String, Object> properties = problem.getProperties();
			if (properties != null) {
				Object errors = properties.get("errors");
				if (errors instanceof List<?> list && list.stream().allMatch(FieldViolation.class::isInstance)) {
					return list.stream().map(FieldViolation.class::cast).toList();
				}
			}
		}
		return List.of(new FieldViolation("$", "invalid request"));
	}

	private static URI instance(WebRequest request) {
		if (request instanceof ServletWebRequest servletWebRequest) {
			return URI.create(servletWebRequest.getRequest().getRequestURI());
		}
		return URI.create("/");
	}

}
