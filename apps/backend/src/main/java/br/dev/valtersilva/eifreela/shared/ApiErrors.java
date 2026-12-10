package br.dev.valtersilva.eifreela.shared;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.transaction.TransactionException;

@RestControllerAdvice
@Order(-1)
class ApiErrors {
    @ExceptionHandler(ApiException.class)
    ProblemDetail businessError(ApiException error) {
        return problem(error.status(), error.code(), error.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException error) {
        Map<String, String> fields = new TreeMap<>();
        error.getBindingResult().getFieldErrors().forEach(field ->
            fields.putIfAbsent(field.getField(), "Valor obrigatório ou inválido."));
        ProblemDetail response = problem(HttpStatus.BAD_REQUEST, "validation_error", "Verifique os campos enviados.");
        response.setProperty("fields", fields);
        return response;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail malformed() {
        return problem(HttpStatus.BAD_REQUEST, "invalid_request", "Formato de requisição inválido.");
    }

    @ExceptionHandler(org.springframework.dao.OptimisticLockingFailureException.class)
    ProblemDetail conflict() {
        return problem(HttpStatus.CONFLICT, "stale_revision", "Os dados mudaram. Recarregue antes de salvar.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail unavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "persistence_error", "Os dados estão indisponíveis no momento.");
    }

    @ExceptionHandler(ErrorResponseException.class)
    ProblemDetail frameworkError(ErrorResponseException error) {
        ProblemDetail response = ProblemDetail.forStatusAndDetail(error.getStatusCode(), "A requisição não pôde ser atendida.");
        response.setProperty("code", "request_error");
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail response = ProblemDetail.forStatusAndDetail(status, detail);
        response.setProperty("code", code);
        return response;
    }
}
