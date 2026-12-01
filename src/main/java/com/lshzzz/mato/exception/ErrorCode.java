package com.lshzzz.mato.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    ADMIN_REQUIRED(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "관리자 권한이 필요합니다."),
    ADMIN_PROTECTED(HttpStatus.FORBIDDEN, "ADMIN_PROTECTED", "관리자 계정은 차단할 수 없습니다."),
    USER_BANNED(HttpStatus.FORBIDDEN, "USER_BANNED", "이용이 제한된 계정입니다."),
    IP_BANNED(HttpStatus.FORBIDDEN, "IP_BANNED", "접속이 차단된 IP입니다."),
    INVALID_IP_ADDRESS(HttpStatus.BAD_REQUEST, "INVALID_IP_ADDRESS", "유효한 IP 주소를 입력해주세요."),
    IP_BAN_NOT_FOUND(HttpStatus.NOT_FOUND, "IP_BAN_NOT_FOUND", "IP 차단 내역을 찾을 수 없습니다."),
    IP_ALREADY_BANNED(HttpStatus.CONFLICT, "IP_ALREADY_BANNED", "이미 차단된 IP입니다."),
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다."),
    INVALID_PASSWORD(HttpStatus.UNAUTHORIZED, "INVALID_PASSWORD", "비밀번호가 일치하지 않습니다."),
    ID_ALREADY_EXISTS(HttpStatus.CONFLICT, "ID_ALREADY_EXISTS", "이미 사용 중인 아이디입니다."),
    INVALID_PASSWORD_CONFIRMATION(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD_CONFIRMATION", "비밀번호가 일치하지 않습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "로그인이 필요합니다."),
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "요청이 유효하지 않습니다."),
    USER_ALREADY_DELETED(HttpStatus.BAD_REQUEST, "USER_ALREADY_DELETED", "이미 탈퇴한 사용자입니다."),
    ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "ROOM_NOT_FOUND", "방을 찾을 수 없습니다."),
    MAP_NOT_FOUND(HttpStatus.NOT_FOUND, "MAP_NOT_FOUND", "맵을 찾을 수 없습니다."),
    ROOM_ALREADY_EXISTS(HttpStatus.CONFLICT, "ROOM_ALREADY_EXISTS", "이미 존재하는 방 이름입니다."),
    ROOM_FULL(HttpStatus.BAD_REQUEST, "ROOM_FULL", "방이 가득 찼습니다."),
    SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "SERVER_ERROR", "서버 내부 오류가 발생했습니다.");

    private final HttpStatus status;  // HTTP 상태 코드
    private final String code;    // 에러 코드
    private final String message; // 에러 메시지
}