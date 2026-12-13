package drivehub;

import java.util.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.HttpRequestMethodNotSupportedException;

@RestControllerAdvice
class Errors {
    static class Failure extends RuntimeException {
        final int status;
        final Object detail;
        Failure(int status, Object detail) {
            this.status = status;
            this.detail = detail;
        }
    }

    static Map<String,Object> issue(String source, String field, String type, String message, Object input) {
        Map<String,Object> item = new LinkedHashMap<>();
        item.put("loc", field.isEmpty() ? List.of(source) : List.of(source, field));
        item.put("type", type);
        item.put("msg", message);
        item.put("input", input);
        return item;
    }

    @ExceptionHandler(Failure.class)
    ResponseEntity<?> handle(Failure e) {
        var response = ResponseEntity.status(e.status);
        if (e.status == 401 && !"Invalid credentials".equals(e.detail))
            response.header("WWW-Authenticate", "Bearer");
        return response.body(Map.of("detail", e.detail));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid(MethodArgumentNotValidException ex) {
        return handle(new Failure(422, ex.getFieldErrors().stream().map(error -> {
            String field = error.getField().replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
            boolean missing = error.getRejectedValue() == null;
            return issue("body", field, missing ? "missing" : "value_error",
                    missing ? "Field required" : error.getDefaultMessage(), error.getRejectedValue());
        }).toList()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<?> malformed(HttpMessageNotReadableException ex) {
        var cause = ex.getCause();
        if (cause instanceof com.fasterxml.jackson.databind.JsonMappingException mapping && !mapping.getPath().isEmpty()) {
            String field = mapping.getPath().getFirst().getFieldName();
            return handle(new Failure(422,List.of(issue("body",field == null ? "" : field,
                    "value_error","Invalid value",null))));
        }
        return handle(new Failure(422,List.of(issue("body","",cause == null ? "missing" : "json_invalid",
                cause == null ? "Field required" : "JSON decode error",null))));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<?> mismatch(MethodArgumentTypeMismatchException ex) {
        boolean number = ex.getRequiredType() == java.math.BigDecimal.class;
        return handle(new Failure(422,List.of(issue(ex.getName().equals("vehicle_id") ? "path" : "query",
                ex.getName(), number ? "float_parsing" : "int_parsing",
                number ? "Input should be a valid number, unable to parse string as a number" :
                         "Input should be a valid integer, unable to parse string as an integer", ex.getValue()))));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<?> missing() { return handle(new Failure(404,"Not Found")); }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<?> method() { return handle(new Failure(405,"Method Not Allowed")); }
}
