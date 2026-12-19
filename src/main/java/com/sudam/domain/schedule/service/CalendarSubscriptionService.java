package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.CalendarSubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 캘린더 구독 주소. 선생님 본인(5.1.2)과 학부모 링크(9.2.3). 주소는 추측할 수 없는 토큰이고, 주인마다 살아 있는 것은 1개다.
 * 피드 주소는 백엔드 주소(app.calendar.feed-base-url) + /cal/{token}.ics 다. 캘린더 앱이 직접 가져가기 때문이다.
 */
@Slf4j
@Service
@Transactional
public class CalendarSubscriptionService {

    private static final String GOOGLE_ADD_BY_URL = "https://calendar.google.com/calendar/r?cid=";

    private final CalendarSubscriptionRepository subscriptionRepository;
    private final TeacherProfileRepository teacherProfileRepository;
    private final ParticipantRepository participantRepository;
    private final ParticipantLinkService participantLinkService;
    private final LinkTokenGenerator tokenGenerator;
    private final Clock clock;
    private final String feedBaseUrl;

    public CalendarSubscriptionService(CalendarSubscriptionRepository subscriptionRepository,
                                       TeacherProfileRepository teacherProfileRepository,
                                       ParticipantRepository participantRepository,
                                       ParticipantLinkService participantLinkService,
                                       LinkTokenGenerator tokenGenerator, Clock clock,
                                       @Value("${app.calendar.feed-base-url}") String feedBaseUrl) {
        this.subscriptionRepository = subscriptionRepository;
        this.teacherProfileRepository = teacherProfileRepository;
        this.participantRepository = participantRepository;
        this.participantLinkService = participantLinkService;
        this.tokenGenerator = tokenGenerator;
        this.clock = clock;
        this.feedBaseUrl = feedBaseUrl.endsWith("/") ? feedBaseUrl.substring(0, feedBaseUrl.length() - 1)
                : feedBaseUrl;
    }

    /***
     * 함수 기능: 살아 있는 구독 주소를 돌려주고, 없으면 새로 발급한다 ([＋ 내 캘린더에 추가]).
     * @throws ScheduleException 프로필 없음(404_3)
     */
    public CalendarSubscriptionResponse current(Long teacherId) {
        TeacherProfile teacher = lockTeacher(teacherId);
        CalendarSubscription subscription = subscriptionRepository
                .findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER, teacherId)
                .orElseGet(() -> issue(teacher));
        return toResponse(subscription);
    }

    /***
     * 함수 기능: 기존 주소를 폐기하고 새로 발급한다 (설정 '재발급', 주소 유출 의심 때). 이전 주소는 바로 404가 된다.
     * @throws ScheduleException 프로필 없음(404_3)
     */
    public CalendarSubscriptionResponse reissue(Long teacherId) {
        TeacherProfile teacher = lockTeacher(teacherId);
        subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER, teacherId)
                .ifPresent(old -> {
                    old.revoke(LocalDateTime.now(clock));
                    log.info("[캘린더 구독 주소 폐기] subscriptionId={}", old.getId());
                    // 폐기를 먼저 반영해야 새 행이 '살아 있는 주소 1개' 유일 제약(active_key)에 걸리지 않는다.
                    subscriptionRepository.flush();
                });
        return toResponse(issue(teacher));
    }

    /***
     * 함수 기능: 학부모 링크의 [내 캘린더에 추가] (9.2.3). 그 학부모의 살아 있는 주소를 돌려주고, 없으면 새로 발급한다.
     *          행동 API라 초대 수락은 하지 않는다. 학부모가 스스로 재발급하는 경로는 없다 (선생님의 링크 재발급을 따른다).
     * @param linkToken 학부모 링크 토큰
     * @throws ParticipantException 링크가 없거나 만료 · 폐기됐거나 학부모가 아니면 PARTICIPANT404_1
     */
    public CalendarSubscriptionResponse currentForParent(String linkToken) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        // 같은 학부모가 동시에 눌러도 주소가 두 개 생기지 않게 참여자 행으로 줄을 세운다.
        Participant locked = participantRepository.findByIdForUpdate(parent.getId())
                .orElseThrow(() -> new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));
        CalendarSubscription subscription = subscriptionRepository
                .findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(CalendarOwnerType.PARTICIPANT, locked.getId())
                .orElseGet(() -> subscriptionRepository.save(CalendarSubscription.forParticipant(locked,
                        tokenGenerator.generate(), LocalDateTime.now(clock))));
        log.info("[학부모 캘린더 구독] participantId={}, subscriptionId={}", locked.getId(), subscription.getId());
        return toResponse(subscription);
    }

    /***
     * 함수 기능: 참여자의 살아 있는 구독 주소를 폐기한다. 링크 재발급 · 참여자 삭제(#124)가 같은 트랜잭션에서 부른다.
     *          이전 주소는 바로 404가 된다.
     * @param participantId 참여자 ID
     * @return 폐기한 주소 수 (0 또는 1)
     */
    public int revokeForParticipant(Long participantId) {
        return subscriptionRepository.revokeAllByParticipantId(participantId, LocalDateTime.now(clock));
    }

    // 같은 선생님이 동시에 눌러도 주소가 두 개 생기지 않게 프로필로 줄을 세운다.
    private TeacherProfile lockTeacher(Long teacherId) {
        return teacherProfileRepository.findByIdForUpdate(teacherId)
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.TEACHER_PROFILE_NOT_FOUND));
    }

    private CalendarSubscription issue(TeacherProfile teacher) {
        CalendarSubscription issued = subscriptionRepository.save(
                CalendarSubscription.forTeacher(teacher, tokenGenerator.generate(), LocalDateTime.now(clock)));
        // 새로 만들 때만 남긴다 (이미 있는 주소를 돌려줄 때는 조회일 뿐이다). 구독 토큰은 비밀값이라 남기지 않는다.
        log.info("[캘린더 구독 주소 발급] subscriptionId={}", issued.getId());
        return issued;
    }

    private CalendarSubscriptionResponse toResponse(CalendarSubscription subscription) {
        String feedUrl = feedBaseUrl + "/cal/" + subscription.getToken() + ".ics";
        String webcalUrl = feedUrl.replaceFirst("^https?://", "webcal://");
        String googleUrl = GOOGLE_ADD_BY_URL + URLEncoder.encode(webcalUrl, StandardCharsets.UTF_8);
        return new CalendarSubscriptionResponse(feedUrl, webcalUrl, googleUrl, subscription.getIssuedAt());
    }
}
