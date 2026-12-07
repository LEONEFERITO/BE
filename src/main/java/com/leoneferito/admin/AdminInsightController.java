package com.leoneferito.admin;

import com.leoneferito.common.error.ErrorResponse;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 대시보드 · 통계 (ADMIN). 읽기만 한다. */
@RestController
public class AdminInsightController {

    private final AdminInsightService insights;

    public AdminInsightController(AdminInsightService insights) {
        this.insights = insights;
    }

    @GetMapping("/api/admin/dashboard")
    public AdminInsightService.Dashboard dashboard() {
        return insights.dashboard();
    }

    /** days: 최근 며칠 (화면은 30 · 90 · 365 · 0=전체). 0~3650 으로 자른다. */
    @GetMapping("/api/admin/stats/sizes")
    public AdminInsightService.SizeStats sizes(@RequestParam(defaultValue = "90") int days) {
        return insights.sizeStats(Math.min(Math.max(days, 0), 3650));
    }

    /** 주문 · 매출. from · to — 한국 날짜(yyyy-MM-dd), 둘 다 포함. 비우면 최근 30일. 1 ~ 366일 */
    @GetMapping("/api/admin/stats/sales")
    public ResponseEntity<?> sales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate end = to != null ? to : LocalDate.now(AdminInsightService.SEOUL);
        LocalDate start = from != null ? from : end.minusDays(29);
        try {
            return ResponseEntity.ok(insights.salesStats(start, end));
        } catch (IllegalArgumentException e) {
            // 거꾸로 된 기간 · 너무 긴 기간
            return ResponseEntity.badRequest().body(ErrorResponse.of("INVALID_RANGE", e.getMessage(), null));
        }
    }
}
