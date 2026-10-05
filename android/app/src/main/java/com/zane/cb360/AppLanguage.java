// SPDX-License-Identifier: MIT
package com.zane.cb360;

/** Persisted app language, independent of the phone's locale. */
public enum AppLanguage {
    CHINESE("zh"), ENGLISH("en");
    public final String preferenceValue;
    AppLanguage(String value) { preferenceValue=value; }
    public static AppLanguage fromPreference(String value) { return "en".equals(value)?ENGLISH:CHINESE; }
}
