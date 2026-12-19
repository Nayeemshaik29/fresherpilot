package in.fresherpilot.common;

import java.util.stream.Collectors;

import jakarta.servlet.ServletException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/** RFC 9457 problem responses with a stable `code` the frontend can translate. No stack traces leak. */
@RestControllerAdvice
class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(BadRequestException.class)
	ProblemDetail badRequest(BadRequestException e) {
		return problem(HttpStatus.BAD_REQUEST, e.getCode(), e.getMessage());
	}

	@ExceptionHandler(NotFoundException.class)
	ProblemDetail notFound(NotFoundException e) {
		return problem(HttpStatus.NOT_FOUND, "not_found", e.getMessage());
	}

	@ExceptionHandler(TooManyRequestsException.class)
	ProblemDetail tooMany(TooManyRequestsException e) {
		return problem(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", e.getMessage());
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ProblemDetail tooLarge() {
		return problem(HttpStatus.PAYLOAD_TOO_LARGE, "file_too_large", "File is larger than 2 MB.");
	}

	@ExceptionHandler(MissingServletRequestPartException.class)
	ProblemDetail missingPart(MissingServletRequestPartException e) {
		return problem(HttpStatus.BAD_REQUEST, "missing_file", "Please choose a PDF file.");
	}

	@ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
	ProblemDetail unreadable() {
		return problem(HttpStatus.BAD_REQUEST, "bad_request", "The request body is missing or not valid JSON.");
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ProblemDetail invalid(MethodArgumentNotValidException e) {
		String msg = e.getBindingResult().getFieldErrors().stream()
			.map(f -> f.getField() + ": " + f.getDefaultMessage())
			.collect(Collectors.joining("; "));
		return problem(HttpStatus.BAD_REQUEST, "validation_failed", msg);
	}

	/** A path or query value of the wrong type (for example /api/jobs/abc, or a number too large for a long). */
	@ExceptionHandler(org.springframework.beans.TypeMismatchException.class)
	ProblemDetail wrongType() {
		return problem(HttpStatus.BAD_REQUEST, "bad_request", "That value is not valid.");
	}

	/** Spring's own HTTP errors (unknown route, wrong method, wrong media type, ResponseStatusException) keep their status. */
	@ExceptionHandler({ ErrorResponseException.class, ServletException.class })
	ProblemDetail framework(Exception e) {
		HttpStatus status = e instanceof ErrorResponse er ? HttpStatus.resolve(er.getStatusCode().value()) : null;
		if (status == null || status.is5xxServerError()) {
			return unexpected(e);
		}
		// Our own exceptions already carry a stable code and a message for people.
		if (e instanceof ErrorResponse er && er.getBody().getProperties() != null && er.getBody().getProperties().get("code") instanceof String code) {
			return problem(status, code, er.getBody().getDetail());
		}
		return switch (status) {
			case NOT_FOUND -> problem(status, "not_found", "Not found.");
			case METHOD_NOT_ALLOWED -> problem(status, "method_not_allowed", "This method is not allowed here.");
			case UNSUPPORTED_MEDIA_TYPE -> problem(status, "unsupported_media_type", "Unsupported content type.");
			default -> problem(status, "bad_request", "The request is not valid.");
		};
	}

	/**
	 * Postgres cannot store a NUL character (SQLState 22021, or 22P05 inside jsonb). Any text field can carry one, so this
	 * is answered once here instead of in every controller.
	 */
	@ExceptionHandler(org.springframework.dao.DataAccessException.class)
	ProblemDetail database(org.springframework.dao.DataAccessException e) {
		for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
			if (t instanceof java.sql.SQLException sql && ("22021".equals(sql.getSQLState()) || "22P05".equals(sql.getSQLState()))) {
				return problem(HttpStatus.BAD_REQUEST, "bad_text", "Text can't contain control characters. Please remove them and try again.");
			}
		}
		return unexpected(e);
	}

	@ExceptionHandler(Exception.class)
	ProblemDetail unexpected(Exception e) {
		log.error("Unhandled error", e);
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, "server_error", "Something went wrong. Please try again.");
	}

	private static ProblemDetail problem(HttpStatus status, String code, String detail) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
		pd.setProperty("code", code);
		return pd;
	}

}
