package com.portfolio.controller;

import com.portfolio.dto.AirResponse;
import com.portfolio.service.AirService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AirController.class)
@TestPropertySource(properties = "cors.allowed-origins=http://localhost:3000")
class AirControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AirService airService;

    @Test
    @DisplayName("서비스가 준 값을 그대로 내보낸다")
    void ok() throws Exception {
        given(airService.current()).willReturn(
                new AirResponse(true, null, "중구", "2026-11-29 17:00", 19, 12, 1, 1));

        mvc.perform(get("/api/air"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.station").value("중구"))
                .andExpect(jsonPath("$.dataTime").value("2026-11-29 17:00"))
                .andExpect(jsonPath("$.pm10").value(19))
                .andExpect(jsonPath("$.pm25").value(12))
                .andExpect(jsonPath("$.pm10Grade").value(1))
                .andExpect(jsonPath("$.pm25Grade").value(1));
    }

    @Test
    @DisplayName("실패도 200 이고 ok false 와 이유가 실린다")
    void failIsOk() throws Exception {
        given(airService.current()).willReturn(AirResponse.fail("UPSTREAM_ERROR"));

        mvc.perform(get("/api/air"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.reason").value("UPSTREAM_ERROR"))
                .andExpect(jsonPath("$.pm10").value(nullValue()));
    }
}
