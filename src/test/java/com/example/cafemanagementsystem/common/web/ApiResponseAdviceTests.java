package com.example.cafemanagementsystem.common.web;

import com.example.cafemanagementsystem.common.entity.BaseResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc(addFilters = false)
@Import(ApiResponseAdviceTests.ExampleController.class)
class ApiResponseAdviceTests {
    @Autowired
    MockMvc mvc;

    @MockitoBean(name = "contractHealthIndicator")
    HealthIndicator health;

    @Test
    void preservesActuatorMediaTypeAndHttpStatus() throws Exception {
        MediaType actuatorJson = MediaType.valueOf("application/vnd.spring-boot.actuator.v3+json");
        given(health.health(anyBoolean())).willReturn(Health.up().build());
        mvc.perform(get("/actuator/health").accept(actuatorJson))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(actuatorJson))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.error").value(nullValue()));

        given(health.health(anyBoolean())).willReturn(Health.down().build());
        mvc.perform(get("/actuator/health").accept(actuatorJson))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.error.message").value("Service Unavailable"));
    }

    @Test
    void wrapsRawStringAndListButKeepsExistingEnvelope() throws Exception {
        mvc.perform(get("/response-contract/text"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data").value("라테 \"HOT\""));
        mvc.perform(get("/response-contract/list"))
                .andExpect(status().isCreated())
                .andExpect(header().string("X-Contract", "preserved"))
                .andExpect(jsonPath("$.data[0]").value("latte"));
        mvc.perform(get("/response-contract/wrapped"))
                .andExpect(jsonPath("$.data").value("latte"));
    }

    @Test
    void representsAnEmptySuccessAndPreservesBodylessHttpResponses() throws Exception {
        mvc.perform(get("/response-contract/empty"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(nullValue()));
        mvc.perform(get("/response-contract/no-content"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(get("/response-contract/not-modified"))
                .andExpect(status().isNotModified())
                .andExpect(content().string(""));
        mvc.perform(head("/response-contract/text"))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
    }

    @TestComponent
    @RestController
    @RequestMapping("/response-contract")
    static class ExampleController {
        @GetMapping("/text")
        String text() {
            return "라테 \"HOT\"";
        }

        @GetMapping("/list")
        ResponseEntity<List<String>> list() {
            return ResponseEntity.status(HttpStatus.CREATED).header("X-Contract", "preserved").body(List.of("latte"));
        }

        @GetMapping("/wrapped")
        BaseResponse<String> wrapped() {
            return BaseResponse.success("latte");
        }

        @GetMapping("/empty")
        void empty() {
        }

        @GetMapping("/no-content")
        ResponseEntity<Void> noContent() {
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/not-modified")
        ResponseEntity<Void> notModified() {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).build();
        }
    }
}
