package com.sudam.domain.user.service;

import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 회원 탈퇴(1.2.3) 때 선생님의 과외 · 수업 기록 · 학부모 · 학생 연락처를 파기한다 (HI-FI T-39
 * '계정, 과외, 수업 기록이 모두 삭제되고 학부모 · 학생 링크는 바로 닫혀요. 학부모 · 학생 연락처도 즉시 파기합니다.').
 *
 * <p>과외 · 참여자는 ERD 공통 규칙대로 논리 삭제 + 개인정보 NULL로 파기한다. 과외 행은 회차 · 사이클 · 청구 · 리포트 ·
 * 공유 기록이 FK로 가리키고 있고, 모든 조회가 이미 deleted_at · removed_at을 거르기 때문이다.
 * 자유 입력 글이 들어 있는 행은 지우거나 비운다: 회차 기록 · 진도는 삭제, 리포트 코멘트 · 일정 메모는 NULL.
 *
 * <p>벌크 쿼리가 영속성 컨텍스트를 비우므로(clearAutomatically) 엔티티를 바꾸는 단계는 마지막에 다시 읽어서 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class WithdrawalDataPurger {

    private final TutoringRepository tutoringRepository;
    private final ParticipantRepository participantRepository;
    private final CalendarSubscriptionService calendarSubscriptionService;
    private final SessionRecordRepository sessionRecordRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final SettlementReportRepository settlementReportRepository;
    private final TeacherEventRepository teacherEventRepository;
    private final Clock clock;

    /***
     * 함수 기능: 선생님의 모든 과외 데이터를 파기한다. 회원 탈퇴 트랜잭션 안에서 부른다.
     * @param teacherId 탈퇴하는 선생님 (users.id = teacher_profiles.user_id)
     */
    public void purge(Long teacherId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Long> participantIds = participantRepository.findActiveIdsByTeacherId(teacherId);

        // 1. 학부모 캘린더 구독 주소 폐기. 링크 재발급 · 참여자 삭제와 같은 처리를 쓴다.
        participantIds.forEach(calendarSubscriptionService::revokeForParticipant);

        // 2. 수업 기록(관찰 메모 · 다음 숙제 · 진도)은 행째 지우고, 리포트 코멘트 · 일정 메모는 비운다.
        sessionProgressRepository.deleteAllByTeacherId(teacherId);
        sessionRecordRepository.deleteAllByTeacherId(teacherId);
        settlementReportRepository.clearCommentsByTeacherId(teacherId);
        teacherEventRepository.deleteAllByTeacherId(teacherId, now);

        // 3. 참여자 삭제: 링크 토큰 폐기 + 연락처 파기. 링크는 만료 유예(수업 종료의 30일) 없이 바로 닫힌다.
        participantRepository.findAllById(participantIds).forEach(participant -> participant.remove(now));

        // 4. 과외 논리 삭제 + 학생 이름 파기. 이후 학부모 링크 · 피드 · 선생님 화면 조회에서 모두 빠진다.
        tutoringRepository.findAllByTeacherIdAndDeletedAtIsNull(teacherId).forEach(tutoring -> tutoring.delete(now));
    }
}
