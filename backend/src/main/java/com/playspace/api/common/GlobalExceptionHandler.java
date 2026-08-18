package com.playspace.api.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ApiError> notFound(NotFoundException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.NOT_FOUND,
                "Recurso não encontrado",
                List.of(messageOr(ex, "O recurso solicitado não existe.")),
                ex,
                request
        );
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ApiError> missingResource(NoSuchElementException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.NOT_FOUND,
                "Recurso não encontrado",
                List.of("O recurso solicitado não existe."),
                ex,
                request
        );
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    ResponseEntity<ApiError> routeNotFound(Exception ex, HttpServletRequest request) {
        return respond(
                HttpStatus.NOT_FOUND,
                "Rota não encontrada",
                List.of("O endereço solicitado não existe."),
                ex,
                request
        );
    }

    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<ApiError> unauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.UNAUTHORIZED,
                "Não autenticado",
                List.of(messageOr(ex, "É necessário autenticar-se para continuar.")),
                ex,
                request
        );
    }

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiError> business(BusinessException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Regra de negócio",
                List.of(messageOr(ex, "A operação não atende às regras do sistema.")),
                ex,
                request
        );
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ApiError> conflict(ConflictException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.CONFLICT,
                "Conflito",
                List.of(messageOr(ex, "A operação conflita com o estado atual do recurso.")),
                ex,
                request
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden(AccessDeniedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.FORBIDDEN,
                "Acesso negado",
                List.of("Você não tem permissão para esta ação."),
                ex,
                request
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        return validationResponse(ex, ex.getBindingResult().getAllErrors(), request);
    }

    @ExceptionHandler(BindException.class)
    ResponseEntity<ApiError> binding(BindException ex, HttpServletRequest request) {
        return validationResponse(ex, ex.getBindingResult().getAllErrors(), request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<ApiError> methodValidation(HandlerMethodValidationException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Validação",
                List.of("Um ou mais parâmetros possuem valores inválidos."),
                ex,
                request
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ApiError> constraint(ConstraintViolationException ex, HttpServletRequest request) {
        var details = ex.getConstraintViolations().stream()
                .map(violation -> violation.getPropertyPath() + ": " + localizedMessage(
                        violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName(),
                        violation.getMessage()
                ))
                .toList();
        return respond(HttpStatus.BAD_REQUEST, "Validação", details, ex, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> invalidParameter(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Parâmetro inválido",
                List.of("O parâmetro '" + ex.getName() + "' possui um valor inválido."),
                ex,
                request
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ApiError> missingParameter(MissingServletRequestParameterException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Parâmetro obrigatório",
                List.of("O parâmetro '" + ex.getParameterName() + "' não foi informado."),
                ex,
                request
        );
    }

    @ExceptionHandler(ServletRequestBindingException.class)
    ResponseEntity<ApiError> requestBinding(ServletRequestBindingException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Requisição inválida",
                List.of("Não foi possível interpretar os dados enviados na requisição."),
                ex,
                request
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformedPayload(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                "Requisição inválida",
                List.of("O corpo da requisição está ausente ou malformado."),
                ex,
                request
        );
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiError> unsupportedMethod(HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.METHOD_NOT_ALLOWED,
                "Método não permitido",
                List.of("O método " + ex.getMethod() + " não é permitido para este recurso."),
                ex,
                request
        );
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<ApiError> unsupportedMediaType(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Formato não suportado",
                List.of("Envie os dados em um formato aceito por este recurso."),
                ex,
                request
        );
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    ResponseEntity<ApiError> unacceptableMediaType(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.NOT_ACCEPTABLE,
                "Formato de resposta indisponível",
                List.of("Este recurso não produz uma resposta no formato solicitado."),
                ex,
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> dataConflict(DataIntegrityViolationException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.CONFLICT,
                "Conflito de dados",
                List.of("A operação conflita com um registro existente."),
                ex,
                request
        );
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> fallback(Exception ex, HttpServletRequest request) {
        return respond(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno",
                List.of("Ocorreu uma falha inesperada. Tente novamente."),
                ex,
                request
        );
    }

    private ResponseEntity<ApiError> validationResponse(
            Exception ex,
            List<ObjectError> errors,
            HttpServletRequest request
    ) {
        var details = errors.stream().map(GlobalExceptionHandler::validationDetail).toList();
        if (details.isEmpty()) {
            details = List.of("Um ou mais campos possuem valores inválidos.");
        }
        return respond(HttpStatus.BAD_REQUEST, "Validação", details, ex, request);
    }

    private ResponseEntity<ApiError> respond(
            HttpStatus status,
            String error,
            List<String> details,
            Exception exception,
            HttpServletRequest request
    ) {
        var body = ApiError.of(status.value(), error, details);
        var method = request == null ? "-" : request.getMethod();
        var path = request == null ? "-" : request.getRequestURI();

        if (status.is5xxServerError()) {
            log.error(
                    "Falha interna: correlationId={}, method={}, path={}, status={}",
                    body.correlationId(), method, path, status.value(), exception
            );
        } else if (exception instanceof DataIntegrityViolationException) {
            log.warn(
                    "Conflito de persistência: correlationId={}, method={}, path={}, status={}",
                    body.correlationId(), method, path, status.value(), exception
            );
        } else {
            log.debug(
                    "Requisição rejeitada: correlationId={}, method={}, path={}, status={}, exception={}",
                    body.correlationId(), method, path, status.value(), exception.getClass().getSimpleName()
            );
        }

        return ResponseEntity.status(status).body(body);
    }

    private static String validationDetail(ObjectError error) {
        var message = localizedMessage(error.getCode(), error.getDefaultMessage());
        return error instanceof FieldError fieldError
                ? fieldError.getField() + ": " + message
                : message;
    }

    private static String localizedMessage(String code, String originalMessage) {
        if (!isDefaultEnglishMessage(originalMessage)) {
            return originalMessage;
        }
        return switch (code == null ? "" : code) {
            case "NotNull", "NotBlank", "NotEmpty" -> "é obrigatório.";
            case "Email" -> "deve ser um e-mail válido.";
            case "Positive" -> "deve ser maior que zero.";
            case "PositiveOrZero" -> "deve ser maior ou igual a zero.";
            case "Negative" -> "deve ser menor que zero.";
            case "NegativeOrZero" -> "deve ser menor ou igual a zero.";
            case "Min", "DecimalMin" -> "deve respeitar o valor mínimo permitido.";
            case "Max", "DecimalMax" -> "deve respeitar o valor máximo permitido.";
            case "Size" -> "possui tamanho fora do limite permitido.";
            case "Digits" -> "deve respeitar o formato numérico permitido.";
            case "Pattern" -> "possui formato inválido.";
            case "Future" -> "deve ser uma data futura.";
            case "FutureOrPresent" -> "deve ser uma data atual ou futura.";
            case "Past" -> "deve ser uma data passada.";
            case "PastOrPresent" -> "deve ser uma data passada ou atual.";
            case "AssertTrue", "AssertFalse" -> "possui um valor inválido.";
            default -> "possui um valor inválido.";
        };
    }

    private static boolean isDefaultEnglishMessage(String message) {
        if (message == null || message.isBlank()) {
            return true;
        }
        var normalized = message.toLowerCase(Locale.ROOT);
        return Stream.of("must ", "size ", "numeric value ", "not a well-formed ")
                .anyMatch(normalized::startsWith);
    }

    private static String messageOr(Exception exception, String fallback) {
        return exception.getMessage() == null || exception.getMessage().isBlank()
                ? fallback
                : exception.getMessage();
    }
}
