package com.leoneferito.themanly;

import com.leoneferito.common.error.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * 더맨리(같은 회사의 맞춤정장 사이트) 렌탈 수트 · 자주 묻는 질문 (V55) · 매장 정보 · 렌탈 안내 (V56)
 * · 메인 사진과 영상 (V57).
 *
 * <p>더맨리 서버는 아직 띄우지 않았다. 그래서 운영 중인 이 서버가 더맨리 손님 화면이 읽을 문서를 맡는다.
 * 한 문서 = 한 줄(JSON). 관리자는 목록 전체를 고쳐서 통째로 저장하고, 손님 화면은 통째로 읽는다.
 *
 * <p>저장할 때 읽은 판(version)을 함께 받는다. 그 사이 다른 관리자가 저장했으면 거절한다 — 옛 화면으로 덮지 않는다.
 */
@Service
public class ThemanlyContentService {

    private static final Logger log = LoggerFactory.getLogger(ThemanlyContentService.class);

    public enum Piece {
        TOP,
        BOTTOM
    }

    /** 고를 수 있는 사이즈 전부 — 수트마다 이 가운데 있는 것만 켠다 */
    private static final List<String> SIZES = List.of("S", "M", "L", "XL", "2XL", "3XL");
    private static final String SIZE = "S|M|L|XL|2XL|3XL";
    /** 업로드한 사진 주소만 */
    private static final String IMAGE = "(https://|/media/)\\S*";

    /** 대여 불가 기간 — 그 수트의 그 조각 · 사이즈가 나가 있는 날(시작 · 끝 포함) */
    public record RentalBlock(@NotNull Piece piece, @NotNull @Pattern(regexp = SIZE) String size,
                              @NotNull LocalDate from, @NotNull LocalDate to) {
    }

    /**
     * 수트 한 칸. 이름 · 사진이 비면 더맨리 화면이 «N번 수트» · «사진 준비 중» 으로 보여 준다. 사진은 업로드 주소만(빈 값은 없음).
     *
     * <p>2026-12-23 요청으로 늘어난 칸 — 이 수트에 있는 상의 · 하의 사이즈, 구성제품, 제품 설명, 상세 사진(누르면 크게).
     * 그 전에 저장된 문서에는 없다: 사이즈가 없으면 전부 있는 것으로, 사진이 없으면 빈 목록으로 읽는다.
     * 사이즈를 빈 목록으로 보내면 «그 조각은 없음» 이다(재킷만 빌려주는 수트).
     */
    public record RentalItem(@Size(max = 80) String name,
                             @Size(max = 500) @Pattern(regexp = "((https://|/media/).*)?") String image,
                             @NotNull @Size(max = 300) List<@Valid @NotNull RentalBlock> blocks,
                             @Size(max = 6) List<@NotNull @Pattern(regexp = SIZE) String> topSizes,
                             @Size(max = 6) List<@NotNull @Pattern(regexp = SIZE) String> bottomSizes,
                             @Size(max = 200) String composition,
                             @Size(max = 1000) String description,
                             @Size(max = 6) List<@NotNull @Size(max = 500) @Pattern(regexp = IMAGE) String> photos) {
        public RentalItem {
            topSizes = topSizes == null ? SIZES : topSizes;
            bottomSizes = bottomSizes == null ? SIZES : bottomSizes;
            photos = photos == null ? List.of() : photos;
        }
    }

    public record FaqItem(@NotBlank @Size(max = 200) String q, @NotBlank @Size(max = 3000) String a) {
    }

    /** 질문 묶음 (예: 예약 및 방문 안내) */
    public record FaqGroup(@NotBlank @Size(max = 60) String title,
                           @NotNull @Size(max = 40) List<@Valid @NotNull FaqItem> items) {
    }

    /** 새 창으로 나가는 주소 — https 만 */
    private static final String HTTPS = "https://\\S+";

