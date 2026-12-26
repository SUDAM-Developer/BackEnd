package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.report.service.ReportSendService;
import com.sudam.domain.session.service.SessionTimeChangeService;
import com.sudam.domain.share.dto.request.KakaoShareWebhookRequest;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ShareWebhookService 카카오톡 공유 웹훅 수신")
class ShareWebhookServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 21, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
    private static final String ADMIN_KEY = "admin-key";
    private static final String AUTHORIZATION = "KakaoAK " + ADMIN_KEY;
    private static final Long SHARE_ID = 501L;
    private static final Long REPORT_ID = 21L;
    private static final KakaoShareWebhookRequest REQUEST =
            new KakaoShareWebhookRequest("DirectChat", "hash-chat-1", SHARE_ID);

    @Mock private LinkShareRepository linkShareRepository;
    @Mock private ReportSendService reportSendService;
    @Mock private SessionTimeChangeService timeChangeService;

    private ShareWebhookService shareWebhookService;

    @BeforeEach
    void setUp() {
        shareWebhookService = new ShareWebhookService(linkShareRepository, reportSendService, timeChangeService, CLOCK,
                ADMIN_KEY);
    }

    @Test
    @DisplayName("올바른 어드민 키와 있는 shareId면 그 공유를 SENT · WEBHOOK으로 바꾼다")
    void 웹훅_수신() {
        // given
        LinkShare share = lessonUpdateShare();
        given(linkShareRepository.findById(SHARE_ID)).willReturn(Optional.of(share));

        // when
        shareWebhookService.receive(AUTHORIZATION, REQUEST);

        // then
        assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
        assertThat(share.getSentVia()).isEqualTo(ShareSentVia.WEBHOOK);
        assertThat(share.getSentAt()).isEqualTo(NOW);
        assertThat(share.getChatType()).isEqualTo("DirectChat");
        // 정산 리포트가 아닌 공유는 원인 데이터를 바꾸지 않는다.
        then(reportSendService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("정산 리포트 공유의 웹훅이면 공유를 SENT로 바꾸고 그 리포트도 SENT로 바꾼다")
    void 정산_리포트_웹훅_수신() {
        // given
        LinkShare share = share(ShareKind.SETTLEMENT_REPORT, ShareSourceType.REPORT, REPORT_ID);
        given(linkShareRepository.findById(SHARE_ID)).willReturn(Optional.of(share));

        // when
        shareWebhookService.receive(AUTHORIZATION, REQUEST);

        // then
        assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
        then(reportSendService).should().markSentByWebhook(REPORT_ID, NOW);
    }

    @Test
    @DisplayName("시간 변경 공유의 웹훅이면 공유를 SENT로 바꾸고 그 시간 변경을 회차에 반영한다")
    void 시간_변경_웹훅_수신() {
        // given
        LinkShare share = share(ShareKind.TIME_CHANGE, ShareSourceType.TIME_CHANGE, 31L);
        given(linkShareRepository.findById(SHARE_ID)).willReturn(Optional.of(share));

        // when
        shareWebhookService.receive(AUTHORIZATION, REQUEST);

        // then
        assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
        then(timeChangeService).should().applyBySent(31L);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"KakaoAK wrong", ADMIN_KEY, "Bearer " + ADMIN_KEY})
    @DisplayName("Authorization이 없거나 KakaoAK {어드민 키}와 다르면 SHARE401_1이고 조회하지 않는다")
    void 어드민_키_불일치(String authorization) {
        // when & then
        assertErrorCode(() -> shareWebhookService.receive(authorization, REQUEST), "SHARE401_1");
        then(linkShareRepository).should(never()).findById(any());
    }

    @Test
    @DisplayName("서버의 어드민 키 설정이 비어 있으면 'KakaoAK '만 보내도 SHARE401_1이다")
    void 빈_어드민_키_설정() {
        // given
        ShareWebhookService noKeyService = new ShareWebhookService(linkShareRepository, reportSendService,
                timeChangeService, CLOCK, "");

        // when & then
        assertErrorCode(() -> noKeyService.receive("KakaoAK ", REQUEST), "SHARE401_1");
        then(linkShareRepository).should(never()).findById(any());
    }

    @Test
    @DisplayName("shareId가 없으면 예외 없이 끝나고 조회하지 않는다")
    void shareId_없음() {
        // when & then
        assertThatCode(() -> shareWebhookService.receive(AUTHORIZATION,
                new KakaoShareWebhookRequest("DirectChat", "hash-chat-1", null))).doesNotThrowAnyException();
        then(linkShareRepository).should(never()).findById(any());
    }

    @Test
    @DisplayName("없는 공유 기록이면 예외 없이 끝난다")
    void 없는_공유_기록() {
        // given
        given(linkShareRepository.findById(SHARE_ID)).willReturn(Optional.empty());

        // when & then
        assertThatCode(() -> shareWebhookService.receive(AUTHORIZATION, REQUEST)).doesNotThrowAnyException();
    }

    private LinkShare lessonUpdateShare() {
        return share(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L);
    }

    private LinkShare share(ShareKind kind, ShareSourceType sourceType, Long sourceId) {
        TeacherProfile teacher = TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null);
        Tutoring tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build();
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        return LinkShare.request(parent, kind, sourceType, sourceId, NOW.minusMinutes(5));
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }
}
