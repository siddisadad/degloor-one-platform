package in.degloorone.platform.common;
import java.util.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
@RestControllerAdvice
public class ApiErrors {
    public record ErrorBody(String code, String message, String traceId, Map<String,String> fieldErrors) {}
    public static ErrorBody body(String code,String message) { return new ErrorBody(code,message,UUID.randomUUID().toString(),Map.of()); }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorBody> status(ResponseStatusException e) { return ResponseEntity.status(e.getStatusCode()).body(body("HTTP_"+e.getStatusCode().value(),Optional.ofNullable(e.getReason()).orElse("Request failed"))); }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ErrorBody> validation(MethodArgumentNotValidException e) {
        Map<String,String> errors=new LinkedHashMap<>(); e.getBindingResult().getFieldErrors().forEach(f->errors.putIfAbsent(f.getField(),f.getDefaultMessage()));
        return ResponseEntity.badRequest().body(new ErrorBody("VALIDATION_FAILED","Check the submitted information",UUID.randomUUID().toString(),errors));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class,org.springframework.web.multipart.support.MissingServletRequestPartException.class})
    ResponseEntity<ErrorBody> malformed(Exception e){return ResponseEntity.badRequest().body(body("INVALID_REQUEST","Invalid request data"));}
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorBody> uploadTooLarge(Exception e){return ResponseEntity.status(413).body(body("UPLOAD_TOO_LARGE","Image exceeds upload size limit"));}
    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorBody> unexpected(Exception e){return ResponseEntity.internalServerError().body(body("INTERNAL_ERROR","Unable to complete the request"));}
}
