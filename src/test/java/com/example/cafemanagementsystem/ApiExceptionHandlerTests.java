package com.example.cafemanagementsystem;

import com.example.cafemanagementsystem.common.entity.BaseException;
import com.example.cafemanagementsystem.common.entity.BaseExceptionStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ApiExceptionHandlerTests.ErrorController.class)
@Import(ApiExceptionHandlerTests.ErrorController.class)
@AutoConfigureMockMvc(addFilters = false)
class ApiExceptionHandlerTests {
    @Autowired MockMvc mvc;

    @TestComponent
    @RestController
    @RequestMapping("/app/error-probe")
    static class ErrorController {
        record Input(int quantity) {}

        @PostMapping(path = "/input", consumes = MediaType.APPLICATION_JSON_VALUE)
        void input(@RequestBody Input input) {}

        @GetMapping("/conflict")
        void conflict() {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Account name is in use");
        }

        @GetMapping("/category-not-found")
        void categoryNotFound() {
            throw new BaseException(BaseExceptionStatus.CATEGORY_NOT_FOUND);
        }

        @GetMapping("/server-not-available")
        void serverNotAvailable() {
            throw new BaseException(BaseExceptionStatus.SERVER_NOT_AVAILABLE,
                    new IllegalStateException("private database diagnostic"));
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("private implementation detail");
        }
    }

    @Test
    void malformedJsonHidesInputEvenWhenBrowserRequestsHtml() throws Exception {
        assertFailure(mvc.perform(post("/app/error-probe/input").contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_HTML).content("{\"quantity\":\"private input\"}")), HttpStatus.BAD_REQUEST)
                .andExpect(content().string(not(containsString("private input"))));
    }

    @Test
    void unknownPathReturnsJsonWithoutEchoingThePath() throws Exception {
        assertFailure(mvc.perform(get("/app/private-missing-path").accept(MediaType.TEXT_HTML)), HttpStatus.NOT_FOUND)
                .andExpect(content().string(not(containsString("private-missing-path"))));
    }

    @Test
    void methodErrorPreservesAllowHeader() throws Exception {
        assertFailure(mvc.perform(get("/app/error-probe/input")), HttpStatus.METHOD_NOT_ALLOWED)
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("POST")));
    }

    @Test
    void unsupportedMediaTypePreservesAcceptedContentTypes() throws Exception {
        assertFailure(mvc.perform(post("/app/error-probe/input").contentType(MediaType.TEXT_PLAIN)
                        .content("input")), HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .andExpect(header().string(HttpHeaders.ACCEPT, containsString("application/json")));
    }

    @Test
    void intentionalClientErrorPreservesTheApplicationReason() throws Exception {
        assertFailure(mvc.perform(get("/app/error-probe/conflict")), HttpStatus.CONFLICT)
                .andExpect(jsonPath("$.error.message").value("Account name is in use"));
    }

    @Test
    void missingCategoryReturnsItsDomainCodeAndMessage() throws Exception {
        mvc.perform(get("/app/error-probe/category-not-found"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"success":false,"data":null,"error":{
                            "code":"CATEGORY_NOT_FOUND","message":"해당 카테고리가 존재하지 않습니다."}}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void unavailableServerReturnsOnlyThePublicDomainError() throws Exception {
        mvc.perform(get("/app/error-probe/server-not-available"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {"success":false,"data":null,"error":{
                            "code":"SERVER_NOT_AVAILABLE","message":"서버 내부 오류가 발생했습니다."}}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void unexpectedServerErrorHidesImplementationDetails() throws Exception {
        assertFailure(mvc.perform(get("/app/error-probe/unexpected")), HttpStatus.INTERNAL_SERVER_ERROR)
                .andExpect(content().string(not(containsString("private implementation detail"))));
    }

    private ResultActions assertFailure(ResultActions result, HttpStatus expected) throws Exception {
        return result.andExpect(status().is(expected.value()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").hasJsonPath())
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value(expected.name()))
                .andExpect(jsonPath("$.error.message").isNotEmpty());
    }
}
