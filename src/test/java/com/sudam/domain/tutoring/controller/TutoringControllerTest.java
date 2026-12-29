package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.service.TutoringEndService;
import com.sudam.domain.tutoring.dto.response.TutoringEndResponse;
import com.sudam.domain.tutoring.service.TutoringSettingService;
import com.sudam.domain.tutoring.service.TutoringPolicyService;
import com.sudam.domain.tutoring.dto.response.TutoringSettingsResponse;
import com.sudam.domain.tutoring.dto.response.TuitionChangeResponse;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.dto.response.TutoringCreateResponse;
import com.sudam.domain.tutoring.dto.response.TutoringListResponse;
import com.sudam.domain.tutoring.enums.PresetType;
import com.sudam.domain.tutoring.enums.TutoringListStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.service.LastAccountService;
import com.sudam.domain.tutoring.service.TutoringCreateService;
import com.sudam.domain.tutoring.service.TutoringListService;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.tutoring.dto.response.TutoringDetailResponse;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.ReceiveStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.service.TutoringDetailService;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.idempotency.InMemoryIdempotencyStore;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TutoringController.class)
@Import(TutoringControllerTest.TestSecurityConfig.class)
@DisplayName("TutoringController 요청 바인딩 · 검증 · 응답 형식")
class TutoringControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/tutorings";
    private static final String LAST_ACCOUNT_URL = "/api/v1/tutorings/last-account";
    private static final String KEY = "11111111-1111-4111-8111-111111111111";
    private static final String VALID_PARENTS = "[{\"phone\": \"010-1234-5678\"}]";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InMemoryIdempotencyStore idempotencyStore;

    @MockitoBean
    private TutoringCreateService tutoringCreateService;

    @MockitoBean
    private LastAccountService lastAccountService;

    @MockitoBean
    private TutoringListService tutoringListService;

    @MockitoBean
    private TutoringDetailService tutoringDetailService;

    @MockitoBean
    private TutoringPolicyService tutoringPolicyService;

    @MockitoBean
    private TutoringSettingService tutoringSettingService;

    @MockitoBean
    private TutoringEndService tutoringEndService;

    @BeforeEach
    void clearStore() {
        idempotencyStore.clear();
    }

    @Test
    @DisplayName("정상 요청은 201 · TUTORING201_1과 tutoringId · isFirstTutoring · firstInvoice를 돌려준다")
    void 과외_만들기_201() throws Exception {
        // given
        given(tutoringCreateService.create(eq(TEACHER_ID), any(TutoringCreateRequest.class))).willReturn(response());

        // when & then
        mockMvc.perform(request(body(VALID_PARENTS, "110123456789")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING201_1"))
                .andExpect(jsonPath("$.result.tutoringId").value(5))
                .andExpect(jsonPath("$.result.isFirstTutoring").value(true))
                .andExpect(jsonPath("$.result.firstLesson.startTime").value("16:00"))
                .andExpect(jsonPath("$.result.firstInvoice.accountLast4").value("6789"));
    }

    @Test
    @DisplayName("멱등 키 헤더가 없으면 400 · IDEMPOTENCY400_1이고 서비스를 부르지 않는다")
    void 멱등_키_없으면_400() throws Exception {
        mockMvc.perform(post(URL).with(teacher()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(VALID_PARENTS, "110123456789")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY400_1"));

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("같은 멱등 키 · 같은 본문으로 두 번 보내면 한 번만 만들고 두 번째는 첫 201 응답을 재현한다")
    void 같은_키_두_번은_한_번만_생성() throws Exception {
        // given
        given(tutoringCreateService.create(eq(TEACHER_ID), any(TutoringCreateRequest.class))).willReturn(response());

        // when
        mockMvc.perform(request(body(VALID_PARENTS, "110123456789"))).andExpect(status().isCreated());

        // then
        mockMvc.perform(request(body(VALID_PARENTS, "110123456789")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.code").value("TUTORING201_1"))
                .andExpect(jsonPath("$.result.tutoringId").value(5));

        verify(tutoringCreateService, times(1)).create(eq(TEACHER_ID), any(TutoringCreateRequest.class));
    }

    @Test
    @DisplayName("학부모가 3명이면 COMMON400이고 result에 invite.parents 메시지가 담긴다")
    void 학부모_3명_검증_실패() throws Exception {
        // given
        String threeParents = "[{\"phone\": \"010-1234-5678\"}, {\"phone\": \"010-1234-5679\"}, {\"phone\": \"010-1234-5670\"}]";

        // when & then
        mockMvc.perform(request(body(threeParents, "110123456789")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['invite.parents']").value("학부모는 1~2명까지 초대할 수 있습니다."));

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("계좌번호가 9자리면 COMMON400이고 account.accountNumber 메시지가 담긴다")
    void 계좌번호_9자리_검증_실패() throws Exception {
        mockMvc.perform(request(body(VALID_PARENTS, "123456789")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['account.accountNumber']").value("계좌번호를 확인해 주세요."));

        verifyNoInteractions(tutoringCreateService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab1", "02", "0200"})
    @DisplayName("은행 코드가 숫자 3자리가 아니면 COMMON400이고 account.bankCode 메시지가 담긴다")
    void 은행_코드_형식_검증_실패(String bankCode) throws Exception {
        String json = body(VALID_PARENTS, "110123456789")
                .replace("\"account\": {", "\"account\": {\"bankCode\": \"" + bankCode + "\", ");

        mockMvc.perform(request(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['account.bankCode']").value("은행 코드는 숫자 3자리로 입력해 주세요."));

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("예금주가 공백뿐이면 COMMON400이고 account.accountHolder 메시지가 담긴다")
    void 예금주_공백_검증_실패() throws Exception {
        mockMvc.perform(request(body(VALID_PARENTS, "110123456789").replace("\"Kim\"", "\"   \"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['account.accountHolder']").value("예금주를 입력해 주세요."));

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("학생 이름 · 예금주의 이모지는 COMMON400이고 result에 각 필드 메시지가 담긴다")
    void 이름_이모지_400() throws Exception {
        // given
        String json = body(VALID_PARENTS, "110123456789").replace("\"name\": \"Seoa\"", "\"name\": \"서아😀\"")
                .replaceFirst("\"accountHolder\": \"[^\"]*\"", "\"accountHolder\": \"한서윤⭐\"");

        // when & then
        mockMvc.perform(request(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['student.name']").value("학생 이름에는 이모지를 쓸 수 없습니다."))
                .andExpect(jsonPath("$.result['account.accountHolder']").value("예금주에는 이모지를 쓸 수 없습니다."));
        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("학부모 번호가 011로 시작하면 COMMON400이고 학부모 번호 메시지가 담긴다")
    void 학부모_번호_011_검증_실패() throws Exception {
        mockMvc.perform(request(body("[{\"phone\": \"011-1234-5678\"}]", "110123456789")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['invite.parents[0].phone']").value("학부모 번호를 확인해 주세요."));

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("인증 없이 요청하면 401이다")
    void 미인증_401() throws Exception {
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON)
                        .content(body(VALID_PARENTS, "110123456789")))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tutoringCreateService);
    }

    @Test
    @DisplayName("지난 과외 계좌는 200 · TUTORING200_1과 계좌 필드를 돌려준다")
    void 지난_계좌_200() throws Exception {
        // given
        given(lastAccountService.find(TEACHER_ID)).willReturn(new LastAccountResponse(
                new LastAccountResponse.Account("004", "국민", "110123456789", "한서윤", 145L)));

        // when & then
        mockMvc.perform(get(LAST_ACCOUNT_URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_1"))
                .andExpect(jsonPath("$.result.account.bankCode").value("004"))
                .andExpect(jsonPath("$.result.account.bankName").value("국민"))
                .andExpect(jsonPath("$.result.account.accountNumber").value("110123456789"))
                .andExpect(jsonPath("$.result.account.accountHolder").value("한서윤"))
                .andExpect(jsonPath("$.result.account.fromTutoringId").value(145));
    }

    @Test
    @DisplayName("과외가 없으면 account 키는 남고 값은 null이다")
    void 과외_없으면_account_null() throws Exception {
        // given
        given(lastAccountService.find(TEACHER_ID)).willReturn(LastAccountResponse.empty());

        // when & then
        mockMvc.perform(get(LAST_ACCOUNT_URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TUTORING200_1"))
                .andExpect(jsonPath("$.result", hasKey("account")))
                .andExpect(jsonPath("$.result.account").value(nullValue()));
    }

    @Test
    @DisplayName("지난 과외 계좌도 인증 없이 요청하면 401이다")
    void 지난_계좌_미인증_401() throws Exception {
        mockMvc.perform(get(LAST_ACCOUNT_URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(lastAccountService);
    }

    @Test
    @DisplayName("학생 목록은 200 · TUTORING200_2와 카드 필드를 돌려준다 (시각은 HH:mm)")
    void 학생_목록_200() throws Exception {
        // given
        given(tutoringListService.find(TEACHER_ID, TutoringListStatus.ACTIVE)).willReturn(new TutoringListResponse(2,
                List.of(new TutoringListResponse.Item(31L, "윤서아", "영어", 10, "고1", TutoringStatus.ACTIVE,
                        List.of(new TutoringListResponse.ScheduleItem(1, LocalTime.of(18, 0), LocalTime.of(19, 30))),
                        new TutoringListResponse.CycleItem(1, 7, 8),
                        TutoringListResponse.ParentStatus.ACCEPTED))));

        // when & then
        mockMvc.perform(get(URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_2"))
                .andExpect(jsonPath("$.result.activeCount").value(2))
                .andExpect(jsonPath("$.result.items[0].tutoringId").value(31))
                .andExpect(jsonPath("$.result.items[0].gradeLabel").value("고1"))
                .andExpect(jsonPath("$.result.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.result.items[0].schedules[0].dayOfWeek").value(1))
                .andExpect(jsonPath("$.result.items[0].schedules[0].startTime").value("18:00"))
                .andExpect(jsonPath("$.result.items[0].schedules[0].endTime").value("19:30"))
                .andExpect(jsonPath("$.result.items[0].cycle.recognizedCount").value(7))
                .andExpect(jsonPath("$.result.items[0].cycle.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.items[0].parentStatus").value("ACCEPTED"));
    }

    @Test
    @DisplayName("status를 생략하면 ACTIVE로 조회한다")
    void 학생_목록_기본은_ACTIVE() throws Exception {
        // given
        given(tutoringListService.find(eq(TEACHER_ID), any())).willReturn(new TutoringListResponse(0, List.of()));

        // when
        mockMvc.perform(get(URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.items").isEmpty());

        // then
        verify(tutoringListService).find(TEACHER_ID, TutoringListStatus.ACTIVE);
    }

    @Test
    @DisplayName("status=ENDED면 ENDED로 조회한다")
    void 학생_목록_ENDED() throws Exception {
        // given
        given(tutoringListService.find(eq(TEACHER_ID), any())).willReturn(new TutoringListResponse(0, List.of()));

        // when
        mockMvc.perform(get(URL).param("status", "ENDED").with(teacher()))
                .andExpect(status().isOk());

        // then
        verify(tutoringListService).find(TEACHER_ID, TutoringListStatus.ENDED);
    }

    @ParameterizedTest(name = "status={0}")
    @ValueSource(strings = {"FOO", "active"})
    @DisplayName("잘못된 status는 400이고 result에 status 키가 담긴다")
    void 학생_목록_잘못된_status_400(String status) throws Exception {
        mockMvc.perform(get(URL).param("status", status).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result", hasKey("status")));

        verifyNoInteractions(tutoringListService);
    }

    @Test
    @DisplayName("학생 상세는 200 · TUTORING200_5와 카드별 필드를 돌려준다 (시각은 HH:mm)")
    void 학생_상세_200() throws Exception {
        // given
        given(tutoringDetailService.get(TEACHER_ID, 31L)).willReturn(detail());

        // when & then
        mockMvc.perform(get(URL + "/31").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_5"))
                .andExpect(jsonPath("$.result.tutoringId").value(31))
                .andExpect(jsonPath("$.result.student.gradeLabel").value("고1"))
                .andExpect(jsonPath("$.result.cycle.recognizedCount").value(5))
                .andExpect(jsonPath("$.result.currentPolicy.unitPrice").value(45000))
                .andExpect(jsonPath("$.result.currentPolicy.account.accountNumber").value("12345678901492"))
                .andExpect(jsonPath("$.result.textbooks[0].lastPosition").value(6))
                .andExpect(jsonPath("$.result", hasKey("curriculum")))
                .andExpect(jsonPath("$.result.curriculum").value(nullValue()))
                .andExpect(jsonPath("$.result.settings.parentUpdateFrequency").value("EVERY_SESSION"))
                .andExpect(jsonPath("$.result.receivers[0].receiveStatus").value("LINK"))
                .andExpect(jsonPath("$.result.receivers[0].phone").doesNotExist())
                .andExpect(jsonPath("$.result.schedules[0].startTime").value("18:00"))
                .andExpect(jsonPath("$.result.upcoming.nextLesson.startTime").value("18:00"))
                .andExpect(jsonPath("$.result.upcoming.nextLesson.endTime").value("19:30"))
                .andExpect(jsonPath("$.result.upcoming.makeup.selectedStartTime").value("20:00"))
                .andExpect(jsonPath("$.result.upcoming.makeup.isCandidatesShared").value(true));
    }

    @Test
    @DisplayName("학생 상세 — 없거나 남의 과외면 404 · TUTORING404_2다")
    void 학생_상세_404() throws Exception {
        // given
        given(tutoringDetailService.get(TEACHER_ID, 99L))
                .willThrow(new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));

        // when & then
        mockMvc.perform(get(URL + "/99").with(teacher()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TUTORING404_2"));
    }

    @Test
    @DisplayName("학생 상세 — tutoringId가 숫자가 아니면 400 · COMMON400이다")
    void 학생_상세_잘못된_id_400() throws Exception {
        mockMvc.perform(get(URL + "/abc").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));

        verifyNoInteractions(tutoringDetailService);
    }

    @Test
    @DisplayName("학생 상세도 인증 없이 요청하면 401이다")
    void 학생_상세_미인증_401() throws Exception {
        mockMvc.perform(get(URL + "/31"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tutoringDetailService);
    }

    private static TutoringDetailResponse detail() {
        return new TutoringDetailResponse(31L, TutoringStatus.ACTIVE, null,
                new TutoringDetailResponse.Student("윤서아", 10, "고1", null, "영어", false),
                new TutoringDetailResponse.CycleItem(2, 5, 8),
                new TutoringDetailResponse.Policy(77L, 8, PaymentTiming.PREPAID, 360_000, 45_000, false,
                        new TutoringDetailResponse.Account("004", "국민", "12345678901492", "한서윤")),
                null, List.of(),
                List.of(new TutoringDetailResponse.TextbookItem(210L, "수능특강 영어", ProgressUnit.CUSTOM, "강", 6,
                        false)),
                null, new TutoringDetailResponse.CurriculumDraft(12L),
                new TutoringDetailResponse.Settings(ParentUpdateFrequency.EVERY_SESSION, true, false,
                        PresetType.THOROUGH),
                List.of(new TutoringDetailResponse.Receiver(140L, ParticipantRole.PARENT, ParticipantLabel.MOTHER,
                        ReceiveStatus.LINK)),
                List.of(new TutoringDetailResponse.Schedule(7L, 1, LocalTime.of(18, 0), LocalTime.of(19, 30))),
                new TutoringDetailResponse.Upcoming(
                        new TutoringDetailResponse.NextLesson(LocalDate.of(2026, 12, 16), LocalTime.of(18, 0),
                                LocalTime.of(19, 30), SessionType.REGULAR, false),
                        new TutoringDetailResponse.Makeup(501L, MakeupRequestStatus.SELECTED,
                                LocalDate.of(2026, 12, 18), LocalTime.of(20, 0), true)),
                new TutoringDetailResponse.EndPreview(5, 8, 45_000, PaymentTiming.PREPAID, 360_000, 135_000, true));
    }

    @Test
    @DisplayName("학생 목록도 인증 없이 요청하면 401이다")
    void 학생_목록_미인증_401() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(tutoringListService);
    }

    private static MockHttpServletRequestBuilder request(String json) {
        return post(URL).with(teacher()).header("Idempotency-Key", KEY)
                .contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static String body(String parentsJson, String accountNumber) {
        return """
                {
                  "preset": {"skipped": true},
                  "student": {"name": "Seoa", "gradeLevel": 3, "subjects": ["MATH"]},
                  "textbooks": [{"name": "Book", "progressUnit": "PAGE"}],
                  "schedules": [{"dayOfWeek": 1, "startTime": "16:00", "endTime": "17:00"}],
                  "policy": {"settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 360000},
                  "account": {"bankName": "Bank", "accountNumber": "%s", "accountHolder": "Kim"},
                  "settings": {"parentUpdateFrequency": "EVERY_SESSION", "homeworkNotifyEnabled": true},
                  "invite": {"parents": %s}
                }
                """.formatted(accountNumber, parentsJson);
    }

    private static TutoringCreateResponse response() {
        return TutoringCreateResponse.builder()
                .tutoringId(5L)
                .cycleId(6L)
                .presetType(PresetType.SIMPLE)
                .isFirstTutoring(true)
                .firstLesson(new TutoringCreateResponse.FirstLesson(LocalDate.of(2026, 11, 30), 1, LocalTime.of(16, 0)))
                .participants(List.of(new TutoringCreateResponse.ParticipantItem(31L, ParticipantRole.PARENT,
                        ParticipantLabel.GUARDIAN, "https://sudam.app/p/x")))
                .hasPlan(false)
                .firstInvoice(TutoringCreateResponse.FirstInvoice.builder()
                        .invoiceId(10L)
                        .invoiceName("첫 8회차")
                        .amount(360_000)
                        .bankCode("088")
                        .bankName("Bank")
                        .accountLast4("6789")
                        .accountHolder("Kim")
                        .build())
                .studentInviteQueued(false)
                .build();
    }

    @Test
    @DisplayName("수업료 바꾸기는 201 · TUTORING201_3이고, 범위 밖 금액은 400, 같은 금액은 TUTORING400_7이다")
    void 수업료_바꾸기() throws Exception {
        // given
        given(tutoringPolicyService.changeTuition(TEACHER_ID, 31L, 380_000)).willReturn(new TuitionChangeResponse(
                90L, 3, java.time.LocalDate.of(2026, 12, 21), 380_000, 360_000, 47_500, false));
        given(tutoringPolicyService.changeTuition(TEACHER_ID, 31L, 360_000))
                .willThrow(new TutoringException(TutoringErrorCode.SAME_TUITION_FEE));

        // when & then
        mockMvc.perform(post("/api/v1/tutorings/31/policies").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tuitionFee\":380000}").with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("TUTORING201_3"))
                .andExpect(jsonPath("$.result.effectiveCycleNo").value(3))
                .andExpect(jsonPath("$.result.effectiveFromDate").value("2026-12-21"))
                .andExpect(jsonPath("$.result.previousTuitionFee").value(360_000))
                .andExpect(jsonPath("$.result.overwritten").value(false));
        mockMvc.perform(post("/api/v1/tutorings/31/policies").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tuitionFee\":9000}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.tuitionFee").exists());
        mockMvc.perform(post("/api/v1/tutorings/31/policies").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tuitionFee\":360000}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("TUTORING400_7"));
    }

    @Test
    @DisplayName("공유 설정 바꾸기는 TUTORING200_7이고, 아무 키도 없으면 400이다")
    void 공유_설정_바꾸기() throws Exception {
        // given
        given(tutoringSettingService.update(eq(TEACHER_ID), eq(31L), any())).willReturn(
                new TutoringSettingsResponse(ParentUpdateFrequency.AT_SETTLEMENT, true, true, PresetType.THOROUGH,
                        java.time.LocalDateTime.of(2026, 12, 14, 15, 0)));

        // when & then
        mockMvc.perform(patch("/api/v1/tutorings/31/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unpaidReminderEnabled\":true}").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TUTORING200_7"))
                .andExpect(jsonPath("$.result.parentUpdateFrequency").value("AT_SETTLEMENT"))
                .andExpect(jsonPath("$.result.presetType").value("THOROUGH"));
        mockMvc.perform(patch("/api/v1/tutorings/31/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.anyField").exists());
    }

    @Test
    @DisplayName("수업 종료는 TUTORING200_8이고, createFinalReport가 없으면 400, 이미 종료면 409")
    void 수업_종료() throws Exception {
        // given
        given(tutoringEndService.end(TEACHER_ID, 31L, true)).willReturn(new TutoringEndResponse(31L,
                TutoringStatus.ENDED, java.time.LocalDateTime.of(2026, 12, 14, 20, 0),
                java.time.LocalDateTime.of(2027, 1, 13, 20, 0),
                new TutoringEndResponse.Settlement(5, 430L,
                        new TutoringEndResponse.InvoiceItem(520L, "마지막 정산", 225_000), 0)));
        given(tutoringEndService.end(TEACHER_ID, 32L, false))
                .willThrow(new TutoringException(TutoringErrorCode.TUTORING_ENDED));

        // when & then
        mockMvc.perform(post("/api/v1/tutorings/31/end").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"createFinalReport\":true}").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TUTORING200_8"))
                .andExpect(jsonPath("$.result.status").value("ENDED"))
                .andExpect(jsonPath("$.result.settlement.invoice.invoiceName").value("마지막 정산"))
                .andExpect(jsonPath("$.result.settlement.reportId").value(430));
        mockMvc.perform(post("/api/v1/tutorings/31/end").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.createFinalReport").exists());
        mockMvc.perform(post("/api/v1/tutorings/32/end").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"createFinalReport\":false}").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TUTORING409_2"));
    }

    // 운영 principal과 같은 CustomOAuth2User(userId, Role)를 SecurityContext에 넣는다 (security-convention.md).
    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(TEACHER_ID, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** 테스트용 보안 설정. 같은 규칙(csrf 끔 · STATELESS · 인증 필요)만 남기고 미인증은 401로 돌려준다. */
    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(e -> e.authenticationEntryPoint(
                            (req, res, ex) -> res.setStatus(HttpStatus.UNAUTHORIZED.value())))
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .build();
        }

        // 멱등 인터셉터가 WebMvcConfig에 등록돼 있어 슬라이스에도 저장소 빈이 필요하다.
        @Bean
        InMemoryIdempotencyStore idempotencyStore() {
            return new InMemoryIdempotencyStore();
        }
    }
}
