package com.leoneferito.themanly;

import static com.leoneferito.member.MemberTestSupport.csrf;
import static com.leoneferito.member.MemberTestSupport.login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.leoneferito.TestMailConfiguration;
import com.leoneferito.TestcontainersConfiguration;
import com.leoneferito.auth.AuthService;
import com.leoneferito.member.AdminMemberService;
import com.leoneferito.member.MemberRole;
import com.leoneferito.member.MemberTestSupport;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** 더맨리 렌탈 · FAQ (V55) · 매장 정보 · 렌탈 안내 (V56) · 메인 사진과 영상 (V57) — 손님은 로그인 없이 다른 도메인에서 읽고, 관리자는 판(version)과 함께 통째로 저장한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestMailConfiguration.class})
class ThemanlyContentApiTest {

    private static final String PASSWORD = "long enough secret 9";
    private static final String THEMANLY = "https://fe-themanly.vercel.app";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AuthService authService;

    @Autowired
    private AdminMemberService adminMembers;

    private Cookie admin;
    private Cookie buyer;
    /** 처음 값(V55) — 다른 테스트가 보게 끝나면 되돌린다 */
    private List<Map<String, Object>> seed;

    @BeforeEach
    void setUp() throws Exception {
        MemberTestSupport.cleanDatabase(jdbc);
        seed = jdbc.queryForList("SELECT key, body::text AS body, version FROM themanly_content");
        authService.signup("ops@example.com", PASSWORD, "운영자", null);
        adminMembers.createOrPromoteByCommand("ops@example.com", "운영자", MemberRole.ADMIN);
        authService.signup("buyer@example.com", PASSWORD, "손님", null);
        admin = login(mockMvc, "ops@example.com", PASSWORD);
        buyer = login(mockMvc, "buyer@example.com", PASSWORD);
    }

    @AfterEach
    void cleanUp() {
        for (Map<String, Object> row : seed) {
            jdbc.update("UPDATE themanly_content SET body = ?::jsonb, version = ? WHERE key = ?",
                    row.get("body"), row.get("version"), row.get("key"));
        }
        MemberTestSupport.cleanDatabase(jdbc);
    }

