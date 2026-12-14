package com.sudam.domain.share.entity;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LinkShare 보냄 상태 변경")
class LinkShareTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 21, 0);
    private static final Long SESSION_ID = 301L;
    private static final String CHAT_TYPE = "DirectChat";
    private static final String HASH_CHAT_ID = "hash-chat-1";

    private Participant parent;

    @BeforeEach
    void setUp() {
        TeacherProfile teacher = TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null);
        Tutoring tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build();
        parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
    }

    @Nested
    @DisplayName("선생님 [보냈어요]")
    class MarkSentByTeacher {

        @Test
        @DisplayName("REQUESTED인 근황 공유는 SENT · MANUAL과 보낸 시각이 남는다")
        void 요청_공유_보냄() {
            // given
            LinkShare share = lessonUpdateShare();

            // when
            share.markSentByTeacher(NOW);

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentVia()).isEqualTo(ShareSentVia.MANUAL);
            assertThat(share.getSentAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("이미 SENT인 공유를 다시 처리하면 처음 보낸 시각이 그대로다")
        void 이미_보낸_공유() {
            // given
            LinkShare share = lessonUpdateShare();
            share.markSentByTeacher(NOW);

            // when
            share.markSentByTeacher(NOW.plusHours(1));

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("보내지 않기로 정리된(DISMISSED) 공유면 SHARE409_4")
        void 정리된_공유() {
            // given
            LinkShare share = lessonUpdateShare();
            // DISMISSED는 레포지토리 bulk UPDATE로만 생기므로 상태를 직접 넣는다.
            ReflectionTestUtils.setField(share, "status", ShareStatus.DISMISSED);

            // when & then
            assertErrorCode(() -> share.markSentByTeacher(NOW), "SHARE409_4");
        }

        @ParameterizedTest
        @EnumSource(value = ShareKind.class, names = {"SETTLEMENT_REPORT", "PAYMENT_RESEND", "TIME_CHANGE"})
        @DisplayName("확인 API가 따로 있는 종류면 SHARE400_3이고 REQUESTED 그대로다")
        void 확인_API가_있는_종류(ShareKind kind) {
            // given
            LinkShare share = LinkShare.request(parent, kind, null, null, NOW.minusMinutes(5));

            // when & then
            assertErrorCode(() -> share.markSentByTeacher(NOW), "SHARE400_3");
            assertThat(share.getStatus()).isEqualTo(ShareStatus.REQUESTED);
        }

        @Test
        @DisplayName("서버가 남긴 초대 수락 기록(VIEWED)은 상태보다 종류를 먼저 봐서 SHARE400_3")
        void 초대_수락_기록() {
            // given
            LinkShare share = LinkShare.inviteAccepted(parent, NOW.minusDays(1));

            // when & then
            assertErrorCode(() -> share.markSentByTeacher(NOW), "SHARE400_3");
        }
    }

    @Nested
    @DisplayName("카카오톡 공유 웹훅")
    class MarkSentByWebhook {

        @Test
        @DisplayName("REQUESTED인 근황 공유는 SENT · WEBHOOK과 보낸 시각 · 채팅방 정보가 남는다")
        void 요청_공유_웹훅() {
            // given
            LinkShare share = lessonUpdateShare();

            // when
            share.markSentByWebhook(CHAT_TYPE, HASH_CHAT_ID, NOW);

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentVia()).isEqualTo(ShareSentVia.WEBHOOK);
            assertThat(share.getSentAt()).isEqualTo(NOW);
            assertThat(share.getChatType()).isEqualTo(CHAT_TYPE);
            assertThat(share.getHashChatId()).isEqualTo(HASH_CHAT_ID);
        }

        @Test
        @DisplayName("[보냈어요]로 이미 SENT인 공유는 MANUAL · 처음 보낸 시각을 두고 채팅방 정보만 채운다")
        void 이미_보낸_공유_웹훅() {
            // given
            LinkShare share = lessonUpdateShare();
            share.markSentByTeacher(NOW);

            // when
            share.markSentByWebhook(CHAT_TYPE, HASH_CHAT_ID, NOW.plusHours(1));

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentVia()).isEqualTo(ShareSentVia.MANUAL);
            assertThat(share.getSentAt()).isEqualTo(NOW);
            assertThat(share.getChatType()).isEqualTo(CHAT_TYPE);
            assertThat(share.getHashChatId()).isEqualTo(HASH_CHAT_ID);
        }

        @Test
        @DisplayName("DISMISSED 공유도 실제로 전달됐으므로 SENT · WEBHOOK이 된다")
        void 정리된_공유_웹훅() {
            // given
            LinkShare share = lessonUpdateShare();
            // DISMISSED는 레포지토리 bulk UPDATE로만 생기므로 상태를 직접 넣는다.
            ReflectionTestUtils.setField(share, "status", ShareStatus.DISMISSED);

            // when
            share.markSentByWebhook(CHAT_TYPE, HASH_CHAT_ID, NOW);

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.SENT);
            assertThat(share.getSentVia()).isEqualTo(ShareSentVia.WEBHOOK);
            assertThat(share.getSentAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("서버가 남긴 초대 수락 기록(VIEWED)은 바꾸지 않는다")
        void 초대_수락_기록_웹훅() {
            // given
            LinkShare share = LinkShare.inviteAccepted(parent, NOW.minusDays(1));

            // when
            share.markSentByWebhook(CHAT_TYPE, HASH_CHAT_ID, NOW);

            // then
            assertThat(share.getStatus()).isEqualTo(ShareStatus.VIEWED);
            assertThat(share.getChatType()).isNull();
        }
    }

    private LinkShare lessonUpdateShare() {
        return LinkShare.request(parent, ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, SESSION_ID,
                NOW.minusMinutes(5));
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }
}
