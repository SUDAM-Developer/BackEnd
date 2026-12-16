package com.sudam.domain.share.service.message;

import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;

// 수업 계획서 (9.2.5): 학생 상세 [학부모님께 수업 계획서 다시 보내기]. 커리큘럼으로 만든 과외의 학부모에게 링크 루트(L-07)를 보낸다.
// L-07은 커리큘럼이 있으면 수업 계획서를 함께 보여 준다. 상담 단계(과외 없음) 계획서는 디자인 · 데모에 없어 다루지 않는다.
@Component
@RequiredArgsConstructor
public class LessonPlanShareMessageStrategy implements ShareMessageStrategy {

    private static final String PLAN_BUTTON = "수업 계획서 보기";

    private final CurriculumRepository curriculumRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.LESSON_PLAN);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        Long curriculumId = request.sourceId();
        // 과외에 연결된 내 커리큘럼만 보낸다. 남의 것 · 과외로 만들기 전이면 '없음'으로 응답한다.
        Curriculum curriculum = curriculumRepository.findById(curriculumId)
                .filter(found -> found.getDeletedAt() == null && found.getTutoring() != null
                        && ShareRecipientFinder.isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new CurriculumException(CurriculumErrorCode.CURRICULUM_NOT_FOUND));
        Participant recipient = recipientFinder.find(curriculum.getTutoring(), request.participantId());
        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.CURRICULUM)
                .sourceId(curriculumId)
                .url(shareLinkFactory.rootUrl(recipient.getLinkToken()))
                .title(curriculum.getTutoring().getStudentName() + " 학생 수업 계획서")
                .description("목표, 교재, 기간별 진도, 수업 구성을 확인해 주세요")
                .buttonTitle(PLAN_BUTTON)
                .build();
    }
}
