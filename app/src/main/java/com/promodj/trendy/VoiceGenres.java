package com.promodj.trendy;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Нормализация голосовых названий жанров Trendy.
 * Список ключей должен совпадать с MainActivity.GENRE_KEYS.
 */
final class VoiceGenres {

    private static final Set<String> FILLER = new HashSet<String>(Arrays.asList(
            "алиса", "пожалуйста", "включи", "включить", "поставь", "поставить",
            "запусти", "запустить", "проиграй", "проиграть", "сыграй", "вруби",
            "тренды", "тренд", "тренди", "трендик", "трендах", "trendy", "промодж",
            "promodj", "жанр", "жанры", "стиль", "стили", "музыка", "музыку", "музыки",
            "на", "в", "во", "из", "приложение", "приложении", "и",
            "the", "play", "genre", "style"
    ));

    /** Более длинные фразы идут раньше коротких (drum and bass раньше bass). */
    private static final String[][] ALIASES = {
            {"drum and bass", "breaks_dnb"},
            {"drum & bass", "breaks_dnb"},
            {"drum n bass", "breaks_dnb"},
            {"драм н бейс", "breaks_dnb"},
            {"драм энд бейс", "breaks_dnb"},
            {"breaks d&b", "breaks_dnb"},
            {"breaks dnb", "breaks_dnb"},
            {"ambient jazz downtempo", "ambient_jazz_downtempo"},
            {"ambient jazz", "ambient_jazz_downtempo"},
            {"эмбиент джаз даунтемпо", "ambient_jazz_downtempo"},
            {"hiphop rnb funk", "hiphop_rnb_funk"},
            {"hip hop rnb funk", "hiphop_rnb_funk"},
            {"rhythm and blues", "hiphop_rnb_funk"},
            {"hip hop", "hiphop_rnb_funk"},
            {"хип хоп", "hiphop_rnb_funk"},
            {"r&b", "hiphop_rnb_funk"},
            {"rnb", "hiphop_rnb_funk"},
            {"house disco", "house_disco"},
            {"хаус диско", "house_disco"},
            {"pop rock", "pop_rock"},
            {"поп рок", "pop_rock"},
            {"techno", "techno"},
            {"техно", "techno"},
            {"текно", "techno"},
            {"trance", "trance"},
            {"транс", "trance"},
            {"house", "house_disco"},
            {"хаус", "house_disco"},
            {"disco", "house_disco"},
            {"диско", "house_disco"},
            {"hardcore", "hardcore"},
            {"хардкор", "hardcore"},
            {"experimental", "experimental"},
            {"экспериментал", "experimental"},
            {"экспериментальная", "experimental"},
            {"эксперимент", "experimental"},
            {"bass", "bass"},
            {"бас", "bass"},
            {"басс", "bass"},
            {"бейс", "bass"},
            {"edm", "edm"},
            {"эдм", "edm"},
            {"электроника", "edm"},
            {"электронная музыка", "edm"},
            {"драм", "breaks_dnb"},
            {"драмс", "breaks_dnb"},
            {"drum", "breaks_dnb"},
            {"breaks", "breaks_dnb"},
            {"брейкс", "breaks_dnb"},
            {"брейк", "breaks_dnb"},
            {"dnb", "breaks_dnb"},
            {"днб", "breaks_dnb"},
            {"ambient", "ambient_jazz_downtempo"},
            {"эмбиент", "ambient_jazz_downtempo"},
            {"jazz", "ambient_jazz_downtempo"},
            {"джаз", "ambient_jazz_downtempo"},
            {"downtempo", "ambient_jazz_downtempo"},
            {"даунтемпо", "ambient_jazz_downtempo"},
            {"pop", "pop_rock"},
            {"поп", "pop_rock"},
            {"rock", "pop_rock"},
            {"рок", "pop_rock"},
            {"рэп", "hiphop_rnb_funk"},
            {"rap", "hiphop_rnb_funk"},
            {"фанк", "hiphop_rnb_funk"},
            {"funk", "hiphop_rnb_funk"}
    };

    private VoiceGenres() {
    }

    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.toLowerCase(Locale.ROOT).replace('ё', 'е');
        // Оставляем буквы/цифры и & +, остальное превращаем в пробелы.
        s = s.replaceAll("[^a-zа-я0-9&+]+", " ").trim();
        if (s.length() == 0) {
            return null;
        }
        StringBuilder filtered = new StringBuilder();
        String[] tokens = s.split(" ");
        for (String token : tokens) {
            if (token.length() == 0 || FILLER.contains(token)) {
                continue;
            }
            if (filtered.length() > 0) {
                filtered.append(' ');
            }
            filtered.append(token);
        }
        String phrase = filtered.toString();
        if (phrase.length() == 0) {
            return null;
        }
        String padded = " " + phrase + " ";
        for (String[] pair : ALIASES) {
            if (padded.contains(" " + pair[0] + " ")) {
                return pair[1];
            }
        }
        return null;
    }
}
