package com.myagent.myagent.i18n;

import java.text.MessageFormat;
import java.util.ResourceBundle;

public class I18n {
    private ResourceBundle bundle;

    public I18n(AppLanguage language) {
        setLanguage(language);
    }

    public void setLanguage(AppLanguage language) {
        if (language == null) {
            throw new IllegalArgumentException("language must not be null");
        }
        bundle = ResourceBundle.getBundle("com.myagent.myagent.messages", language.locale());
    }

    public String text(String key, Object... args) {
        String pattern = bundle.getString(key);
        return args.length == 0 ? pattern : MessageFormat.format(pattern, args);
    }
}