    private ResultActions save(Cookie who, String path, String body) throws Exception {
        return mockMvc.perform(csrf(mockMvc, put(path), who).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private int version(String path) throws Exception {
        return JsonPath.read(mockMvc.perform(get(path)).andReturn().getResponse().getContentAsString(), "$.version");
    }

    @Test
    @DisplayName("처음 값 — 수트 여덟 칸 · 질문 여덟 개. 더맨리 도메인에서 로그인 없이 읽힌다")
    void publicRead() throws Exception {
        mockMvc.perform(get("/api/themanly/rental").header("Origin", THEMANLY))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                .andExpect(jsonPath("$.items.length()").value(8))
                .andExpect(jsonPath("$.items[0].name").doesNotExist())
                .andExpect(jsonPath("$.items[0].blocks.length()").value(0));
        mockMvc.perform(get("/api/themanly/faq").header("Origin", THEMANLY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.groups.length()").value(2))
                .andExpect(jsonPath("$.groups[0].title").value("예약 및 방문 안내"))
                .andExpect(jsonPath("$.groups[1].items.length()").value(4));

        // 브라우저 사전 요청도 통과한다
        mockMvc.perform(options("/api/themanly/faq").header("Origin", THEMANLY)
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk());
        // 다른 API 는 여전히 허용 출처만 — 더맨리 문서만 열었다
        mockMvc.perform(get("/api/faqs").header("Origin", THEMANLY)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("렌탈 저장 — 빈 이름 · 사진은 null, 판이 하나 오른다. 옛 판 · 거꾸로 된 기간 · 없는 사이즈는 거절")
    void saveRental() throws Exception {
        int v = version("/api/themanly/rental");
        String body = """
                {"version":%d,"items":[
                  {"name":" 네이비 수트 ","image":"https://api.leoneferito.kr/media/2026-12-11/a.webp",
                   "blocks":[{"piece":"TOP","size":"L","from":"2026-12-20","to":"2026-12-23"}]},
                  {"name":"  ","image":"","blocks":[]}
                ]}""";

        save(admin, "/api/admin/themanly/rental", body.formatted(v))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(v + 1))
                .andExpect(jsonPath("$.items.length()").value(2));
        mockMvc.perform(get("/api/themanly/rental"))
                .andExpect(jsonPath("$.items[0].name").value("네이비 수트"))
                .andExpect(jsonPath("$.items[0].blocks[0].size").value("L"))
                .andExpect(jsonPath("$.items[0].blocks[0].from").value("2026-12-20"))
                .andExpect(jsonPath("$.items[1].name").doesNotExist())
                .andExpect(jsonPath("$.items[1].image").doesNotExist());

        // 그 사이 다른 관리자가 저장했다 — 옛 판으로 덮지 않는다
        save(admin, "/api/admin/themanly/rental", body.formatted(v))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        save(admin, "/api/admin/themanly/rental", """
                {"version":%d,"items":[{"name":"x","image":null,
                  "blocks":[{"piece":"TOP","size":"L","from":"2026-12-23","to":"2026-12-20"}]}]}""".formatted(v + 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        save(admin, "/api/admin/themanly/rental", """
                {"version":%d,"items":[{"name":"x","image":null,
                  "blocks":[{"piece":"TOP","size":"XXL","from":"2026-12-20","to":"2026-12-23"}]}]}""".formatted(v + 1))
                .andExpect(status().isBadRequest());
        save(admin, "/api/admin/themanly/rental", """
                {"version":%d,"items":[{"name":"x","image":"javascript:alert(1)","blocks":[]}]}""".formatted(v + 1))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/themanly/rental")).andExpect(jsonPath("$.version").value(v + 1));
    }

    @Test
    @DisplayName("렌탈 상세 — 예전 문서는 사이즈 전부 · 사진 없음으로 읽히고, 수트별 사이즈 · 구성 · 설명 · 상세 사진이 저장된다")
    void rentalDetail() throws Exception {
        // 처음 값(V55)에는 새 칸이 없다
        mockMvc.perform(get("/api/themanly/rental"))
                .andExpect(jsonPath("$.items[0].topSizes.length()").value(6))
                .andExpect(jsonPath("$.items[0].bottomSizes[5]").value("3XL"))
                .andExpect(jsonPath("$.items[0].photos.length()").value(0))
                .andExpect(jsonPath("$.items[0].composition").doesNotExist());
        int v = version("/api/themanly/rental");
        String body = """
                {"version":%d,"items":[{"name":"네이비","image":null,"blocks":[],
                  "topSizes":%s,"bottomSizes":[],"composition":" 자켓/ 팬츠 ","description":" 첫 줄\\n둘째 줄 ","photos":%s}]}""";
        String photos = "[\"https://api.leoneferito.kr/media/a.webp\",\"/media/b.webp\"]";

        save(admin, "/api/admin/themanly/rental", body.formatted(v, "[\"XL\",\"M\",\"XL\"]", photos)).andExpect(status().isOk());
        mockMvc.perform(get("/api/themanly/rental"))
                .andExpect(jsonPath("$.items[0].topSizes.length()").value(2))
                .andExpect(jsonPath("$.items[0].topSizes[0]").value("M"))
                .andExpect(jsonPath("$.items[0].bottomSizes.length()").value(0))
                .andExpect(jsonPath("$.items[0].composition").value("자켓/ 팬츠"))
                .andExpect(jsonPath("$.items[0].description").value("첫 줄\n둘째 줄"))
                .andExpect(jsonPath("$.items[0].photos[1]").value("/media/b.webp"));

        save(admin, "/api/admin/themanly/rental", body.formatted(v + 1, "[\"XXL\"]", photos)).andExpect(status().isBadRequest());
        save(admin, "/api/admin/themanly/rental", body.formatted(v + 1, "[]", "[\"javascript:alert(1)\"]")).andExpect(status().isBadRequest());
        save(admin, "/api/admin/themanly/rental", body.formatted(v + 1, "[]", "[\"\"]")).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("FAQ 저장 — 앞뒤 공백을 지우고, 빈 질문은 거절. 손님 · 비로그인은 저장 못 한다")
    void saveFaq() throws Exception {
        int v = version("/api/themanly/faq");
        String body = """
                {"version":%d,"groups":[{"title":" 렌탈 ","items":[{"q":" 며칠 빌리나요? ","a":"3일입니다."}]}]}""";

        save(buyer, "/api/admin/themanly/faq", body.formatted(v)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/themanly/faq").cookie(buyer)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/themanly/faq").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(v));
        mockMvc.perform(csrf(mockMvc, put("/api/admin/themanly/faq"))
                        .contentType(MediaType.APPLICATION_JSON).content(body.formatted(v)))
                .andExpect(status().isUnauthorized());

        save(admin, "/api/admin/themanly/faq", body.formatted(v)).andExpect(status().isOk());
        mockMvc.perform(get("/api/themanly/faq"))
                .andExpect(jsonPath("$.groups.length()").value(1))
                .andExpect(jsonPath("$.groups[0].title").value("렌탈"))
                .andExpect(jsonPath("$.groups[0].items[0].q").value("며칠 빌리나요?"));

        save(admin, "/api/admin/themanly/faq", """
                {"version":%d,"groups":[{"title":"렌탈","items":[{"q":"","a":"답"}]}]}""".formatted(v + 1))
                .andExpect(status().isBadRequest());
    }

    /** 지금 저장된 매장 정보에서 한 칸만 바꾼 저장 요청 */
    private String shopWith(int version, String key, String value) throws Exception {
        String res = mockMvc.perform(get("/api/themanly/shop")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, Object> shop = JsonPath.read(res, "$.shop");
        shop.put(key, value);
        return JsonPath.parse(Map.of("version", version, "shop", shop)).jsonString();
    }

    @Test
    @DisplayName("매장 정보 — 처음 값이 나가고, 고치면 앞뒤 공백 없이 저장된다. 법정 표기를 비우거나 https 아닌 주소는 거절")
    void shop() throws Exception {
        mockMvc.perform(get("/api/themanly/shop").header("Origin", THEMANLY))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                .andExpect(jsonPath("$.shop.companyName").value("스토익컴퍼니"))
                .andExpect(jsonPath("$.shop.closedDays").value("목 · 금 휴무"));
        int v = version("/api/themanly/shop");

        save(buyer, "/api/admin/themanly/shop", shopWith(v, "closedDays", "월 휴무")).andExpect(status().isForbidden());
        save(admin, "/api/admin/themanly/shop", shopWith(v, "closedDays", "  월 휴무 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(v + 1))
                .andExpect(jsonPath("$.shop.closedDays").value("월 휴무"));
        save(admin, "/api/admin/themanly/shop", shopWith(v, "closedDays", "화 휴무"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_VERSION"));

        for (String[] bad : new String[][] {{"companyName", "  "}, {"registrationNumber", "88115-02245"}, {"email", "sport"},
                {"mapUrl", "javascript:alert(1)"}, {"kakaoChatUrl", "http://pf.kakao.com/x"}}) {
            save(admin, "/api/admin/themanly/shop", shopWith(v + 1, bad[0], bad[1])).andExpect(status().isBadRequest());
        }
        // 브레이크 타임은 없앨 수 있다
        save(admin, "/api/admin/themanly/shop", shopWith(v + 1, "breakTime", " "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shop.breakTime").doesNotExist());
    }

    @Test
    @DisplayName("렌탈 안내 — 처음 값(문단 넷 · 단계 다섯)이 나가고, 고친 대로 저장된다. 빈 문단 · 이름 없는 단계는 거절")
    void guide() throws Exception {
        mockMvc.perform(get("/api/themanly/guide").header("Origin", THEMANLY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guide.notices.length()").value(4))
                .andExpect(jsonPath("$.guide.steps.length()").value(5))
                .andExpect(jsonPath("$.guide.steps[4].body").doesNotExist());
        int v = version("/api/themanly/guide");
        String body = """
                {"version":%d,"guide":{"notices":[%s],"steps":[{"title":"%s","body":" "}],"bookingNote":""}}""";

        save(buyer, "/api/admin/themanly/guide", body.formatted(v, "\"글\"", "수령")).andExpect(status().isForbidden());
        save(admin, "/api/admin/themanly/guide", body.formatted(v, "\"  \"", "수령")).andExpect(status().isBadRequest());
        save(admin, "/api/admin/themanly/guide", body.formatted(v, "\"글\"", " ")).andExpect(status().isBadRequest());
        save(admin, "/api/admin/themanly/guide", body.formatted(v, "\" **2만원** 입니다. \"", "수령"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guide.notices[0]").value("**2만원** 입니다."))
                .andExpect(jsonPath("$.guide.steps[0].body").doesNotExist())
                .andExpect(jsonPath("$.guide.bookingNote").doesNotExist());
        mockMvc.perform(get("/api/admin/themanly/guide").cookie(admin)).andExpect(jsonPath("$.version").value(v + 1));
    }

    @Test
    @DisplayName("메인 — 처음엔 모두 비어 있고, 올린 영상 · 유튜브 · 비메오 · mp4 주소만 저장된다. 비우면 null")
    void home() throws Exception {
        mockMvc.perform(get("/api/themanly/home").header("Origin", THEMANLY))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                .andExpect(jsonPath("$.home.heroVideo").doesNotExist())
                .andExpect(jsonPath("$.home.bodyArrows").value(true));
        int v = version("/api/themanly/home");
        String body = """
                {"version":%d,"home":{"heroVideo":"%s","heroImage":"","bodiesImage":"%s","suitsImage":null,"bodyArrows":false,"shopImage":null}}""";
        String photo = "https://api.leoneferito.kr/media/a.webp";

        save(buyer, "/api/admin/themanly/home", body.formatted(v, "", photo)).andExpect(status().isForbidden());
        for (String bad : new String[] {"javascript:alert(1)", "http://youtu.be/dQw4w9WgXcQ", "https://www.instagram.com/reel/abc/",
                "https://evil.example/youtube.com/x", "https://example.com/page?file=a.mp4"}) {
            save(admin, "/api/admin/themanly/home", body.formatted(v, bad, photo)).andExpect(status().isBadRequest());
        }
        save(admin, "/api/admin/themanly/home", body.formatted(v, "", "javascript:alert(1)")).andExpect(status().isBadRequest());

        for (String good : new String[] {"/media/2026-12-23/a.mp4", "https://api.leoneferito.kr/media/2026-12-23/a.webm",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ?si=x",
                "https://player.vimeo.com/video/76979871", "https://cdn.example.com/a.MP4?token=1"}) {
            save(admin, "/api/admin/themanly/home", body.formatted(v, " " + good + " ", photo))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.home.heroVideo").value(good))
                    .andExpect(jsonPath("$.version").value(++v));
        }
        mockMvc.perform(get("/api/themanly/home"))
                .andExpect(jsonPath("$.home.bodiesImage").value(photo))
                .andExpect(jsonPath("$.home.heroImage").doesNotExist())
                .andExpect(jsonPath("$.home.bodyArrows").value(false));
        save(admin, "/api/admin/themanly/home", body.formatted(v - 1, "", photo)).andExpect(status().isConflict());
        save(admin, "/api/admin/themanly/home", body.formatted(v, "", photo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.home.heroVideo").doesNotExist());
    }
}
