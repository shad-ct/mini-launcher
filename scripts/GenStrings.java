import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;

/**
 * Self-contained replacement for gitignored tools/GenStrings.java used by CI
 * (scripts/build-ci.sh) so both master and maximum-feature build cleanly on GitHub Actions.
 */
public class GenStrings {
    private static final Set<String> KEEP_IN_ARSC = new HashSet<>(Arrays.asList("app_name", "lock_service_desc"));

    static String esc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    static String unescXml(String s) {
        s = s.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n");
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length() - 1);
        }
        return s;
    }

    static String escXml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("Usage: GenStrings <resDir> <srcDir> <outRes> <outGen>");
            System.exit(1);
        }
        Path resDir = Paths.get(args[0]);
        Path outRes = Paths.get(args[2]);
        Path outGen = Paths.get(args[3]);

        Files.walk(resDir).forEach(p -> {
            try {
                Path dst = outRes.resolve(resDir.relativize(p));
                if (Files.isDirectory(p)) Files.createDirectories(dst);
                else Files.copy(p, dst, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) { throw new UncheckedIOException(e); }
        });

        Map<String, String> map = new LinkedHashMap<>();
        try (java.util.stream.Stream<Path> st = Files.list(resDir.resolve("values"))) {
            List<Path> xmls = new ArrayList<>();
            st.filter(p -> p.toString().endsWith(".xml")).sorted().forEach(xmls::add);
            for (Path sxml : xmls) {
                Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(sxml.toFile());
                NodeList nl = doc.getElementsByTagName("string");
                if (nl.getLength() == 0) continue;
                for (int i = 0; i < nl.getLength(); i++) {
                    Element el = (Element) nl.item(i);
                    map.put(el.getAttribute("name"), unescXml(el.getTextContent()));
                }
                if (!sxml.getFileName().toString().equals("strings.xml")) {
                    Files.deleteIfExists(outRes.resolve(resDir.relativize(sxml)));
                }
            }
        }

        StringBuilder arsc = new StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n");
        for (String keep : KEEP_IN_ARSC) {
            if (map.containsKey(keep)) {
                arsc.append("    <string name=\"").append(keep).append("\">")
                    .append(escXml(map.get(keep))).append("</string>\n");
            }
        }
        arsc.append("</resources>\n");
        Files.write(outRes.resolve("values/strings.xml"), arsc.toString().getBytes(StandardCharsets.UTF_8));

        StringBuilder sb = new StringBuilder("package app.mini;\nfinal class S {\n");
        int id = 0;
        List<String> vals = new ArrayList<>();
        for (Map.Entry<String, String> en : map.entrySet()) {
            String k = en.getKey();
            if (KEEP_IN_ARSC.contains(k)) continue;
            sb.append("    static final int ").append(k).append(" = ").append(id++).append(";\n");
            vals.add(en.getValue());
        }
        sb.append("    private static final String[] T = {\n");
        for (String v : vals) sb.append("        \"").append(esc(v)).append("\",\n");
        sb.append("    };\n")
          .append("    static String g(int id) { return T[id]; }\n")
          .append("    static String g(int id, Object... a) { return String.format(java.util.Locale.ROOT, T[id], a); }\n")
          .append("}\n");
        Path sJava = outGen.resolve("app/mini/S.java");
        Files.createDirectories(sJava.getParent());
        Files.write(sJava, sb.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("GenStrings: packed " + id + " strings into S.java");
    }
}
