package io.github.isxlan0.miappxspace;

import android.os.SystemClock;

/** A background CLONE must also be visible on the owner's display to show activities. */
final class ProfileStartup {
    static boolean unlocked(Object userManager,int id){
        try{return Boolean.TRUE.equals(Reflect.call(userManager,"isUserUnlocked",id));}
        catch(Exception e){return false;}
    }
    static boolean start(Object activityManager,int id){
        // OS1: ActivityManagerService.startProfile(int) exists on this ROM
        // (verified in services.jar). When called from system_server the
        // activity manager object is the local service, so reflection finds
        // it; from a root app_process it is a binder proxy without that
        // method, so fall back to startUserInBackground(int).
        try{
            return Boolean.TRUE.equals(Reflect.call(activityManager,"startProfile",id));
        }catch(NoSuchMethodException missing){
            try{return Boolean.TRUE.equals(Reflect.call(activityManager,"startUserInBackground",id));}
            catch(Exception e){return false;}
        }catch(Exception e){return false;}
    }
    static void boot(Object activityManager,Object userManager,int id)throws Exception{
        if(id<CloneRegistry.MIN||id>999)throw new IllegalArgumentException("Invalid XSpace profile: "+id);
        if(unlocked(userManager,id))return;
        // 1.1.15 recovery: 1.1.14 stopped the profile to recreate its
        // media volume; after stopProfile the clone's CE storage stays
        // locked and startProfile alone does not unlock it, so clones
        // failed to open with "分身空间未解锁". A CLONE profile shares
        // the parent credential, so unlockUser with empty tokens (dex:
        // ActivityManagerService.unlockUser(I[B[BLIProgressListener;)Z)
        // unlocks it without user input. Start, unlock, wait; retry once.
        for(int attempt=0;attempt<2;attempt++){
            start(activityManager,id);
            for(int i=0;i<30;i++){
                if(unlocked(userManager,id))return;
                SystemClock.sleep(100);
            }
            try{Reflect.call(activityManager,"unlockUser",id,null,null,null);}
            catch(Throwable e){android.util.Log.e(ProfileHook.TAG,"unlockUser "+id+" failed",e);}
            for(int i=0;i<100;i++){
                if(unlocked(userManager,id))return;
                SystemClock.sleep(100);
            }
        }
        throw new IllegalStateException("分身空间未解锁："+id+"，请重启手机后再打开分身");
    }
}
