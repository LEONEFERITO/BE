package com.leoneferito.themanly;

import com.leoneferito.common.error.ResourceNotFoundException;
import jakarta.validation.Valid;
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
 * 더맨리(같은 회사의 맞춤정장 사이트) 렌탈 수트 · 자주 묻는 질문 (V55).
 *
 * <p>더맨리 서버는 아직 띄우지 않았다. 그래서 운영 중인 이 서버가 더맨리 손님 화면이 읽을 문서 두 개를 맡는다.
 * 한 문서 = 한 줄(JSON 배열). 관리자는 목록 전체를 고쳐서 통째로 저장하고, 손님 화면은 통째로 읽는다.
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

    /** 대여 불가 기간 — 그 수트의 그 조각 · 사이즈가 나가 있는 날(시작 · 끝 포함). 사이즈는 모든 수트가 S ~ 3XL */
    public record RentalBlock(@NotNull Piece piece, @NotNull @Pattern(regexp = "S|M|L|XL|2XL|3XL") String size,
                              @NotNull LocalDate from, @NotNull LocalDate to) {
    }

    /** 수트 한 칸. 이름 · 사진이 비면 더맨리 화면이 «N번 수트» · «사진 준비 중» 으로 보여 준다. 사진은 업로드 주소만(빈 값은 없음) */
    public record RentalItem(@Size(max = 80) String name,
                             @Size(max = 500) @Pattern(regexp = "((https://|/media/).*)?") String image,
                             @NotNull @Size(max = 300) List<@Valid @NotNull RentalBlock> blocks) {
    }

    public record FaqItem(@NotBlank @Size(max = 200) String q, @NotBlank @Size(max = 3000) String a) {
    }

    /** 질문 묶음 (예: 예약 및 방문 안내) */
    public record FaqGroup(@NotBlank @Size(max = 60) String title,
                           @NotNull @Size(max = 40) List<@Valid @NotNull FaqItem> items) {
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

    /** 빈 이름 · 사진은 null 로. 끝나는 날이 시작보다 앞이면 IllegalArgumentException */
    @Transactional
    public Rental saveRental(int version, List<RentalItem> items) {
        List<RentalItem> clean = items.stream().map(item -> {
            for (RentalBlock b : item.blocks()) {
                if (b.to().isBefore(b.from())) {
                    throw new IllegalArgumentException("대여 불가 기간의 끝나는 날이 시작하는 날보다 앞입니다.");
                }
            }
            return new RentalItem(blankToNull(item.name()), blankToNull(item.image()), item.blocks());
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
