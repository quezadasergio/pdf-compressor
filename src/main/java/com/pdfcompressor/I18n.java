package com.pdfcompressor;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.PropertyResourceBundle;
import java.util.ResourceBundle;

/**
 * Textos de la UI. Arranca en inglés; se puede alternar a español.
 */
public final class I18n {

    public enum Lang {
        EN("en"),
        ES("es");

        private final String code;

        Lang(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }

        public Lang other() {
            return this == EN ? ES : EN;
        }
    }

    private static Lang current = Lang.EN;
    private static ResourceBundle bundle = load(Lang.EN);

    private I18n() {
    }

    public static Lang current() {
        return current;
    }

    public static void setLang(Lang lang) {
        current = lang;
        bundle = load(lang);
    }

    public static void toggle() {
        setLang(current.other());
    }

    public static String t(String key) {
        return bundle.containsKey(key) ? bundle.getString(key) : key;
    }

    public static String t(String key, Object... args) {
        return String.format(Locale.ROOT, t(key), args);
    }

    private static ResourceBundle load(Lang lang) {
        String path = "messages_" + lang.code() + ".properties";
        try (InputStream in = I18n.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("Missing resource: " + path);
            }
            return new PropertyResourceBundle(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + path, e);
        }
    }
}
