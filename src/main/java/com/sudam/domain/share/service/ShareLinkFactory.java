package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 받는 사람이 카카오톡 메시지에서 여는 링크 화면 URL을 만든다.
 * 링크는 참여자마다 하나(학부모 /l/{token}, 학생 /s/{token})이고 화면별 경로를 뒤에 붙인다. 프론트 주소는 프로파일별 app.link.base-url이다.
 */
@Component
public class ShareLinkFactory {

    private final String baseUrl;

    public ShareLinkFactory(@Value("${app.link.base-url}") String baseUrl) {
        // 끝의 '/'를 떼어 두어 경로를 붙일 때 '//'가 생기지 않게 한다.
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    /***
     * 함수 기능: 학부모 정산 리포트 화면 URL을 만든다.
     * @param linkToken 참여자 링크 토큰 (URL 안전 문자열이라 인코딩하지 않는다)
     * @param reportId  정산 리포트 ID
     * @return {base}/l/{token}/reports/{reportId}
     */
    public String reportUrl(String linkToken, Long reportId) {
        return linkRoot(linkToken) + "/reports/" + reportId;
    }

    /***
     * 함수 기능: 학부모 교육비 안내 화면 URL을 만든다.
     * @param linkToken 참여자 링크 토큰
     * @param invoiceId 청구 ID
     * @return {base}/l/{token}/invoices/{invoiceId}
     */
    public String invoiceUrl(String linkToken, Long invoiceId) {
        return linkRoot(linkToken) + "/invoices/" + invoiceId;
    }

    /***
     * 함수 기능: 학부모 보강 날짜 선택 화면 URL을 만든다.
     * @param linkToken       참여자 링크 토큰
     * @param makeupRequestId 보강 요청 ID
     * @return {base}/l/{token}/makeup-requests/{makeupRequestId}
     */
    public String makeupUrl(String linkToken, Long makeupRequestId) {
        return linkRoot(linkToken) + "/makeup-requests/" + makeupRequestId;
    }

    /***
     * 함수 기능: 참여자 링크 루트 URL을 만든다. 과외 초대와, 따로 화면이 없는 근황 · 숙제 메시지의 링크로 쓴다.
     * @param linkToken 참여자 링크 토큰
     * @return {base}/l/{token}
     */
    public String rootUrl(String linkToken) {
        return linkRoot(linkToken);
    }

    // 받는 사람 역할에 맞는 링크 루트. 학생은 학부모 링크 API로 열리지 않아 학생 링크 화면(/s/{token})으로 보낸다.
    public String rootUrl(Participant participant) {
        if (participant.getRole() == ParticipantRole.STUDENT) {
            return baseUrl + "/s/" + participant.getLinkToken();
        }
        return linkRoot(participant.getLinkToken());
    }

    private String linkRoot(String linkToken) {
        return baseUrl + "/l/" + linkToken;
    }
}
