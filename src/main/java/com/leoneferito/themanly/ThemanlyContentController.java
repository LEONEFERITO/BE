package com.leoneferito.themanly;

import com.leoneferito.common.error.ErrorResponse;
import com.leoneferito.themanly.ThemanlyContentService.FaqGroup;
import com.leoneferito.themanly.ThemanlyContentService.GuideInfo;
import com.leoneferito.themanly.ThemanlyContentService.HomeInfo;
import com.leoneferito.themanly.ThemanlyContentService.RentalItem;
import com.leoneferito.themanly.ThemanlyContentService.ShopInfo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 더맨리 문서 다섯 — rental(렌탈 수트) · faq(자주 묻는 질문) · shop(매장 · 사업자 정보) · guide(렌탈 안내) · home(메인 사진과 영상).
 * 손님(더맨리 화면, 로그인 없이 · 다른 도메인에서): {@code GET /api/themanly/{문서}}.
 * 관리자: {@code GET · PUT /api/admin/themanly/{문서}} (ADMIN) — 읽은 판(version)과 함께 통째로.
 */
@RestController
public class ThemanlyContentController {

    private final ThemanlyContentService content;

    public ThemanlyContentController(ThemanlyContentService content) {
        this.content = content;
    }

    @GetMapping("/api/themanly/rental")
    public ThemanlyContentService.Rental rental() {
        return content.rental();
    }

    @GetMapping("/api/themanly/faq")
    public ThemanlyContentService.Faq faq() {
        return content.faq();
    }

    @GetMapping("/api/themanly/shop")
    public ThemanlyContentService.Shop shop() {
        return content.shop();
    }

    @GetMapping("/api/themanly/guide")
    public ThemanlyContentService.Guide guide() {
        return content.guide();
    }

    @GetMapping("/api/themanly/home")
    public ThemanlyContentService.Home home() {
        return content.home();
    }

    /*
     * 관리자 화면용 읽기 — 내용은 위와 같다. 관리자 화면은 쿠키를 실어 보내는데, 공개 주소는 출처를 가리지 않는 대신
     * 쿠키를 받지 않아(CORS) 브라우저가 응답을 막는다. 그래서 관리자 주소(허용 출처 + 쿠키)로 한 번 더 연다.
     */
    @GetMapping("/api/admin/themanly/rental")
    public ThemanlyContentService.Rental adminRental() {
        return content.rental();
    }

    @GetMapping("/api/admin/themanly/faq")
    public ThemanlyContentService.Faq adminFaq() {
        return content.faq();
    }

    @GetMapping("/api/admin/themanly/shop")
    public ThemanlyContentService.Shop adminShop() {
        return content.shop();
    }

    @GetMapping("/api/admin/themanly/guide")
    public ThemanlyContentService.Guide adminGuide() {
        return content.guide();
    }

    @GetMapping("/api/admin/themanly/home")
    public ThemanlyContentService.Home adminHome() {
        return content.home();
    }

    @PutMapping("/api/admin/themanly/home")
    public ThemanlyContentService.Home saveHome(@Valid @RequestBody HomeSave in) {
        return content.saveHome(in.version(), in.home());
    }

    @PutMapping("/api/admin/themanly/shop")
    public ThemanlyContentService.Shop saveShop(@Valid @RequestBody ShopSave in) {
        return content.saveShop(in.version(), in.shop());
    }

    @PutMapping("/api/admin/themanly/guide")
    public ThemanlyContentService.Guide saveGuide(@Valid @RequestBody GuideSave in) {
        return content.saveGuide(in.version(), in.guide());
    }

    @PutMapping("/api/admin/themanly/rental")
    public ThemanlyContentService.Rental saveRental(@Valid @RequestBody RentalSave in) {
        return content.saveRental(in.version(), in.items());
    }

    @PutMapping("/api/admin/themanly/faq")
    public ThemanlyContentService.Faq saveFaq(@Valid @RequestBody FaqSave in) {
        return content.saveFaq(in.version(), in.groups());
    }

    /** 끝나는 날이 시작보다 앞인 대여 불가 기간 */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> invalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(ErrorResponse.of("INVALID_INPUT", e.getMessage(), null));
    }

    @ExceptionHandler(ThemanlyContentService.StaleVersionException.class)
    public ResponseEntity<ErrorResponse> stale(ThemanlyContentService.StaleVersionException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ErrorResponse.of("STALE_VERSION", e.getMessage(), null));
    }

    public record RentalSave(@NotNull Integer version, @NotNull @Size(max = 40) List<@Valid @NotNull RentalItem> items) {
    }

    public record FaqSave(@NotNull Integer version, @NotNull @Size(max = 10) List<@Valid @NotNull FaqGroup> groups) {
    }

    public record HomeSave(@NotNull Integer version, @NotNull @Valid HomeInfo home) {
    }

    public record ShopSave(@NotNull Integer version, @NotNull @Valid ShopInfo shop) {
    }

    public record GuideSave(@NotNull Integer version, @NotNull @Valid GuideInfo guide) {
    }
}
