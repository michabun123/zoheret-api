package com.mnjlabs.zoheret.service;

import com.mnjlabs.zoheret.dto.AuthDtos.ResetPasswordRequest;
import com.mnjlabs.zoheret.exception.ApiException;
import com.mnjlabs.zoheret.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The short demo password must be possible in SMS test mode only. */
class PasswordLengthTest {
    private final PhoneCodeService codes = mock(PhoneCodeService.class);
    private final AccountService accounts = new AccountService(null, null, null, mock(PasswordEncoder.class), null, mock(LoginAttempts.class),
            codes, mock(TransactionTemplate.class), null, null);
    private final ResetPasswordRequest shortPassword = new ResetPasswordRequest("0501234567", "123456", "demo");

    @Test
    void realServerRefusesAShortPasswordBeforeUsingTheCode() {
        when(codes.testMode()).thenReturn(false);
        assertThatThrownBy(() -> accounts.resetPassword(shortPassword)).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION));
        verify(codes, never()).verify(any(), any());
    }

    @Test
    void testModeAllowsIt() {
        when(codes.testMode()).thenReturn(true);
        accounts.resetPassword(shortPassword);
        verify(codes).verify("+972501234567", "123456");
    }
}
