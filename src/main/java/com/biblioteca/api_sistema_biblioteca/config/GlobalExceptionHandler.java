package com.biblioteca.api_sistema_biblioteca.config;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // 1. Captura los errores de validación en DTOs (RequestBody)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        // Cambiado a Map<String, List<String>> para acumular múltiples errores por campo
        Map<String, List<String>> errors = new HashMap<>();

        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();

            errors.computeIfAbsent(fieldName, k -> new ArrayList<>()).add(errorMessage);
        });

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", "Validación Fallida");
        response.put("messages", errors);

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    // 2. Captura errores de lógica de negocio con un status HTTP explícito (404, 401, ...)
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatusException(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", status.value());
        response.put("error", status.getReasonPhrase());
        response.put("message", ex.getReason());

        return new ResponseEntity<>(response, ex.getStatusCode());
    }

    // Fallback para cualquier otro RuntimeException no mapeado (p. ej. NullPointerException).
    // Sin este handler, Spring redirige a /error y Spring Security responde 403 a usuarios anónimos.
    // Spring elige el handler más específico, así que ResponseStatusException e
    // IllegalArgumentException siguen usando sus propios handlers.
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntimeException(RuntimeException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
        response.put("error", "Error en el Servidor");
        response.put("message", ex.getMessage());

        return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    // Captura errores de validación manual (ValidationUtil lanza IllegalArgumentException).
    // Sin este handler, Spring redirige a /error y Spring Security responde 403.
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(IllegalArgumentException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        response.put("message", ex.getMessage());

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    // Captura parámetros con tipo inválido (p. ej. GET /api/books/abc cuando se espera un Long).
    // Sin este handler, el fallback de RuntimeException respondería 500.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        Class<?> requiredType = ex.getRequiredType();
        String typeName = requiredType != null ? requiredType.getSimpleName() : "el tipo esperado";

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        response.put("message", "El parámetro '" + ex.getName() + "' debe ser de tipo " + typeName);

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    // Captura cuerpos de petición ilegibles (JSON mal formado o con tipos incorrectos).
    // Sin este handler, el fallback de RuntimeException respondería 500.
    // No se expone ex.getMessage() porque puede incluir detalles internos del parser.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleMessageNotReadable(HttpMessageNotReadableException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        response.put("message", "El cuerpo de la petición no es válido o está mal formado");

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    // Captura errores de integridad de la base de datos. Spring usa esta excepción para varios casos,
    // así que se distingue por el SQLState de PostgreSQL:
    //   23505 (valor único duplicado: username, email, isbn) -> 409
    //   clase 22 (dato que la base no puede guardar, p. ej. un carácter NUL en un texto) -> 400
    //   cualquier otro (NOT NULL, clave foránea...) -> 500, es un error del servidor
    // No se expone ex.getMessage() porque incluye SQL y nombres de tablas/constraints.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        String sqlState = findSqlState(ex);

        HttpStatus status;
        String message;
        if (UNIQUE_VIOLATION.equals(sqlState)) {
            status = HttpStatus.CONFLICT;
            message = "El recurso entra en conflicto con datos existentes (valor duplicado)";
        } else if (sqlState != null && sqlState.startsWith(DATA_EXCEPTION_CLASS)) {
            status = HttpStatus.BAD_REQUEST;
            message = "Los datos enviados no son válidos";
        } else {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
            message = "No se pudieron guardar los datos";
        }

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", status.value());
        response.put("error", status.getReasonPhrase());
        response.put("message", message);

        return new ResponseEntity<>(response, status);
    }

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String DATA_EXCEPTION_CLASS = "22";

    // Recorre la cadena de causas hasta el SQLException del driver
    // (DataIntegrityViolationException -> excepción de Hibernate -> PSQLException).
    private static String findSqlState(Throwable ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlEx && sqlEx.getSQLState() != null) {
                return sqlEx.getSQLState();
            }
        }
        return null;
    }

    // Captura actualizaciones sobre datos que otra petición modificó mientras tanto (@Version).
    // Sin este handler, el fallback de RuntimeException respondería 500.
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> handleOptimisticLocking(OptimisticLockingFailureException ex) {
        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.CONFLICT.value());
        response.put("error", HttpStatus.CONFLICT.getReasonPhrase());
        response.put("message", "El recurso fue modificado por otra petición. Vuelve a cargarlo e inténtalo de nuevo");

        return new ResponseEntity<>(response, HttpStatus.CONFLICT);
    }

    // 3. Captura errores de validación en parámetros sueltos (GET RequestParams / PathVariables)
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, Object>> handleMethodValidationExceptions(HandlerMethodValidationException ex) {
        Map<String, List<String>> errors = new HashMap<>();
        AtomicInteger indexFallback = new AtomicInteger(0);

        ex.getValueResults().forEach(result -> {
            String parameterName = null;

            // Intento A: Intentar leer el nombre definido en la anotación @RequestParam o @PathVariable
            if (result.getMethodParameter().hasParameterAnnotation(RequestParam.class)) {
                RequestParam rp = result.getMethodParameter().getParameterAnnotation(RequestParam.class);
                if (rp != null && !rp.value().isEmpty()) parameterName = rp.value();
                else if (rp != null && !rp.name().isEmpty()) parameterName = rp.name();
            } else if (result.getMethodParameter().hasParameterAnnotation(PathVariable.class)) {
                PathVariable pv = result.getMethodParameter().getParameterAnnotation(PathVariable.class);
                if (pv != null && !pv.value().isEmpty()) parameterName = pv.value();
                else if (pv != null && !pv.name().isEmpty()) parameterName = pv.name();
            }

            // Intento B: Si no se personalizó la anotación, usar el nombre del parámetro del método
            if (parameterName == null) {
                parameterName = result.getMethodParameter().getParameterName();
            }
            if (parameterName == null) {
                parameterName = result.getMethodParameter().getParameter().getName();
            }

            // Fallback robusto sugerido por el Code Review: Si sigue siendo "arg0" o "arg1", agregar un índice único
            if (parameterName == null || parameterName.startsWith("arg")) {
                String typeName = result.getMethodParameter().getParameter().getType().getSimpleName().toLowerCase();
                parameterName = typeName + "[" + indexFallback.getAndIncrement() + "]";
            }

            String finalParameterName = parameterName;

            // Acumular todos los mensajes asociados a este parámetro específico sin sobreescribir
            result.getResolvableErrors().forEach(error -> {
                errors.computeIfAbsent(finalParameterName, k -> new ArrayList<>()).add(error.getDefaultMessage());
            });
        });

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now());
        response.put("status", HttpStatus.BAD_REQUEST.value());
        response.put("error", "Validación de Parámetros Fallida");
        response.put("messages", errors);

        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }
}