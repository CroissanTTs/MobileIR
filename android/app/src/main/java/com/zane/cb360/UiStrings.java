// SPDX-License-Identifier: MIT
package com.zane.cb360;

import android.content.Context;

/** Android preference bridge for the JVM-testable presentation catalogue. */
final class UiStrings {
    static final String LANGUAGE_PREFERENCE="app-language";
    private UiStrings() {}
    static AppLanguage language(Context context) {
        return AppLanguage.fromPreference(context.getSharedPreferences("cb360-settings",Context.MODE_PRIVATE).getString(LANGUAGE_PREFERENCE,null));
    }
    static String text(Context context,CharSequence source) {
        return new UiText(language(context)).text(source==null?null:source.toString());
    }
    static String[] texts(Context context,String[] source) {
        String[] result=new String[source.length];
        UiText text=new UiText(language(context));
        for(int i=0;i<source.length;i++)result[i]=text.text(source[i]);
        return result;
    }
}
