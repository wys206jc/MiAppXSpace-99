// OS1 adaptation: conservative routing for HyperOS 1.0 (Android 13).
// Upstream/modifications keep their original licenses; see LICENSE files.
package io.github.isxlan0.miappxspace;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.util.Log;

/**
 * HyperOS 1.0 routing is deliberately minimal.
 *
 * The OS4 resolver logic depends on helper methods/fields that do not exist on
 * com.miui.server.xspace.XSpaceManagerServiceStub, so it is not ported. Here we
 * only intervene when a module slot (998..900) is the explicit target or the
 * caller: the stock code hard-codes the single XSpace user (999) and would
 * otherwise divert or reject launches for the extra slots. Everything else —
 * including all stock 999 behaviour — runs the original ROM logic untouched.
 *
 * Whether the native router fully accepts the extra slots can only be proven
 * on device; the first test creates a single clone with a harmless app.
 */
final class ProfileRouting {
    private static boolean clone(int user){return user==999||ProfileHook.extra(user);}
    static boolean crossUser(int from,int to){
        return (from==0||clone(from))&&(to==0||clone(to))&&(ProfileHook.extra(from)||ProfileHook.extra(to));
    }

    /**
     * checkXSpaceControl(Context, ActivityInfo, Intent, boolean, int, int,
     * String, int, SafeActivityOptions) -> Intent
     * args[5] is the target user, args[7] is the calling uid (verified layout
     * matches the OS4 assumption on this ROM).
     */
    static void check(HookCallback.Param m){
        if(!(m.args[2] instanceof Intent))return;
        Intent intent=(Intent)m.args[2];
        int target=m.args[5] instanceof Integer?(Integer)m.args[5]:-1;
        int caller=m.args[7] instanceof Integer?((Integer)m.args[7])/100000:-1;
        if(ProfileHook.extra(target)||ProfileHook.extra(caller)){
            Log.i(ProfileHook.TAG,"OS1 routing check pass-through target="+target+" caller="+caller);
            m.setResult(intent);
        }
    }

    /**
     * resolveXSpaceIntent(ActivityInfo, Intent, ActivityTaskSupervisor,
     * ProfilerInfo, String, int, int, String, int) -> ActivityInfo (9 args).
     * The exact target/caller positions are not statically certain, so we scan
     * the int arguments: only when one of them is a module slot do we return
     * the already-resolved ActivityInfo unchanged instead of letting the stock
     * single-XSpace logic rewrite it. Otherwise the original method runs.
     */
    static void resolve(HookCallback.Param m){
        if(!(m.args[0] instanceof ActivityInfo))return;
        boolean moduleSlot=false;
        for(int i=5;i<m.args.length;i++){
            if(m.args[i] instanceof Integer&&ProfileHook.extra((Integer)m.args[i])){moduleSlot=true;break;}
        }
        if(moduleSlot){
            Log.i(ProfileHook.TAG,"OS1 routing resolve pass-through");
            m.setResult(m.args[0]);
        }
    }
}
