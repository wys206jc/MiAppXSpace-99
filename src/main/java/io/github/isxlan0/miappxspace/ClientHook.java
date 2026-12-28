// OS1 adaptation: identity hook everywhere, label/badge hooks in launcher.
package io.github.isxlan0.miappxspace;

import android.content.Context;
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
        if("com.android.systemui".equals(p.packageName)) installSystemUiGuard(p);
    }

    // Notification black-screen fix (logcat-verified 1.1.7): a module-clone
    // notification makes SystemUI ToastUI call
    // createContextAsUser(moduleUser) for its own package, which is not
    // installed for that user -> IllegalStateException "Own package not
    // found" -> SystemUI crashes -> keyguard/black screen, unlock returns
    // to the clone. Map module slots to owner for SystemUI's own context
    // creation only; fail-safe keeps original behavior on any error.
    private static void installSystemUiGuard(PackageContext p){
        try{
            Class<?> contextImpl=HookReflect.findClass("android.app.ContextImpl",p.classLoader);
            HookReflect.findAndHookMethod(contextImpl,"createContextAsUser",UserHandle.class,int.class,new HookCallback(){
                @Override protected void beforeHookedMethod(Param m){
                    try{
                        if(!(m.args[0] instanceof UserHandle))return;
                        Object id=HookReflect.callMethod(m.args[0],"getIdentifier");
                        if(id instanceof Integer&&CloneSlots.allowed((Integer)id)){
                            Constructor<?> ctor=UserHandle.class.getConstructor(int.class);
                            m.args[0]=ctor.newInstance(0);
                        }
                    }catch(Throwable ignored){ /* keep original user */ }
                }
            });
            Hooks.log(ProfileHook.TAG+": OS1 SystemUI context guard ready");
        }catch(Throwable e){Log.e(ProfileHook.TAG,"SystemUI context guard skipped",e);}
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

    private static String stripSuffix(String name,int user){
        String out=name;
        while(out.endsWith("\u00b7"+user)||out.endsWith("."+user))
            out=out.substring(0,out.length()-String.valueOf(user).length()-1);
        return out;
    }
    private static String decorate(String base,String pkg,int user){
        if(base==null||!CloneSlots.allowed(user))return base;
        // Remark shows as-is, never with a space suffix. The DB title may
        // already hold the remark (write-back guard) or a suffixed name;
        // strip suffixes first so "remark.998" cannot appear when the
        // note lookup races the launcher rebind (device-verified).
        String note=CloneNotes.get(pkg,user);
        if(!note.isEmpty())return stripSuffix(note,user);
        String stripped=stripSuffix(base,user);
        // Server-side DisplayHooks may already have replaced the title
        // with the remark while this hook's package lookup missed (or
        // the notes file is unreadable here); never suffix a remark.
        if(CloneNotes.isNoteForUser(stripped,user))return stripped;
        // 1.1.14: isNoteForUser still missed on device (notes file
        // unreadable from the launcher / stale cache), leaving
        // "remark\u00b7998". A DB title that already carries the space
        // suffix and whose stripped form ends in a digit is a remark
        // name plus our suffix, not an original label: drop the tail
        // unconditionally. Original labels ending in a digit are rare
        // and still keep the clone badge for distinction.
        if(!stripped.equals(base)&&stripped.length()>0
                &&Character.isDigit(stripped.charAt(stripped.length()-1)))
            return stripped;
        return ParitySettings.get("name.number",true)?stripped+"\u00b7"+user:stripped;
    }
    private static int itemUserId(Object item){
        try{ Object v=HookReflect.callMethod(item,"getUserId"); if(v instanceof Integer)return (Integer)v; }catch(Throwable ignored){}
        try{
            Object u=HookReflect.callMethod(item,"getUser");
            if(u instanceof UserHandle){
                Object id=HookReflect.callMethod(u,"getIdentifier"); // hidden API
                if(id instanceof Integer)return (Integer)id;
            }
        }catch(Throwable ignored){}
        return userOf(item);
    }
    private static String itemPackage(Object item){
        try{ Object v=HookReflect.callMethod(item,"getPackageName"); if(v!=null)return v.toString(); }catch(Throwable ignored){}
        try{
            Object cn=HookReflect.callMethod(item,"getComponentName");
            if(cn!=null){ Object v=HookReflect.callMethod(cn,"getPackageName"); if(v!=null)return v.toString(); }
        }catch(Throwable ignored){}
        // ShortcutInfo may only carry the launch intent; without the
        // package the remark lookup misses and only the suffix shows,
        // so remark edits appear to need a clone rebuild (1.1.10).
        try{
            Object intent=HookReflect.getObjectField(item,"intent");
            if(intent!=null){
                Object cn=HookReflect.callMethod(intent,"getComponent");
                if(cn!=null){ Object v=HookReflect.callMethod(cn,"getPackageName"); if(v!=null)return v.toString(); }
                Object v=HookReflect.callMethod(intent,"getPackage");
                if(v!=null)return v.toString();
            }
        }catch(Throwable ignored){}
        return packageOf(item);
    }

    private static void installLauncherDisplay(PackageContext p){
        // Dex-verified on MiuiHomeT RELEASE-4.39.12.6889: existing desktop
        // icons read their title from the favorites DB (ItemInfo.getTitle /
        // ShortcutInfo.getTitle(Context)); the app drawer uses
        // LauncherActivityInfo.getLabel(). loadLabel hooks (1.1.6) were
        // never on those paths, so titles stayed original on device.
        // Icon badge: MiuiHome already badges non-owner icons, no icon hook.
        HookCallback titleHook=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(!(m.getResult() instanceof CharSequence))return;
                    int user=itemUserId(m.thisObject);
                    if(!CloneSlots.allowed(user))return;
                    m.setResult(decorate(m.getResult().toString(),itemPackage(m.thisObject),user));
                }catch(Throwable ignored){ /* keep original title */ }
            }
        };
        // Guard the DB write-back (checkAllAppsLabel) so it cannot restore
        // the plain name over the decorated one.
        HookCallback writeGuard=new HookCallback(){
            @Override protected void beforeHookedMethod(Param m){
                try{
                    if(m.args.length==0||!(m.args[0] instanceof CharSequence))return;
                    int user=itemUserId(m.thisObject);
                    if(!CloneSlots.allowed(user))return;
                    m.args[0]=decorate(m.args[0].toString(),itemPackage(m.thisObject),user);
                }catch(Throwable ignored){ /* keep original write */ }
            }
        };
        try{
            Class<?> lai=HookReflect.findClass("android.content.pm.LauncherActivityInfo",p.classLoader);
            HookReflect.findAndHookMethod(lai,"getLabel",titleHook);
        }catch(Throwable e){Log.e(ProfileHook.TAG,"LauncherActivityInfo.getLabel hook skipped",e);}
        try{
            Class<?> item=HookReflect.findClass("com.miui.home.launcher.ItemInfo",p.classLoader);
            HookReflect.findAndHookMethod(item,"getTitle",titleHook);
        }catch(Throwable e){Log.e(ProfileHook.TAG,"ItemInfo.getTitle hook skipped",e);}
        try{
            Class<?> shortcut=HookReflect.findClass("com.miui.home.launcher.ShortcutInfo",p.classLoader);
            HookReflect.findAndHookMethod(shortcut,"getTitle",Context.class,titleHook);
            HookReflect.findAndHookMethod(shortcut,"setTitleAndUpdateDB",CharSequence.class,Context.class,writeGuard);
            HookReflect.findAndHookMethod(shortcut,"setLabelAndUpdateDB",CharSequence.class,Context.class,writeGuard);
        }catch(Throwable e){Log.e(ProfileHook.TAG,"ShortcutInfo title hooks skipped",e);}
        // Keep loadLabel hooks for any other label path in the launcher.
        HookCallback labelHook=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(!(m.getResult() instanceof CharSequence))return;
                    int user=userOf(m.thisObject);
                    if(!CloneSlots.allowed(user))return;
                    m.setResult(decorate(m.getResult().toString(),packageOf(m.thisObject),user));
                }catch(Throwable ignored){ /* keep original label */ }
            }
        };
        for(String cls:new String[]{"android.content.pm.ApplicationInfo","android.content.pm.ActivityInfo"}){
            try{
                Class<?> item=HookReflect.findClass(cls,p.classLoader);
                HookReflect.findAndHookMethod(item,"loadLabel",PackageManager.class,labelHook);
            }catch(Throwable e){Log.e(ProfileHook.TAG,"label hook skipped "+cls,e);}
        }
        Hooks.log(ProfileHook.TAG+": OS1 launcher title hooks ready");
    }
}
