# airapk

Aplikasi Android AirLva, native Material You (Material 3), tanpa WebView.

- Android 12+: warna dinamis dari wallpaper. Di bawahnya: palet wine red + krem.
- Login Google lewat browser, kembali ke aplikasi lewat `airlva://auth`
  (tambahkan `airlva://auth` di Supabase > Authentication > URL Configuration > Redirect URLs).
- Backend memakai https://airlva.my.id (/api/config, /api/chat) dan Supabase yang sama dengan situs.
- Build APK: GitHub > Actions > Build APK (jalan otomatis saat push, atau Run workflow).
