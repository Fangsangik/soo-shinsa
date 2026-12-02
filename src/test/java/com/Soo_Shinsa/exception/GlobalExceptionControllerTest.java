package com.Soo_Shinsa.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 프론트(app.js api())는 실패 시 json.message 를 토스트로 띄운다 — 모든 예외가 {httpStatus, message} JSON 으로 나가는지. */
class GlobalExceptionControllerTest {
    MockMvc mvc;

    @RestController
    static class Boom {
        @GetMapping("/nf") void nf() { throw new NotFoundException(ErrorCode.NOT_FOUND_ORDER); }
        @GetMapping("/bad") void bad() { throw new InvalidInputException(ErrorCode.INVALID_ORDER_STATUS); }
        @GetMapping("/auth") void auth() { throw new NoAuthorizedException(ErrorCode.NO_AUTHORITY); }
        @PostMapping("/valid") void valid(@Valid @RequestBody Body b) {}
        @GetMapping("/boom") void boom() { throw new IllegalStateException("내부 정보"); }
        @GetMapping("/num/{id}") void num(@PathVariable Long id) {}
        static class Body { @NotNull(message = "수량을 입력해주세요.") public Integer quantity; }
    }

    @BeforeEach
    void setUp() { mvc = MockMvcBuilders.standaloneSetup(new Boom()).setControllerAdvice(new GlobalExceptionController()).build(); }

    @Test
    void 도메인_예외는_ErrorCode_의_상태와_메시지로() throws Exception {
        mvc.perform(get("/nf")).andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("오더를 찾을 수 없습니다."));
        mvc.perform(get("/bad")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(ErrorCode.INVALID_ORDER_STATUS.getMessage()));
        mvc.perform(get("/auth")).andExpect(status().isForbidden()).andExpect(jsonPath("$.httpStatus").value("FORBIDDEN")).andExpect(jsonPath("$.code").value("NO_AUTHORITY"));
    }

    @Test
    void 검증_실패는_첫_필드_메시지를_400으로() throws Exception {
        mvc.perform(post("/valid").contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("수량을 입력해주세요."));
    }

    @Test
    void 파싱_실패와_타입_불일치도_400_JSON() throws Exception {
        mvc.perform(post("/valid").contentType(APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION"));
        mvc.perform(get("/num/abc")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("'id' 값의 형식이 올바르지 않습니다."));
    }

    @Test
    void 예상_못한_예외는_내부_메시지를_숨기고_500_JSON() throws Exception {
        mvc.perform(get("/boom")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value(ErrorCode.INTERNAL_ERROR.getMessage()));
    }

    @Test
    void 지원하지_않는_메서드는_원래_상태코드_유지() throws Exception {
        mvc.perform(post("/nf")).andExpect(status().isMethodNotAllowed()).andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }
}
