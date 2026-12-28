package com.sudam.domain.intro.service;

import com.sudam.domain.intro.config.IntroProperties;
import com.sudam.domain.intro.dto.request.IntroDraftRequest;
import com.sudam.domain.intro.dto.request.IntroInputRequest;
import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.entity.TeacherIntroInputDraft;
import com.sudam.domain.intro.entity.TeacherIntroSection;
import com.sudam.domain.intro.enums.IntroLengthMode;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.exception.code.IntroErrorCode;
import com.sudam.domain.intro.repository.TeacherIntroInputDraftRepository;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 첫 과외 소개서 중 AI를 부르지 않는 부분 (11.2.1 입력 저장 · 임시 저장 · 11.2.3 미리보기 조회 · 11.2.4 고치기 · 길이 · 복사).
 * 진단 · 초안 생성(11.2.2)은 따로 붙는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IntroService {

    private final TeacherIntroRepository introRepository;
    private final TeacherIntroInputDraftRepository draftRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final IntroProperties introProperties;
    private final IntroReferenceCatalog referenceCatalog;
    private final Clock clock;

    /***
     * 함수 기능: 소개서 입력을 저장한다 (선생님당 1개, 다시 저장하면 덮어씀). 만든 칸은 다시 만들기 전까지 그대로다.
     *          작성을 마친 것이므로 임시 저장은 지운다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @throws IntroException 프로필 없음(404_3) · 생성 중(409_1)
     */
    @Transactional
    public IntroResponse saveInputs(Long teacherId, IntroInputRequest request) {
        // 같은 선생님의 첫 저장이 동시에 와도 행이 두 개 생기지 않게 프로필로 줄을 세운다.
        TeacherProfile teacher = findTeacherForUpdate(teacherId);
        Optional<TeacherIntro> found = findEditableIntro(teacherId);
        draftRepository.findByTeacherId(teacherId).ifPresent(draftRepository::delete);

        if (found.isPresent()) {
            TeacherIntro intro = found.get();
            intro.updateInputs(request.normalizedSchoolMajor(), request.toInputs(),
                    request.normalizedAchievementLine());
            return toResponse(teacher, intro, null);
        }
        TeacherIntro intro = introRepository.save(TeacherIntro.create(teacher, request.normalizedSchoolMajor(),
                request.toInputs(), request.normalizedAchievementLine()));
        return toResponse(teacher, intro, null);
    }

    /***
     * 함수 기능: 작성 중인 입력을 임시 저장한다 (선생님당 1개, 덮어씀). 저장한 입력과 만든 칸은 바꾸지 않는다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @throws IntroException 프로필 없음(404_3) · 생성 중(409_1)
     */
    @Transactional
    public IntroResponse saveDraft(Long teacherId, IntroDraftRequest request) {
        // 자동 저장 요청이 겹쳐도 행이 두 개 생기지 않게 프로필로 줄을 세운다.
        TeacherProfile teacher = findTeacherForUpdate(teacherId);
        TeacherIntro intro = findEditableIntro(teacherId).orElse(null);

        TeacherIntroInputDraft draft = draftRepository.findByTeacherId(teacherId).orElse(null);
        if (draft == null) {
            draft = draftRepository.save(TeacherIntroInputDraft.create(teacher, request.toInputs()));
        } else {
            draft.overwrite(request.toInputs());
        }
        return toResponse(teacher, intro, draft);
    }

    /***
     * 함수 기능: 소개서 화면을 조회한다. 결제 승인 전에는 공개 칸 하나만 본문을 담는다 (11.2.3).
     * @throws IntroException 프로필 없음(404_3)
     */
    public IntroResponse get(Long teacherId) {
        TeacherProfile teacher = findTeacher(teacherId);
        return toResponseWithDraft(teacher, introRepository.findByTeacherId(teacherId).orElse(null));
    }

    /***
     * 함수 기능: 칸을 고친다. 'AI 초안' 배지가 사라진다 (11.2.4).
     * @throws IntroException 잠김(403_1) · 소개서 없음(404_1) · 칸 없음(404_2) · 생성 중(409_1)
     */
    @Transactional
    public IntroResponse editSection(Long teacherId, IntroSectionKey sectionKey, String body) {
        TeacherProfile teacher = findTeacher(teacherId);
        TeacherIntro intro = findUnlockedIntro(teacher);
        if (intro.isGenerating(LocalDateTime.now(clock))) {
            throw new IntroException(IntroErrorCode.INTRO_GENERATING);
        }
        TeacherIntroSection section = intro.findSection(sectionKey)
                .orElseThrow(() -> new IntroException(IntroErrorCode.SECTION_NOT_FOUND));
        section.edit(body.strip());
        return toResponseWithDraft(teacher, intro);
    }

    /***
     * 함수 기능: 길이 칩(짧게 5칸 / 보통 8칸)을 저장한다.
     * @throws IntroException 잠김(403_1) · 소개서 없음(404_1)
     */
    @Transactional
    public IntroResponse changeLength(Long teacherId, IntroLengthMode lengthMode) {
        TeacherProfile teacher = findTeacher(teacherId);
        TeacherIntro intro = findUnlockedIntro(teacher);
        intro.changeLength(lengthMode);
        return toResponseWithDraft(teacher, intro);
    }

    /***
     * 함수 기능: [복사하기] 시각을 남긴다. 복사할 글은 프론트가 보이는 칸으로 만든다.
     * @throws IntroException 잠김(403_1) · 소개서 없음(404_1)
     */
    @Transactional
    public IntroResponse markCopied(Long teacherId) {
        TeacherProfile teacher = findTeacher(teacherId);
        TeacherIntro intro = findUnlockedIntro(teacher);
        intro.markCopied(LocalDateTime.now(clock));
        return toResponseWithDraft(teacher, intro);
    }

    private TeacherProfile findTeacher(Long teacherId) {
        return teacherProfileRepository.findById(teacherId)
                .orElseThrow(() -> new IntroException(IntroErrorCode.TEACHER_PROFILE_NOT_FOUND));
    }

    private TeacherProfile findTeacherForUpdate(Long teacherId) {
        return teacherProfileRepository.findByIdForUpdate(teacherId)
                .orElseThrow(() -> new IntroException(IntroErrorCode.TEACHER_PROFILE_NOT_FOUND));
    }

    // 생성 중에는 입력 저장 · 임시 저장을 받지 않는다.
    private Optional<TeacherIntro> findEditableIntro(Long teacherId) {
        Optional<TeacherIntro> found = introRepository.findByTeacherId(teacherId);
        if (found.isPresent() && found.get().isGenerating(LocalDateTime.now(clock))) {
            throw new IntroException(IntroErrorCode.INTRO_GENERATING);
        }
        return found;
    }

    // 고치기 · 길이 · 복사는 전문 화면(결제 승인 후)에서만 한다.
    private TeacherIntro findUnlockedIntro(TeacherProfile teacher) {
        TeacherIntro intro = introRepository.findByTeacherId(teacher.getId())
                .orElseThrow(() -> new IntroException(IntroErrorCode.INTRO_NOT_FOUND));
        if (!teacher.isIntroUnlocked()) {
            throw new IntroException(IntroErrorCode.INTRO_LOCKED);
        }
        return intro;
    }

    private IntroResponse toResponseWithDraft(TeacherProfile teacher, TeacherIntro intro) {
        return toResponse(teacher, intro, draftRepository.findByTeacherId(teacher.getId()).orElse(null));
    }

    private IntroResponse toResponse(TeacherProfile teacher, TeacherIntro intro, TeacherIntroInputDraft draft) {
        boolean unlocked = teacher.isIntroUnlocked();
        boolean bundlePending = !unlocked && paymentRequestRepository
                .findByTeacherIdAndProductAndStatus(teacher.getId(), PaymentProduct.BUNDLE, PaymentRequestStatus.PENDING)
                .isPresent();
        IntroState status = IntroState.of(unlocked, bundlePending, intro != null && intro.isDiagnosed());

        IntroProperties.TypicalLength typical = introProperties.typicalLength();
        IntroResponse.TypicalLength typicalLength = typical == null
                ? null
                : new IntroResponse.TypicalLength(typical.min(), typical.max());
        List<IntroResponse.Section> sections = intro == null ? List.of() : sections(intro, unlocked);

        return new IntroResponse(
                status,
                referenceCount(),
                typicalLength,
                List.copyOf(teacher.getSubjects()),
                teacher.getSubjectOther(),
                intro == null ? null
                        : IntroResponse.Inputs.of(intro.getSchoolMajor(), intro.getInputs(), intro.getAchievementLine()),
                draft == null ? null : IntroResponse.Inputs.from(draft.getInputs()),
                intro == null ? null : intro.getAiStatus(),
                intro == null ? null : intro.getLengthMode(),
                intro == null ? null : intro.getCopiedAt(),
                sections.stream().mapToInt(IntroResponse.Section::length).sum(),
                sections);
    }

    // 'N건'은 서버가 읽은 사례 DB 건수를 준다 (11.2.1). 사례 파일을 못 읽었을 때만 설정값(sudam.intro.reference-count)을 쓴다.
    private Integer referenceCount() {
        int loaded = referenceCatalog.size();
        return loaded > 0 ? Integer.valueOf(loaded) : introProperties.referenceCount();
    }

    // 결제 승인 전에는 '관리 방식' 칸만 본문을 보낸다. 관리 방식 칸이 없으면 첫 칸을 공개한다 (ERD prep.md).
    private List<IntroResponse.Section> sections(TeacherIntro intro, boolean unlocked) {
        List<TeacherIntroSection> sorted = intro.getSections().stream()
                .sorted((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()))
                .toList();
        IntroSectionKey preview = sorted.stream().anyMatch(s -> s.getSectionKey() == IntroSectionKey.CARE)
                ? IntroSectionKey.CARE
                : sorted.stream().findFirst().map(TeacherIntroSection::getSectionKey).orElse(null);

        return sorted.stream()
                .map(section -> {
                    IntroSectionKey key = section.getSectionKey();
                    boolean locked = !unlocked && key != preview;
                    return new IntroResponse.Section(
                            key,
                            section.getSortOrder(),
                            key.getTitle(),
                            key.isCore(),
                            introProperties.usagePercentOf(key),
                            section.getFillStatus(),
                            section.isAiDraft(),
                            locked,
                            locked ? null : section.getBody(),
                            section.length());
                })
                .toList();
    }
}
