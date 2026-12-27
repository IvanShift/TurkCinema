package app.turkcinema;

import org.junit.Test;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

/** Compare source XML directly on the host JVM, before Android can fall back to English. */
public class ResourceParityTest {
    @Test public void englishAndRussianHaveMatchingKeysAndArguments() throws Exception {
        Path res = Path.of("src/main/res");
        if (!Files.isDirectory(res)) res = Path.of("app").resolve(res);
        Map<String, List<String>> en = read(res.resolve("values"));
        Map<String, List<String>> ru = read(res.resolve("values-ru"));
        assertFalse("No translatable resources in " + res, en.isEmpty());
        Set<String> keys = new TreeSet<>(en.keySet());
        keys.addAll(ru.keySet());
        List<String> differences = new ArrayList<>();
        for (String key : keys) {
            if (!Objects.equals(en.get(key), ru.get(key)))
                differences.add(key + " EN=" + en.get(key) + " RU=" + ru.get(key));
        }
        assertTrue(String.join("\n", differences), differences.isEmpty());
    }

    private Map<String, List<String>> read(Path dir) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var parser = factory.newDocumentBuilder();
        Map<String, List<String>> result = new TreeMap<>();
        try (var files = Files.newDirectoryStream(dir, "*.xml")) {
            for (Path file : files) {
                var nodes = parser.parse(file.toFile()).getDocumentElement().getChildNodes();
                for (int i = 0; i < nodes.getLength(); i++) {
                    if (!(nodes.item(i) instanceof Element entry)
                            || "false".equals(entry.getAttribute("translatable"))) continue;
                    String key = entry.getTagName() + "/" + entry.getAttribute("name");
                    if (entry.getTagName().equals("string")) {
                        add(result, file, key, entry);
                    } else if (entry.getTagName().equals("string-array")) {
                        var items = entry.getElementsByTagName("item");
                        assertTrue("Empty " + key + " in " + file, items.getLength() > 0);
                        for (int j = 0; j < items.getLength(); j++)
                            add(result, file, key + "[" + j + "]", (Element) items.item(j));
                    }
                }
            }
        }
        return result;
    }

    private static final Pattern FORMAT = Pattern.compile(
            "%(?:([1-9]\\d*)\\$)?([-#+ 0,(<]*)\\d*(?:\\.\\d+)?([bBhHsScCdoxXeEfgGaA%n]|[tT][a-zA-Z])");

    private void add(Map<String, List<String>> result, Path file, String key, Element entry) {
        String where = file + " " + key;
        String value = entry.getTextContent();
        assertFalse("Empty " + where, value.isBlank());
        List<String> args = new ArrayList<>();
        assertNull("Duplicate " + where, result.put(key, args));
        if ("false".equals(entry.getAttribute("formatted"))) return;

        // Number implicit arguments separately from explicit positions. Ignore %% and %n.
        var format = FORMAT.matcher(value);
        int implicit = 0;
        String previous = null;
        for (int at = value.indexOf('%'); at >= 0; at = value.indexOf('%', format.end())) {
            assertTrue("Invalid format in " + where, format.region(at, value.length()).lookingAt());
            String type = format.group(3);
            if (type.equals("%") || type.equals("n")) continue;
            if (format.group(2).contains("<")) assertNotNull("Missing previous argument in " + where, previous);
            else previous = format.group(1) == null ? String.valueOf(++implicit) : format.group(1);
            args.add(previous + "$" + type);
        }
        // A translation can reorder numbered arguments but must preserve repeated uses.
        Collections.sort(args);
    }
}
