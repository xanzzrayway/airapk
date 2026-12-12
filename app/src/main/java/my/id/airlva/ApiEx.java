package my.id.airlva;

import java.io.IOException;

final class ApiEx extends IOException {
    final int code;

    ApiEx(int code, String msg) {
        super(msg);
        this.code = code;
    }
}
