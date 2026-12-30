package com.biolog.biologserver.auth.kakao.dto;

import jakarta.validation.constraints.NotBlank;

public record KakaoTicketExchangeRequest(@NotBlank String ticket) {
}
