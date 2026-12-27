package app.turkcinema;

import app.turkcinema.Models.Show;
import app.turkcinema.sources.Sources;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compare provider labels without changing the displayed title, stable URL or saved episode numbers. */
final class ShowIdentity {
    private static final Pattern YEAR = Pattern.compile("(?<![0-9])((?:19|20)[0-9]{2})(?![0-9])");
    private static final Pattern YEAR_SUFFIX = Pattern.compile(
            "\\s*[\\[(]\\s*((?:19|20)[0-9]{2})(?:\\s*[-–—]\\s*(?:19|20)[0-9]{2})?\\s*[)\\]]$");
    private static final Pattern EPISODES = Pattern.compile(
            "(?iu)(?:\\s+|\\s*[\\[(]\\s*)(?:[0-9]+\\s*сезон\\s+)?[0-9]+(?:\\s*[-–—]\\s*[0-9]+)?"
                    + "\\s*(?:серия|серии|серий|сер\\.)(?:\\s+на русском(?: языке)?)?\\s*[)\\]]?$");
    // Use explicit Latin ranges supported on API 28. A Cyrillic subtitle can name a sequel.
    private static final Pattern ORIGINAL = Pattern.compile(
            "^(.+?)(?:\\s*[\\[(]\\s*([A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ][A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ .’'\\-]*)[)\\]]"
                    + "|\\s*/\\s*([A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ][A-Za-zÀ-ÖØ-öø-ÿĀ-ɏ .’'\\-]*))\\s*$");
    private static final List<String> NUMBERS = Arrays.asList("ноль", "один", "два", "три", "четыре",
            "пять", "шесть", "семь", "восемь", "девять", "десять", "одиннадцать", "двенадцать",
            "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать",
            "девятнадцать", "двадцать");

    final Show show;
    final String name, original, numbers;
    final int year;
    final boolean categoryYear;

    ShowIdentity(Show show) {
        this.show = show;
        String value = show.title.replace('\u00a0', ' ').trim();
        String extracted = "", release = "";
        for (int i = 0; i < 3; i++) {
            Matcher date = YEAR_SUFFIX.matcher(value);
            Matcher episode = EPISODES.matcher(value);
            Matcher translation = ORIGINAL.matcher(value);
            if (date.find()) {
                release = date.group(1);
                value = value.substring(0, date.start()).trim();
            } else if (episode.find()) {
                value = value.substring(0, episode.start()).trim();
            } else if (translation.matches() && translation.group(1).codePoints().anyMatch(c -> c >= 'А' && c <= 'я')) {
                extracted = translation.group(2) == null ? translation.group(3) : translation.group(2);
                value = translation.group(1).trim();
            } else break;
        }
        String supplied = show.originalTitle.trim().isEmpty() ? extracted : show.originalTitle;
        original = supplied.isEmpty() ? "" : SearchIndex.key(supplied);
        Matcher yearMatch = YEAR.matcher(release.isEmpty() ? show.year : release);
        year = yearMatch.find() ? Integer.parseInt(yearMatch.group(1)) : 0;
        categoryYear = release.isEmpty() && year > 0 && Sources.categoryYear(show.source);
        // "Ещё 17" and "Ещё семнадцать" are the same title. Keep bare sequel numbers intact.
        String[] words = Catalog.normalized(value.replace("&", " и ")).split(" ");
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            int number = NUMBERS.indexOf(words[i]);
            if (words.length > 1 && number >= 0) words[i] = Integer.toString(number);
            if (!words[i].isEmpty() && Character.isDigit(words[i].charAt(0))) digits.append('/').append(words[i]);
        }
        numbers = digits.toString();
        name = String.join(" ", words);
    }

    boolean distinctive() {
        return name.contains(" ") && (name.length() >= 8 || !numbers.isEmpty() && name.length() >= 6);
    }
}
