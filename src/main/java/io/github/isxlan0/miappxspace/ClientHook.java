// OS1 adaptation: only the verified identity hook is installed in app processes.
package io.github.isxlan0.miappxspace;

import android.util.Log;

/**
 * HyperOS 1.0 first version: in launcher/security/settings processes we only
 * teach XSpaceUserHandle.isXSpaceUserId about module slots. Badge/label hooks
 * (DisplayHooks) are skipped, so clone icons may show the stock badge or none;
 * data isolation does not depend on them. A failure here must not take down
 * the whole hook group, so installation errors are logged, not thrown.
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
    }
}
