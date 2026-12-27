// OS1 adaptation: identity hook everywhere, label/badge hooks in launcher.
package io.github.isxlan0.miappxspace;

import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.UserHandle;
import android.util.Log;

import java.lang.reflect.Constructor;

/**
 * HyperOS 1.0: in launcher/security/settings processes we teach
 * XSpaceUserHandle.isXSpaceUserId about module slots (998..900).
 * In the launcher (com.miui.home) we additionally distinguish clone
 * icons: label shows the manager remark name if set, otherwise the
 * original name plus a space suffix (e.g. "App\u00b7998"); icon gets
 * the stock user badge. Every hook is fail-safe: any error keeps the
 * original label/icon, so the launcher can never crash-loop from this.
 * Recent-tasks filtering lives inside MiuiHome itself and is NOT
 * hooked here until its exact filter point is verified from the APK.
 */
final class ClientHook {
    static void install(PackageContext p){
        // NEVER teach securitycore/securitycenter about module slots:
        // securitycore owns the stock dual-app list; when it saw a 998
        // clone deletion as an XSpace removal it dropped the package from
        // the dual-app list and the post-reboot reconciliation deleted the
        // 999 clone of the same package (verified on device, 1.1.5).
        if("com.miui.securitycore".equals(p.packageName)||"com.miui.securitycenter".equals(p.packageName)){
            Hooks.log(ProfileHook.TAG+": OS1 client hook intentionally skipped for "+p.packageName);
            return;
        }
        try{
            Class<?> xspace=HookReflect.findClass("miui.securityspace.XSpaceUserHandle",p.classLoader);
            HookReflect.findAndHookMethod(xspace,"isXSpaceUserId",int.class,new HookCallback(){
                @Override protected void afterHookedMethod(Param m){
                    if(m.args[0] instanceof Integer&&ProfileRpc.extra((Integer)m.args[0]))m.setResult(true);
                }
            });
            Hooks.log(ProfileHook.TAG+": OS1 client hook ready "+p.packageName+"/"+p.processName);
        }catch(Throwable error){
            Log.e(ProfileHook.TAG,"OS1 client hook skipped for "+p.packageName,error);
        }
        if("com.miui.home".equals(p.packageName)) installLauncherDisplay(p);
    }

    private static int userOf(Object item){
        try{
            Object app=item;
            try{ app=HookReflect.getObjectField(item,"applicationInfo"); }catch(Throwable ignored){}
            if(app==null)app=item;
            int uid=HookReflect.getIntField(app,"uid");
            return uid/100000;
        }catch(Throwable ignored){ return -1; }
    }
    private static String packageOf(Object item){
        try{ Object v=HookReflect.getObjectField(item,"packageName"); return v==null?"":v.toString(); }
        catch(Throwable ignored){ return ""; }
    }

    private static void installLauncherDisplay(PackageContext p){
        try{
            // MiuiHome calls ApplicationInfo/ActivityInfo.loadLabel, which
            // override PackageItemInfo.loadLabel; hooking the base class
            // (1.1.5) was bypassed by virtual dispatch. Hook both concrete
            // classes; the guard prevents double suffix when ActivityInfo
            // delegates to ApplicationInfo. Icon badge: MiuiHome already
            // badges non-owner icons (IconCache.createBadgedIconBitmap),
            // so no loadIcon hook (avoids double badges).
            HookCallback labelHook=new HookCallback(){
                @Override protected void afterHookedMethod(Param m){
                    try{
                        if(!(m.getResult() instanceof CharSequence))return;
                        int user=userOf(m.thisObject);
                        if(!CloneSlots.allowed(user))return;
                        String note=CloneNotes.get(packageOf(m.thisObject),user);
                        String base=m.getResult().toString();
                        if(!note.isEmpty()&&base.equals(note))return;
                        if(base.endsWith("\u00b7"+user))return;
                        m.setResult(note.isEmpty()?base+"\u00b7"+user:note);
                    }catch(Throwable ignored){ /* keep original label */ }
                }
            };
            for(String cls:new String[]{"android.content.pm.ApplicationInfo","android.content.pm.ActivityInfo"}){
                try{
                    Class<?> item=HookReflect.findClass(cls,p.classLoader);
                    HookReflect.findAndHookMethod(item,"loadLabel",PackageManager.class,labelHook);
                }catch(Throwable e){Log.e(ProfileHook.TAG,"label hook skipped "+cls,e);}
            }
            Hooks.log(ProfileHook.TAG+": OS1 launcher label/badge hooks ready");
        }catch(Throwable error){
            Log.e(ProfileHook.TAG,"OS1 launcher display hooks skipped",error);
        }
    }
}
