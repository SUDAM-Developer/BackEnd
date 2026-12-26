package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.dto.request.CurriculumEditRequest;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.entity.CurriculumStage;
import com.sudam.domain.curriculum.entity.CurriculumTextbook;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 커리큘럼 보기 · 고치기 (11.4.1 화면 · 11.4.2). 생성은 {@link CurriculumGenerationService}.
 * 과외를 만든 뒤(학생 상세)에도 고칠 수 있다 — 데모 기준 (사용자 결정 12-16). 고친 시각은 계획서 '수정했어요'에 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurriculumService {

    private final CurriculumRepository curriculumRepository;
    private final Clock clock;

    /***
     * 함수 기능: 커리큘럼 화면을 조회한다. 한 번도 생성에 성공하지 못한 커리큘럼은 없는 것으로 본다.
     * @throws CurriculumException 없거나 남의 것 (CURRICULUM404_1)
     */
    public CurriculumResponse get(Long teacherId, Long curriculumId) {
        return toResponse(findOwned(curriculumRepository.findById(curriculumId), teacherId));
    }

    /***
     * 함수 기능: 주교재를 고르고 단계 내용을 고친다. 빈 내용은 이전 내용을 그대로 둔다 (11.4.2 '내용을 모두 지움 → 이전 내용 유지').
     *          무엇이든 바뀌면 'AI 초안' 표시가 사라지고 수정 시각이 남는다.
     *          커리큘럼 행을 잠가 [다시 만들기]의 시작 · 끝과 한 줄로 세운다 (옛 값으로 덮어쓰지 않게).
     * @throws CurriculumException 없거나 남의 것(404_1) · 생성 중(409_1) · 이 커리큘럼에 없는 교재나 단계(400_1)
     */
    @Transactional
    public CurriculumResponse edit(Long teacherId, Long curriculumId, CurriculumEditRequest request) {
        Curriculum curriculum = findOwned(curriculumRepository.findByIdForUpdate(curriculumId), teacherId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (curriculum.isGenerating(now)) {
            throw new CurriculumException(CurriculumErrorCode.GENERATING);
        }

        boolean changed = false;
        if (request.mainTextbookId() != null) {
            CurriculumTextbook target = curriculum.findMainCandidate(request.mainTextbookId())
                    .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.INVALID_EDIT_TARGET));
            changed |= curriculum.selectMainTextbook(target);
        }
        if (request.stages() != null) {
            for (CurriculumEditRequest.StageEdit edit : request.stages()) {
                CurriculumStage stage = curriculum.findStage(edit.sortOrder())
                        .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.INVALID_EDIT_TARGET));
                if (edit.content() != null && !edit.content().isBlank()) {
                    changed |= curriculum.editStage(stage, edit.content().strip());
                }
            }
        }
        if (changed) {
            curriculum.markContentEdited(now);
        }
        return toResponse(curriculum);
    }

    private Curriculum findOwned(Optional<Curriculum> curriculum, Long teacherId) {
        return curriculum
                .filter(found -> found.getDeletedAt() == null && found.isGenerated()
                        && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
    }

    private CurriculumResponse toResponse(Curriculum curriculum) {
        ConsultStudent student = curriculum.getConsultStudent();
        CurriculumInput input = CurriculumGenerationStore.inputOf(student, LocalDateTime.now(clock).toLocalDate());
        return new CurriculumResponse(
                curriculum.getId(),
                student.getId(),
                curriculum.getTutoring() == null ? null : curriculum.getTutoring().getId(),
                student.activeTargetTutoringId(),
                // 과외로 만들며 이름을 바꿨을 수 있어, 연결된 과외가 있으면 과외 학생 이름을 쓴다.
                curriculum.getTutoring() == null ? student.getStudentName() : curriculum.getTutoring().getStudentName(),
                input.gradeLabel(),
                input.subjectName(),
                curriculum.getGoal(),
                student.getPeriodLabel(),
                student.getFrequencyLabel(),
                curriculum.getTotalWeeks(),
                curriculum.getLessonsPerWeek(),
                curriculum.getMinutesPerLesson(),
                curriculum.getTotalWeeks() * curriculum.getLessonsPerWeek(),
                curriculum.getAiStatus(),
                curriculum.isAiDraft(),
                curriculum.isLinkedToTutoring(),
                curriculum.getTextbooks().stream().findFirst().map(CurriculumTextbook::getProgressUnit).orElse(null),
                curriculum.getTextbooks().stream()
                        .map(textbook -> new CurriculumResponse.Textbook(textbook.getId(), textbook.getName(),
                                textbook.getRole(), textbook.isSelected()))
                        .toList(),
                curriculum.getStages().stream()
                        .map(stage -> new CurriculumResponse.Stage(stage.getSortOrder(), stage.getPeriodLabel(),
                                stage.getWeeks(), stage.getName(), stage.getContent(), stage.getProgressText()))
                        .toList(),
                curriculum.getLessonStructure(),
                curriculum.getSuggestion(),
                curriculum.getMemoReflections(),
                curriculum.getGeneratedAt(),
                curriculum.getContentUpdatedAt());
    }
}
