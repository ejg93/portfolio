package com.portfolio.controller;

import com.portfolio.dto.AirResponse;
import com.portfolio.service.AirService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/air")
@RequiredArgsConstructor
public class AirController {

    private final AirService airService;

    // 실패도 200 이다. 이유는 본문 ok·reason 에 실린다
    @GetMapping
    public AirResponse current() {
        return airService.current();
    }
}