    /**
     * 매장 · 사업자 정보. 앞의 아홉은 푸터 법정 표기(전자상거래법 제10조)라 비울 수 없다.
     * 앞뒤 공백은 만들 때 지운다 — 그래서 공백만 적은 칸도 «비어 있음» 으로 걸린다. 브레이크 타임만 비울 수 있다.
     */
    public record ShopInfo(
            @NotBlank @Size(max = 100) String companyName,
            @NotBlank @Size(max = 50) String representative,
            @NotNull @Pattern(regexp = "[0-9]{3}-[0-9]{2}-[0-9]{5}") String registrationNumber,
            @NotBlank @Size(max = 50) String mailOrderNumber,
            @NotBlank @Size(max = 200) String address,
            @NotBlank @Size(max = 100) String phone,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 100) String privacyOfficer,
            @NotBlank @Size(max = 100) String hosting,
            @NotBlank @Size(max = 60) String openDays,
            @NotBlank @Size(max = 60) String closedDays,
            @NotBlank @Size(max = 60) String weekdayHours,
            @NotBlank @Size(max = 60) String weekendHours,
            @Size(max = 80) String breakTime,
            @NotNull @Size(max = 500) @Pattern(regexp = HTTPS) String mapUrl,
            @NotNull @Size(max = 500) @Pattern(regexp = HTTPS) String bookingConsultationUrl,
            @NotNull @Size(max = 500) @Pattern(regexp = HTTPS) String bookingRentalUrl,
            @NotNull @Size(max = 500) @Pattern(regexp = HTTPS) String kakaoChatUrl,
            @NotNull @Size(max = 500) @Pattern(regexp = HTTPS) String kakaoFriendUrl) {
        public ShopInfo {
            companyName = blankToNull(companyName);
            representative = blankToNull(representative);
            registrationNumber = blankToNull(registrationNumber);
            mailOrderNumber = blankToNull(mailOrderNumber);
            address = blankToNull(address);
            phone = blankToNull(phone);
            email = blankToNull(email);
            privacyOfficer = blankToNull(privacyOfficer);
            hosting = blankToNull(hosting);
            openDays = blankToNull(openDays);
            closedDays = blankToNull(closedDays);
            weekdayHours = blankToNull(weekdayHours);
            weekendHours = blankToNull(weekendHours);
            breakTime = blankToNull(breakTime);
            mapUrl = blankToNull(mapUrl);
            bookingConsultationUrl = blankToNull(bookingConsultationUrl);
            bookingRentalUrl = blankToNull(bookingRentalUrl);
            kakaoChatUrl = blankToNull(kakaoChatUrl);
            kakaoFriendUrl = blankToNull(kakaoFriendUrl);
        }
    }

    /** 렌탈 순서 한 단계. 설명은 없을 수 있다(착용 · 반납) */
    public record GuideStep(@NotBlank @Size(max = 60) String title, @Size(max = 300) String body) {
        public GuideStep {
            title = blankToNull(title);
            body = blankToNull(body);
        }
    }

    /** 렌탈 안내 — 안내 글 문단 · 렌탈 순서 · 예약 버튼 위 한 줄(없을 수 있다) */
    public record GuideInfo(@NotNull @Size(max = 12) List<@NotBlank @Size(max = 1000) String> notices,
                            @NotNull @Size(max = 10) List<@Valid @NotNull GuideStep> steps,
                            @Size(max = 200) String bookingNote) {
        public GuideInfo {
            bookingNote = blankToNull(bookingNote);
        }
    }

    /** 메인 영상 — 올린 파일(/media/…) · 유튜브 · 비메오 · mp4 나 webm 으로 끝나는 주소. 그 밖의 주소는 화면이 틀 수 없다 */
    private static final String VIDEO = "(?i)/media/\\S+"
            + "|https://(www\\.|m\\.|player\\.)?(youtube|youtube-nocookie|vimeo)\\.com/\\S+"
            + "|https://youtu\\.be/\\S+"
            + "|https://[^\\s?#]+\\.(mp4|webm)([?#]\\S*)?";

    /**
     * 메인 사진 · 영상. 모두 비울 수 있다 — 사진이 없으면 더맨리 화면이 원래 사진을 그린다.
     * bodyArrows 는 체형 사진 위 빨간 화살표(기본 사진에 맞춘 것이라 끌 수 있다). 안 보내면 켠 것으로 본다.
     */
    public record HomeInfo(@Size(max = 500) @Pattern(regexp = VIDEO) String heroVideo,
                           @Size(max = 500) @Pattern(regexp = IMAGE) String heroImage,
                           @Size(max = 500) @Pattern(regexp = IMAGE) String bodiesImage,
                           @Size(max = 500) @Pattern(regexp = IMAGE) String suitsImage,
                           Boolean bodyArrows,
                           @Size(max = 500) @Pattern(regexp = IMAGE) String shopImage) {
        public HomeInfo {
            heroVideo = blankToNull(heroVideo);
            heroImage = blankToNull(heroImage);
            bodiesImage = blankToNull(bodiesImage);
            suitsImage = blankToNull(suitsImage);
            bodyArrows = bodyArrows == null || bodyArrows;
            shopImage = blankToNull(shopImage);
        }
    }

    public record Home(HomeInfo home, int version, Instant updatedAt) {
    }

    public record Shop(ShopInfo shop, int version, Instant updatedAt) {
    }

    public record Guide(GuideInfo guide, int version, Instant updatedAt) {
    }

    public record Rental(List<RentalItem> items, int version, Instant updatedAt) {
    }

    public record Faq(List<FaqGroup> groups, int version, Instant updatedAt) {
    }

    /** 읽은 판이 지금 판과 다르다 — 다른 관리자가 먼저 저장했다. 409 */
    public static class StaleVersionException extends RuntimeException {
        public StaleVersionException() {
            super("다른 곳에서 먼저 저장했습니다. 새로고침한 뒤 다시 고쳐 주세요.");
        }
    }

    private static final TypeReference<List<RentalItem>> RENTAL_TYPE = new TypeReference<>() {
    };
    private static final TypeReference<List<FaqGroup>> FAQ_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public ThemanlyContentService(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Rental rental() {
        Row row = read("RENTAL");
        return new Rental(json.readValue(row.body(), RENTAL_TYPE), row.version(), row.updatedAt());
    }

    @Transactional(readOnly = true)
    public Faq faq() {
        Row row = read("FAQ");
        return new Faq(json.readValue(row.body(), FAQ_TYPE), row.version(), row.updatedAt());
    }

    /** 빈 이름 · 사진 · 글은 null 로, 사이즈는 작은 것부터 한 번씩. 끝나는 날이 시작보다 앞이면 IllegalArgumentException */
    @Transactional
    public Rental saveRental(int version, List<RentalItem> items) {
        List<RentalItem> clean = items.stream().map(item -> {
            for (RentalBlock b : item.blocks()) {
                if (b.to().isBefore(b.from())) {
                    throw new IllegalArgumentException("대여 불가 기간의 끝나는 날이 시작하는 날보다 앞입니다.");
                }
            }
            return new RentalItem(blankToNull(item.name()), blankToNull(item.image()), item.blocks(),
                    SIZES.stream().filter(item.topSizes()::contains).toList(),
                    SIZES.stream().filter(item.bottomSizes()::contains).toList(),
                    blankToNull(item.composition()), blankToNull(item.description()), item.photos());
        }).toList();
        write("RENTAL", version, clean);
        return rental();
    }

    @Transactional
    public Faq saveFaq(int version, List<FaqGroup> groups) {
        List<FaqGroup> clean = groups.stream()
                .map(g -> new FaqGroup(g.title().trim(), g.items().stream()
                        .map(i -> new FaqItem(i.q().trim(), i.a().trim())).toList()))
                .toList();
        write("FAQ", version, clean);
        return faq();
    }

    @Transactional(readOnly = true)
    public Shop shop() {
        Row row = read("SHOP");
        return new Shop(json.readValue(row.body(), ShopInfo.class), row.version(), row.updatedAt());
    }

    @Transactional
    public Shop saveShop(int version, ShopInfo shop) {
        write("SHOP", version, shop);
        return shop();
    }

    @Transactional(readOnly = true)
    public Guide guide() {
        Row row = read("GUIDE");
        return new Guide(json.readValue(row.body(), GuideInfo.class), row.version(), row.updatedAt());
    }

    @Transactional
    public Guide saveGuide(int version, GuideInfo guide) {
        write("GUIDE", version, new GuideInfo(guide.notices().stream().map(String::trim).toList(), guide.steps(),
                guide.bookingNote()));
        return guide();
    }

    @Transactional(readOnly = true)
    public Home home() {
        Row row = read("HOME");
        return new Home(json.readValue(row.body(), HomeInfo.class), row.version(), row.updatedAt());
    }

    @Transactional
    public Home saveHome(int version, HomeInfo home) {
        write("HOME", version, home);
        return home();
    }

    // ── 저장소 ────────────────────────────────────────────────

    private record Row(String body, int version, Instant updatedAt) {
    }

    private Row read(String key) {
        List<Row> rows = jdbc.query(
                "SELECT body::text AS body, version, updated_at FROM themanly_content WHERE key = ?",
                (rs, i) -> new Row(rs.getString("body"), rs.getInt("version"),
                        rs.getObject("updated_at", Timestamp.class).toInstant()),
                key);
        if (rows.isEmpty()) {
            throw new ResourceNotFoundException("더맨리 문서 없음 key=" + key);
        }
        return rows.get(0);
    }

    private void write(String key, int version, Object body) {
        int changed = jdbc.update(
                "UPDATE themanly_content SET body = ?::jsonb, version = version + 1, updated_at = now()"
                        + " WHERE key = ? AND version = ?",
                json.writeValueAsString(body), key, version);
        if (changed == 0) {
            throw new StaleVersionException();
        }
        log.info("더맨리 {} 저장 version={}", key, version + 1);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
