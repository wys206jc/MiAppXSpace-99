package io.github.isxlan0.miappxspace;

import android.os.SystemClock;

/** A background CLONE must also be visible on the owner's display to show activities. */
final class ProfileStartup {
    static void boot(Object activityManager,Object userManager,int id)throws Exception{
        if(id<CloneRegistry.MIN||id>999)throw new IllegalArgumentException("Invalid XSpace profile: "+id);
        // OS1: ActivityManagerService.startProfile(int) exists on this ROM
        // (verified in services.jar). When called from system_server the
        // activity manager object is the local service, so reflection finds
        // it; from a root app_process it is a binder proxy without that
        // method, so fall back to startUserInBackground(int).
        boolean started;
        try{
            started=Boolean.TRUE.equals(Reflect.call(activityManager,"startProfile",id));
        }catch(NoSuchMethodException missing){
            started=Boolean.TRUE.equals(Reflect.call(activityManager,"startUserInBackground",id));
        }
        if(!started)throw new IllegalStateException("Cannot start XSpace "+id);
        for(int i=0;i<100;i++){
            // isUserVisible does not exist on Android 13; unlocked is the
            // strongest check available here. Visibility is proven on device
            // by actually launching the clone.
            if(Boolean.TRUE.equals(Reflect.call(userManager,"isUserUnlocked",id)))return;
            SystemClock.sleep(100);
        }
        throw new IllegalStateException("分身空间未解锁："+id);
    }
}
