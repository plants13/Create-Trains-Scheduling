// SPDX-License-Identifier: MPL-2.0

package com.plants13.createtrainsscheduling.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * 剪贴板本地授权（审查 P1-1）：一次点击只授权紧接着的一次访问；未授权/已消费/被清空时必须拒绝。
 */
class ClientClipboardConsentTest {

    @BeforeEach
    void reset() {
        ClientClipboardConsent.clear();
    }

    @Test
    void defaultDenies() {
        assertFalse(ClientClipboardConsent.consume());
        assertFalse(ClientClipboardConsent.consume());
    }

    @Test
    void grantAuthorizesExactlyOneAccess() {
        ClientClipboardConsent.grant();
        assertTrue(ClientClipboardConsent.consume());
        assertFalse(ClientClipboardConsent.consume());
    }

    @Test
    void clearRevokesPendingGrant() {
        ClientClipboardConsent.grant();
        ClientClipboardConsent.clear();
        assertFalse(ClientClipboardConsent.consume());
    }

    @Test
    void repeatedGrantsStillOnlyOneShotPerConsume() {
        ClientClipboardConsent.grant();
        ClientClipboardConsent.grant();
        assertTrue(ClientClipboardConsent.consume());
        assertFalse(ClientClipboardConsent.consume());
    }
}
