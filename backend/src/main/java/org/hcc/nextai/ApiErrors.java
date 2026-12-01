package org.hcc.nextai;

import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
class ApiErrors {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> status(ResponseStatusException error) {
        var detail=ProblemDetail.forStatusAndDetail(error.getStatusCode(),error.getReason()==null ? "request_failed" : error.getReason());
        return ResponseEntity.status(error.getStatusCode()).cacheControl(CacheControl.noStore()).body(detail);
    }
    @ExceptionHandler({MethodArgumentNotValidException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    ResponseEntity<ProblemDetail> invalid(Exception ignored) {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"invalid_request"));
    }
}
