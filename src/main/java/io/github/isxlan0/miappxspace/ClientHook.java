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
            Class<?> item=HookReflect.findClass("android.content.pm.PackageItemInfo",p.classLoader);
            HookReflect.findAndHookMethod(item,"loadLabel",PackageManager.class,new HookCallback(){
                @Override protected void afterHookedMethod(Param m){
                    try{
                        if(!(m.getResult() instanceof CharSequence))return;
                        int user=userOf(m.thisObject);
                        if(!CloneSlots.allowed(user))return;
                        String note=CloneNotes.get(packageOf(m.thisObject),user);
                        String base=m.getResult().toString();
                        m.setResult(note.isEmpty()?base+"\u00b7"+user:note);
                    }catch(Throwable ignored){ /* keep original label */ }
                }
            });
            HookReflect.findAndHookMethod(item,"loadIcon",PackageManager.class,new HookCallback(){
                @Override protected void afterHookedMethod(Param m){
                    try{
                        if(!(m.getResult() instanceof Drawable))return;
                        int user=userOf(m.thisObject);
                        if(!CloneSlots.allowed(user))return;
                        PackageManager pm=(PackageManager)m.args[0];
                        Constructor<UserHandle> ctor=UserHandle.class.getDeclaredConstructor(int.class);
                        ctor.setAccessible(true);
                        Drawable badged=pm.getUserBadgedIcon((Drawable)m.getResult(),ctor.newInstance(user));
                        if(badged!=null)m.setResult(badged);
                    }catch(Throwable ignored){ /* keep original icon */ }
                }
            });
            Hooks.log(ProfileHook.TAG+": OS1 launcher label/badge hooks ready");
        }catch(Throwable error){
            Log.e(ProfileHook.TAG,"OS1 launcher display hooks skipped",error);
        }
    }
}
