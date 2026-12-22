package com.sudam.domain.consult.service.memo;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Optional;

/**
 * 받는 캡처 이미지 형식. Content-Type · 확장자는 클라이언트가 바꿀 수 있어 믿지 않고, 파일 앞 바이트(매직 넘버)로 정한다.
 */
@Getter
@RequiredArgsConstructor
enum CaptureImageType {

    PNG("image/png", new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}),
    JPEG("image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
    ;

    private final String mediaType;
    private final byte[] signature;

    /***
     * 함수 기능: 파일 앞 바이트로 PNG · JPEG인지 판정한다.
     * @param bytes 파일 전체 바이트
     * @return 맞는 형식. PNG · JPEG가 아니면 빈 값
     */
    static Optional<CaptureImageType> detect(byte[] bytes) {
        return Arrays.stream(values())
                .filter(type -> type.matches(bytes))
                .findFirst();
    }

    private boolean matches(byte[] bytes) {
        return bytes.length >= signature.length
                && Arrays.equals(bytes, 0, signature.length, signature, 0, signature.length);
    }
}
