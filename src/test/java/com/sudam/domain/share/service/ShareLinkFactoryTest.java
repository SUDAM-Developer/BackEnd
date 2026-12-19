package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ShareLinkFactory 링크 화면 URL")
class ShareLinkFactoryTest {

    @Test
    @DisplayName("리포트 · 교육비 · 보강 화면은 /l/{token} 뒤에 화면 경로를 붙인다")
    void 화면별_URL() {
        // given
        ShareLinkFactory factory = new ShareLinkFactory("https://sudam.app");

        // when & then
        assertThat(factory.reportUrl("Ab-_9z", 21L)).isEqualTo("https://sudam.app/l/Ab-_9z/reports/21");
        assertThat(factory.invoiceUrl("Ab-_9z", 12L)).isEqualTo("https://sudam.app/l/Ab-_9z/invoices/12");
        assertThat(factory.makeupUrl("Ab-_9z", 41L)).isEqualTo("https://sudam.app/l/Ab-_9z/makeup-requests/41");
    }

    @Test
    @DisplayName("주소 끝에 '/'가 있어도 '//'가 생기지 않는다")
    void 끝_슬래시() {
        // given
        ShareLinkFactory factory = new ShareLinkFactory("https://sudam.app/");

        // when & then
        assertThat(factory.reportUrl("t", 1L)).isEqualTo("https://sudam.app/l/t/reports/1");
    }

    @Test
    @DisplayName("링크 루트는 /l/{token}이고 주소 끝 '/'가 있어도 '//'가 생기지 않는다")
    void 링크_루트_URL() {
        // given
        ShareLinkFactory factory = new ShareLinkFactory("https://sudam.app/");

        // when & then
        assertThat(factory.rootUrl("abc")).isEqualTo("https://sudam.app/l/abc");
    }

    @Test
    @DisplayName("참여자 링크 루트는 학생이면 /s/{token}, 학부모면 /l/{token}이다")
    void 역할별_링크_루트() {
        // given
        ShareLinkFactory factory = new ShareLinkFactory("https://sudam.app");
        Tutoring tutoring = Tutoring.builder().subjects(List.of(Subject.ENGLISH)).studentName("윤서아").build();
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        parent.issueLinkToken("parent-token", LocalDateTime.of(2026, 12, 1, 9, 0));
        Participant student = Participant.createStudent(tutoring, "01000000003");
        student.issueLinkToken("student-token", LocalDateTime.of(2026, 12, 1, 9, 0));

        // when & then
        assertThat(factory.rootUrl(parent)).isEqualTo("https://sudam.app/l/parent-token");
        assertThat(factory.rootUrl(student)).isEqualTo("https://sudam.app/s/student-token");
    }
}
