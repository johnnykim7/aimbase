package com.platform.tenant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-217 TC-APPT-004: 테넌트 ID 형식(BIZ-322). */
@DisplayName("테넌트 ID 형식 (CR-217, BIZ-322)")
class TenantIdFormatTest {

    @ParameterizedTest
    @ValueSource(strings = {"abc", "acme_co", "a2345678901234567890123456789012345678901234567890"})
    void app_prepare_accepts(String id) {
        assertThat(TenantIdFormat.isAppPrepareId(id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "a23456789012345678901234567890123456789012345678901", "Acme", "acme-co", "1acme",
            "acme'co", "acme co", "_acme"})
    void app_prepare_rejects(String id) {
        assertThat(TenantIdFormat.isAppPrepareId(id)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "Acme", "bp-office", "axopm_companyA", "a2345678901234567890123456789012345678901234567890"})
    void platform_accepts(String id) {
        assertThat(TenantIdFormat.isPlatformId(id)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "1abc", "-abc", "ab'c", "ab c", "a\"b", "a23456789012345678901234567890123456789012345678901"})
    void platform_rejects(String id) {
        assertThat(TenantIdFormat.isPlatformId(id)).isFalse();
    }
}
