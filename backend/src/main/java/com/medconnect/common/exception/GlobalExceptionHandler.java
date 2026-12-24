package com.medconnect.common.exception;

import com.medconnect.common.dto.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Object> business(BusinessException e) {
        return respond(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> accessDenied(AccessDeniedException e) {
        return respond(ErrorCode.FORBIDDEN, "You do not have permission to do this");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> staleWrite(OptimisticLockingFailureException e) {
        return respond(ErrorCode.CONFLICT, "The record was changed by someone else; reload and try again");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> integrity(DataIntegrityViolationException e) {
        // the driver message can contain row values, so only the exception type is logged
        log.warn("Data integrity violation: {}", e.getMostSpecificCause().getClass().getSimpleName());
        return respond(ErrorCode.CONFLICT, "The request conflicts with existing data");
    }

    @ExceptionHandler(PropertyReferenceException.class)
    ResponseEntity<Object> badSort(PropertyReferenceException e) {
        return respond(ErrorCode.BAD_REQUEST, "Unknown sort property");
    }

    /** Usually a page number too large for the database; logged in full because it can also be our own mistake. */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    ResponseEntity<Object> badQuery(InvalidDataAccessApiUsageException e) {
        log.warn("Query refused", e);
        return respond(ErrorCode.BAD_REQUEST, "Invalid request");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> unexpected(Exception e) {
        log.error("Unhandled exception", e);
        return respond(ErrorCode.INTERNAL_ERROR, "Something went wrong");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " " + f.getDefaultMessage()).sorted().collect(Collectors.joining("; "));
        return respond(ErrorCode.VALIDATION_FAILED, message.isEmpty() ? "Invalid request" : message);
    }

    /** All of Spring MVC's own 4xx errors (unreadable body, wrong method, missing parameter ...). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        if (status.is5xxServerError()) log.error("Request failed", e);
        String code = status.value() == 404 ? ErrorCode.NOT_FOUND.name()
                : status.is5xxServerError() ? ErrorCode.INTERNAL_ERROR.name() : ErrorCode.BAD_REQUEST.name();
        String message = switch (status.value()) {
            case 404 -> "Not found";
            case 405 -> "Method not allowed";
            case 413 -> "Upload is too large";
            case 415 -> "Unsupported content type";
            default -> status.is5xxServerError() ? "Something went wrong" : "Invalid request";
        };
        return ResponseEntity.status(status).headers(headers).body(ApiResponse.error(code, message));
    }

    private static ResponseEntity<Object> respond(ErrorCode code, String message) {
        return ResponseEntity.status(code.status).body(ApiResponse.error(code.name(), message));
    }
}
