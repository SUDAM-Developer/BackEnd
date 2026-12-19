package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.tutoring.dto.request.TutoringSettingsUpdateRequest;
import com.sudam.domain.tutoring.dto.response.TutoringSettingsResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공유 설정 수정 (7.2.2). 근황 빈도 · 학생 숙제 알림 · 미입금 알림 중 보낸 값만 바꾼다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringSettingService {

    private final TutoringRepository tutoringRepository;
    private final TutoringSettingRepository tutoringSettingRepository;
    private final ParticipantRepository participantRepository;

    /***
     * 함수 기능: 공유 설정을 바꾼다. presetType은 처음 판정한 값 그대로 둔다.
     * @throws TutoringException 과외 없음(404_2) · 학생 번호 없이 숙제 알림 켬(400_8) · 종료(409_2)
     */
    @Transactional
    public TutoringSettingsResponse update(Long teacherId, Long tutoringId, TutoringSettingsUpdateRequest request) {
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new TutoringException(TutoringErrorCode.TUTORING_NOT_FOUND));
        if (tutoring.getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }
        TutoringSetting setting = tutoringSettingRepository.findById(tutoringId)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));

        // 학생 번호가 없으면 숙제 알림을 켤 수 없다 (화면은 토글 대신 '학생 초대 전').
        if (Boolean.TRUE.equals(request.homeworkNotifyEnabled()) && !hasStudentPhone(tutoringId)) {
            throw new TutoringException(TutoringErrorCode.STUDENT_PHONE_REQUIRED);
        }

        setting.change(setting.getPresetType(),
                request.parentUpdateFrequency() != null ? request.parentUpdateFrequency()
                        : setting.getParentUpdateFrequency(),
                request.homeworkNotifyEnabled() != null ? request.homeworkNotifyEnabled()
                        : setting.isHomeworkNotifyEnabled(),
                request.unpaidReminderEnabled() != null ? request.unpaidReminderEnabled()
                        : setting.isUnpaidReminderEnabled());
        // 응답의 updatedAt이 바뀐 시각이 되도록 먼저 반영한다.
        tutoringSettingRepository.flush();
        log.info("[과외 설정 변경] tutoringId={}", tutoringId);
        return TutoringSettingsResponse.from(setting);
    }

    private boolean hasStudentPhone(Long tutoringId) {
        return participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(tutoringId).stream()
                .anyMatch(participant -> participant.getRole() == ParticipantRole.STUDENT
                        && participant.getPhone() != null);
    }
}
