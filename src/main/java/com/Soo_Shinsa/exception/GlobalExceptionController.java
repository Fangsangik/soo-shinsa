package com.Soo_Shinsa.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionController {

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> duplicatedException(DuplicatedException e) {
        return new ResponseEntity<>(new ExceptionResponseDto(e.getErrorCode()), e.getErrorCode().getHttpStatus());
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> internalServerException(InternalServerException e) {
        return new ResponseEntity<>(new ExceptionResponseDto(e.getErrorCode()), e.getErrorCode().getHttpStatus());
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> invalidInputException(InvalidInputException e) {
        return new ResponseEntity<>(new ExceptionResponseDto(e.getErrorCode()), e.getErrorCode().getHttpStatus());
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> notFoundException(NotFoundException e) {
        return new ResponseEntity<>(new ExceptionResponseDto(e.getErrorCode()), e.getErrorCode().getHttpStatus());
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> noAuthorizedException(NoAuthorizedException e) {
        return new ResponseEntity<>(new ExceptionResponseDto(e.getErrorCode()), e.getErrorCode().getHttpStatus());
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> validationException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getDefaultMessage())
                .findFirst().orElse("잘못된 요청입니다.");
        return ResponseEntity.badRequest().body(new ExceptionResponseDto(HttpStatus.BAD_REQUEST, message));
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> authenticationException(AuthenticationException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ExceptionResponseDto(ErrorCode.NO_TOKEN));
    }

    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> accessDeniedException(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ExceptionResponseDto(ErrorCode.NO_AUTHORITY));
    }

    /** 깨진 JSON · enum 오타 등 본문 파싱 실패 → 500 이 아니라 400 */
    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> notReadableException(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new ExceptionResponseDto(HttpStatus.BAD_REQUEST, "요청 본문 형식이 올바르지 않습니다."));
    }

    /** /orders/abc 처럼 경로·쿼리 값 타입이 맞지 않을 때 */
    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> typeMismatchException(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(new ExceptionResponseDto(HttpStatus.BAD_REQUEST, "'" + e.getName() + "' 값의 형식이 올바르지 않습니다."));
    }

    /** 나머지 예외도 같은 {httpStatus, code, message} 형태로. 404/405 같은 프레임워크 예외는 원래 상태 코드를 유지한다. */
    @ExceptionHandler
    public ResponseEntity<ExceptionResponseDto> unexpectedException(Exception e) {
        if (e instanceof ErrorResponse er) {
            HttpStatus status = HttpStatus.resolve(er.getStatusCode().value());
            if (status != null) {
                String message = switch (status) {
                    case NOT_FOUND -> "요청한 주소를 찾을 수 없습니다.";
                    case METHOD_NOT_ALLOWED -> "지원하지 않는 요청 방식입니다.";
                    default -> "잘못된 요청입니다.";
                };
                return ResponseEntity.status(status).body(new ExceptionResponseDto(status, status.name(), message));
            }
        }
        log.error("처리되지 않은 예외", e);
        return ResponseEntity.internalServerError().body(new ExceptionResponseDto(ErrorCode.INTERNAL_ERROR));
    }
}
