package com.Soo_Shinsa.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {

    //InvalidInputException
    //비밀번호가 틀렸을 때 출력하는 오류 메시지
    WRONG_PASSWORD("비밀 번호가 틀렸습니다.", HttpStatus.BAD_REQUEST),
    //아이디 비밀번호가 잘못됨
    DIFFERENT_EMAIL_PASSWORD("이메일 혹은 비밀번호가 잘못되었습니다.", HttpStatus.BAD_REQUEST),
    //탈퇴한 이메일로 가입을 시도할 때 출력하는 오류 메시지
    EMAIL_DELETED("삭제된 이메일 입니다.", HttpStatus.BAD_REQUEST),
    // 이미 삭제된 사용자가 조회 되었을 때 출력하는 오류 메시지
    DELETED_USER("이미 삭제된 회원입니다.", HttpStatus.BAD_REQUEST),

    // Exception
    NOT_FOUND_USER("유저를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_CART("카트를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_PRODUCT("상품를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_PRODUCT_OPTION("상품옵션을 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_ORDER("오더를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_ORDER_OPTION("오더옵션을 찾을 수 없습니다.", HttpStatus.NOT_FOUND),

    NOT_FOUND_REVIEW("리뷰를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_REPORT("리폿을 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_BRAND("브랜드를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_FOUND_CATEGORY("카테고리를 찾을 수 없습니다.",HttpStatus.NOT_FOUND),
    NOT_FOUND_PAYMENT("결제 정보를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    //잘못된 요청
    INTERNAL_ERROR("일시적인 오류가 발생했습니다. 잠시 후 다시 시도해주세요.", HttpStatus.INTERNAL_SERVER_ERROR),
    WRONG_REQUEST("지원하지 않는 요청입니다.", HttpStatus.SERVICE_UNAVAILABLE),

    // DuplicatedException
    //중복된 이메일로 가일 할 때 출력하는 오류 메시지
    EMAIL_EXIST("중복된 아이디 입니다.", HttpStatus.BAD_REQUEST),

    // NoAuthorizedException
    //로그인이 안 되었을 떄 출력하는 오류 메시지
    NO_TOKEN("로그인이 필요한 기능입니다.", HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED("로그인 유효 시간이 지났습니다. 자동으로 다시 연결합니다.", HttpStatus.UNAUTHORIZED),
    INVALID_TOKEN("유효하지 않은 로그인 정보입니다. 다시 로그인해주세요.", HttpStatus.UNAUTHORIZED),
    SESSION_EXPIRED("30분 동안 활동이 없어 로그인 세션이 만료되었습니다. 다시 로그인해주세요.", HttpStatus.UNAUTHORIZED),
    LOGGED_OUT("로그아웃된 계정입니다. 다시 로그인해주세요.", HttpStatus.UNAUTHORIZED),
    //이미 로그인이 되어있을 때 출력하는 오류 메시지
    ALREADY_LOGIN("이미 로그인이 되어있습니다.", HttpStatus.UNAUTHORIZED),
    //권한이 없는 사용자가 수정, 삭제를 하려고 할 때
    NO_AUTHOR_CHANGE("수정, 삭제는 작성자만 할 수 있습니다.", HttpStatus.UNAUTHORIZED),
    NO_AUTHOR_READ_ONLY("읽기 전용 권한은 수정, 삭제를 할 수 없습니다.", HttpStatus.UNAUTHORIZED),
    FAIl_IMAGE_DELETE("로컬 파일 삭제에 실패했습니다.", HttpStatus.BAD_REQUEST),
    MAX_10MB_SIZE("파일 크기가 10MB를 초과할 수 없습니다.", HttpStatus.BAD_REQUEST),
    NO_EXTENSION("확장자가 없는 파일은 업로드할 수 없습니다.", HttpStatus.BAD_REQUEST),
    ADMIN_SIGNUP_FORBIDDEN("관리자 계정은 직접 가입할 수 없습니다.", HttpStatus.FORBIDDEN),
    COUPON_MAX_COUNT_REQUIRED("쿠폰 최대 발급 수를 입력해주세요.", HttpStatus.BAD_REQUEST),
    NO_AUTHORITY("권한이 없습니다. 관리자 또는 입점사 계정만 사용할 수 있는 기능입니다.", HttpStatus.FORBIDDEN),
    NO_CONNECT("본인의 주문·장바구니·게시물만 수정하거나 삭제할 수 있습니다.", HttpStatus.FORBIDDEN),
    SELECT_COLOR_OR_SIZE("색상과 사이즈 중 하나는 필수입니다.",HttpStatus.BAD_REQUEST),
    FAIL_UPLOAD_FILE("이미지 업로드 중 오류가 발생했습니다.",HttpStatus.BAD_REQUEST),
    CAN_NOT_USE_PRODUCT("해당 상품을 사용할 수 없습니다.",HttpStatus.BAD_REQUEST),
    NOT_ACTIVE_USER("활동이 정지된 회원 입니다", HttpStatus.BAD_REQUEST),
    DUPLICATED_COUPON("이미 쿠폰을 발급 받으셨습니다", HttpStatus.BAD_REQUEST),
    NOT_FOUND_COUPON_COUNT("발급 가능한 쿠폰이 없습니다.", HttpStatus.NOT_FOUND),
    NOT_APPROPRIATE_COUPON("해당 쿠폰은 여기에 사용할 수 없습니다.", HttpStatus.BAD_REQUEST),
    ALREADY_USED_COUPON("이미 사용된 쿠폰 입니다.", HttpStatus.BAD_REQUEST),
    EXPIRED_COUPON("기간이 만료된 쿠폰입니다.", HttpStatus.BAD_REQUEST),
    NOT_APPROPRIATE_PERCENTAGE("할인율은 0%에서 100% 사이여야 합니다.", HttpStatus.BAD_REQUEST),
    NEED_ID("Id 값이 필요합니다", HttpStatus.BAD_REQUEST),
    INVALID_CART_ITEM_PRICE("적합하지 않은 금액 입니다.", HttpStatus.BAD_REQUEST),
    COUPON_OUT_OF_STOCK("더이상 쿠폰이 존재하지 않습니다.", HttpStatus.BAD_REQUEST),
    NOT_FOUND_COUPON("쿠폰을 찾을 수 없습니다", HttpStatus.NOT_FOUND),
    INVALID_ORDER_STATUS("현재 주문 상태에서는 변경할 수 없는 상태입니다.", HttpStatus.BAD_REQUEST),
    ONLY_BEFORE_PAYMENT("결제 전 상태만 이용할 수 있습니다.", HttpStatus.BAD_REQUEST),
    NOT_FOUND_SUB_CATEGORY("해당 카테고리를 찾을 수 없습니다.", HttpStatus.NOT_FOUND),
    NOT_ENOUGH_POINT("보유 포인트가 부족합니다.", HttpStatus.BAD_REQUEST),
    PAYMENT_AMOUNT_MISMATCH("결제 금액이 주문 금액과 일치하지 않습니다.", HttpStatus.BAD_REQUEST),
    PAID_ORDER_REFUND_REQUIRED("결제가 완료된 주문은 주문자의 결제 취소(환불)로만 취소할 수 있습니다.", HttpStatus.BAD_REQUEST),
    PAYMENT_CANCEL_FAILED("결제 취소 요청을 만들지 못했습니다.", HttpStatus.INTERNAL_SERVER_ERROR),
    POINT_OVER_ORDER_TOTAL("포인트는 주문 금액까지만 사용할 수 있습니다.", HttpStatus.BAD_REQUEST),
    ALREADY_WISHED("이미 찜한 상품입니다.", HttpStatus.BAD_REQUEST),
    NOT_FOUND_WISH("찜한 상품이 아닙니다.", HttpStatus.NOT_FOUND),
    CHAT_ROOM_FORBIDDEN("이 상담방에 들어갈 권한이 없습니다.", HttpStatus.FORBIDDEN),
    INVALID_REFRESH_TOKEN("유효하지 않은 토큰 입니다.", HttpStatus.BAD_REQUEST),
    ACCESS_TOKEN_VALID("아직 AccessToken이 유효 합니다.", HttpStatus.MULTI_STATUS);


    private final String message;
    private final HttpStatus httpStatus;

    ErrorCode(String message, HttpStatus httpStatus) {
        this.message = message;
        this.httpStatus = httpStatus;
    }
}
