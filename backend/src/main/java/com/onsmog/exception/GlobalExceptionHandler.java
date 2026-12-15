package com.onsmog.exception;

import com.onsmog.dto.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Normalizes MVC and backend errors without exposing exception details. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) {
            logger.error("MVC request failed", ex);
        }
        String message = switch (ex) {
            case MethodArgumentNotValidException ignored -> "Request validation failed";
            case HandlerMethodValidationException validation when !validation.isForReturnValue() ->
                    "Request validation failed";
            case HttpMessageNotReadableException ignored -> "Invalid request body";
            case MethodArgumentTypeMismatchException ignored -> "Invalid query parameter";
            case HttpRequestMethodNotSupportedException ignored -> "Method not allowed";
            case HttpMediaTypeNotSupportedException ignored -> "Unsupported media type";
            case HttpMediaTypeNotAcceptableException ignored -> "Requested response type is not available";
            default -> status.is5xxServerError() ? "Internal server error" : "Invalid request";
        };
        HttpHeaders responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_JSON);
        return super.handleExceptionInternal(ex, error(status, message), responseHeaders, status, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ErrorResponse> handleConstraintViolation() {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(error(HttpStatus.BAD_REQUEST, "Request validation failed"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> handleFailure(Exception ex) {
        logger.error("Backend request failed", ex);
        String message = switch (ex) {
            case PredictionException ignored -> "Prediction failed";
            case SimulationException ignored -> "Simulation failed";
            default -> "Internal server error";
        };
        return ResponseEntity.internalServerError().contentType(MediaType.APPLICATION_JSON)
                .body(error(HttpStatus.INTERNAL_SERVER_ERROR, message));
    }

    private ErrorResponse error(HttpStatusCode status, String message) {
        return new ErrorResponse(Instant.now(), status.value(), message);
    }
}
