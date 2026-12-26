package app.turkcinema.updates;

import java.util.regex.Pattern;

/** Only the two named sections and simple list items are part of the TV release notes format. */
public final class ReleaseNotes {
    private static final int MAX_INPUT = 128 * 1024;
    private static final int MAX_TEXT = 6000;
    private static final Pattern COMMENTS = Pattern.compile("(?s)<!--.*?(?:-->|\\z)");
    private static final Pattern LINKS = Pattern.compile("!?\\[([^\\[\\]]*)]\\([^()]*(?:\\([^()]*\\)[^()]*){0,4}\\)");
    private static final Pattern TAGS = Pattern.compile("<[^<>]*>");
    private static final Pattern URLS = Pattern.compile("(?i)(?:[a-z]{2,12}://|//|www\\.|\\b(?:mailto|javascript|data):"
            + "|\\b(?:[a-z0-9-]{1,63}\\.){1,8}(?:[a-z]{2,24}/|(?:com|net|org|ru|cc|pro|io)\\b))\\S*");
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Cc}\\p{Cf}]+");
    private final String ru, en;

    private ReleaseNotes(StringBuilder russian, StringBuilder english) {
        ru = limit(russian);
        en = limit(english);
    }

    public String text(String language) {
        return "ru".equals(language) ? ru : "en".equals(language) ? en : "";
    }

    public static ReleaseNotes parse(String markdown) {
        if (markdown == null || markdown.length() > MAX_INPUT) markdown = "";
        StringBuilder russian = new StringBuilder(), english = new StringBuilder(), section = null;
        String fence = null;
        for (String raw : COMMENTS.matcher(markdown).replaceAll("").split("[\\r\\n]+")) {
            String line = raw.trim();
            if (fence != null) {
                if (line.startsWith(fence)) fence = null;
            } else if (line.startsWith("```") || line.startsWith("~~~")) {
                fence = line.substring(0, 3);
            } else if (line.startsWith("#") && !line.startsWith("###")) {
                section = "## Русский".equals(line) ? russian : "## English".equals(line) ? english : null;
            } else if (section != null && section.length() <= MAX_TEXT && line.length() > 2
                    && "-*+".indexOf(line.charAt(0)) >= 0 && Character.isWhitespace(line.charAt(1))) {
                String item = plain(line.substring(2));
                if (!item.isEmpty()) {
                    if (section.length() > 0) section.append('\n');
                    section.append("• ").append(item);
                }
            }
        }
        return new ReleaseNotes(russian, english);
    }

    private static String plain(String item) {
        String text = LINKS.matcher(item).replaceAll("$1");
        text = TAGS.matcher(text).replaceAll("");
        text = URLS.matcher(text).replaceAll("");
        text = text.replace("*", "").replace("_", "").replace("`", "");
        return SPACES.matcher(text).replaceAll(" ").trim();
    }

    private static String limit(StringBuilder text) {
        if (text.length() <= MAX_TEXT) return text.toString();
        int end = MAX_TEXT - 1;
        int boundary = text.lastIndexOf(" ", end);
        if (boundary > end - 100) end = boundary;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end).trim() + "…";
    }
}
