package my.id.airlva;

import java.text.NumberFormat;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pemrosesan format balasan AI (<tugas>/<hasil>, blok kode) dan format angka/waktu. */
final class Fmt {
    static final class Parsed {
        final List<String> tasks = new ArrayList<>();
        boolean has;
        String hasil = "";
        final List<String> saran = new ArrayList<>();
    }

    static final class Code {
        String lang = "";
        String body = "";
    }

    static Parsed parse(String raw) {
        String s = raw.replaceAll("<[^>\\n]{0,20}\\z", "");
        Parsed p = new Parsed();
        Matcher t = Pattern.compile("<tugas>([\\s\\S]*?)(?:</tugas>|\\z)").matcher(s);
        boolean hasT = t.find();
        if (hasT) {
            for (String ln : t.group(1).split("\n")) {
                String x = ln.replaceAll("^\\s*(?:[-*\u2022]|\\d+[.)])\\s*", "").trim();
                if (!x.isEmpty() && x.indexOf('<') < 0 && x.indexOf('>') < 0) p.tasks.add(x);
            }
        }
        Matcher sg = Pattern.compile("<saran>([\\s\\S]*?)(?:</saran>|\\z)").matcher(s);
        if (sg.find()) {
            for (String ln : sg.group(1).split("\n")) {
                String y = ln.replaceAll("^\\s*(?:[-*\u2022]|\\d+[.)])\\s*", "").trim();
                if (!y.isEmpty() && y.indexOf('<') < 0 && y.indexOf('>') < 0 && p.saran.size() < 4) p.saran.add(y);
            }
        }
        Matcher h = Pattern.compile("<hasil>([\\s\\S]*?)(?:</hasil>|\\z)").matcher(s);
        boolean hasH = h.find();
        String st = s.trim();
        p.has = hasH || (!hasT && !st.isEmpty() && !st.startsWith("<"));
        String hasil = hasH ? h.group(1) : (hasT ? "" : s.replaceAll("<saran>[\\s\\S]*", ""));
        p.hasil = hasil.replaceFirst("^\\n+", "");
        return p;
    }

    static Code best(String text) {
        String[] parts = text.split("```", -1);
        Code best = new Code();
        for (int i = 1; i < parts.length; i += 2) {
            String p = parts[i];
            int nl = p.indexOf('\n');
            String lang = (nl >= 0 ? p.substring(0, nl) : p).trim().toLowerCase();
            String body = nl >= 0 ? p.substring(nl + 1).replaceAll("\\n$", "") : "";
            if (body.length() > best.body.length()) {
                best.lang = lang;
                best.body = body;
            }
        }
        return best;
    }

    /** Teks di luar blok kode. */
    static String plain(String hasil) {
        String[] parts = hasil.split("```", -1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i += 2) {
            String t = parts[i].trim();
            if (t.isEmpty()) continue;
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(t);
        }
        return sb.toString().replaceAll("`{1,2}$", "");
    }

    static String artTitle(String mode, Code c) {
        if ("website".equals(mode) || "html".equals(c.lang)) {
            Matcher m = Pattern.compile("<title>([^<]{1,60})</title>", Pattern.CASE_INSENSITIVE).matcher(c.body);
            if (m.find() && !m.group(1).trim().isEmpty()) return m.group(1).trim();
            return "Website";
        }
        return "Kode" + (c.lang.isEmpty() ? "" : " " + c.lang);
    }

    static boolean runnable(String lang, String code) {
        if ("html".equals(lang)) return true;
        return Pattern.compile("<!doctype html|<html[\\s>]|<body[\\s>]|<script[\\s>]", Pattern.CASE_INSENSITIVE).matcher(code == null ? "" : code).find();
    }

    static String num(long n) {
        return NumberFormat.getInstance(new Locale("id", "ID")).format(n);
    }

    static String hhmm(String iso) {
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));
        } catch (Exception e) {
            return "";
        }
    }

    static String initial(String n) {
        if (n == null) return "?";
        n = n.trim();
        return n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase();
    }
}
