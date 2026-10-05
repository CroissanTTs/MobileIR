// SPDX-License-Identifier: MIT
package com.zane.cb360;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppLanguageTest {
    @Test public void missingOrUnsupportedPreferenceDefaultsToChinese() {
        assertEquals(AppLanguage.CHINESE,AppLanguage.fromPreference(null));
        assertEquals(AppLanguage.CHINESE,AppLanguage.fromPreference(""));
        assertEquals(AppLanguage.CHINESE,AppLanguage.fromPreference("fr"));
        assertEquals(AppLanguage.CHINESE,AppLanguage.fromPreference("en-US"));
    }
    @Test public void persistedChoiceRoundTripsWithoutFollowingDeviceLocale() {
        for(AppLanguage language:AppLanguage.values())
            assertEquals(language,AppLanguage.fromPreference(language.preferenceValue));
        assertEquals("zh",AppLanguage.CHINESE.preferenceValue);
        assertEquals("en",AppLanguage.ENGLISH.preferenceValue);
    }
}
