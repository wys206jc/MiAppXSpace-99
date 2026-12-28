package io.github.isxlan0.miappxspace;
final class SystemAppSet{
 // 1.2.0: parity evidence (998 working like 999) showed the full system
 // set installed, not just MediaProvider. ExternalStorage was NOT
 // installed in either 998 or 999 while volumes were MOUNTED, so it is
 // deliberately excluded. Camera package never installed (1.1.14).
 static final String[] PACKAGES={
  "com.android.providers.media.module","com.android.permissioncontroller",
  "com.android.providers.settings","com.android.systemui","com.android.keychain",
  "com.android.providers.downloads","com.android.documentsui",
  "com.android.providers.calendar","com.android.providers.contacts",
  "com.android.mms.service","com.miui.analytics","com.miui.system",
  "com.xiaomi.xmsf","com.miui.securityinputmethod"};
 static boolean blocked(String p){return p.contains("securitycore")||p.contains("camera")||p.contains("lsposed")||p.contains("magisk")||p.equals("com.miuiclone.manager");}
}
