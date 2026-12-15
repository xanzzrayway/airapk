package my.id.airlva;

import java.util.ArrayList;
import java.util.List;

final class Project {
    String id, name, mode; // mode: label ("Buat Website", "Chat Santai", "Buat kode") atau null
    boolean loaded;
    final List<Msg> msgs = new ArrayList<>();

    Project(String id, String name, String mode) {
        this.id = id;
        this.name = name;
        this.mode = mode;
    }

    String key() {
        if ("Buat Website".equals(mode)) return "website";
        if ("Buat kode".equals(mode)) return "code";
        return "chat";
    }
}

final class Msg {
    String role, text, mode; // role: "u" | "a"; mode: website|chat|code
    boolean err, live, anim;
    long id; // id baris di database
    String thought = ""; // ringkasan pikiran asli dari model
    long thinkMs; // lama berpikir asli
    boolean open;
    long t0; // waktu pesan dikirim
    int think; // detik "memikirkan"
    float shown; // jumlah huruf yang sudah muncul

    Msg(String role, String text, String mode) {
        this.role = role;
        this.text = text;
        this.mode = mode;
    }
}

/** Penampung data besar antar-layar (menghindari batas ukuran Intent). */
final class Hold {
    static String title = "", lang = "", code = "", desc = "";
    static boolean runnable;
    static long codeId;
    static boolean liked;
}
