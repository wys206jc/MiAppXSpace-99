// Modifications Copyright (c) 2026 RikkaX | https://github.com/Rikka06/MiAppXSpace-99
// PolyForm Noncommercial License 1.0.0 (noncommercial only; upstream isxlan0/MiAppRepeatedlyPass is MIT)
package io.github.isxlan0.miappxspace;

import android.os.*;
import android.content.pm.ApplicationInfo;
import java.io.*;
import java.nio.channels.FileLock;
import java.util.*;
import java.util.concurrent.*;


/** Runs with system identity. Mutations are restricted to the original SecurityCore process. */
final class ProfileBackend {
    static Object ums,pm,am;
    static Object service(String name,String type)throws Exception{
        IBinder b=(IBinder)Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,name);
        return Class.forName(type+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,b);
    }
    static Object user(int id)throws Exception{return Reflect.call(ums,"getUserInfo",id);}
    static Object field(Object o,String name)throws Exception{return o.getClass().getField(name).get(o);}
    static boolean installed(String pkg,int id)throws Exception{
        ApplicationInfo app=(ApplicationInfo)Reflect.call(pm,"getApplicationInfo",pkg,0L,id);
        return app!=null&&(app.flags&ApplicationInfo.FLAG_INSTALLED)!=0;
    }
    static void verify(int id,Properties p)throws Exception{
        Object u=user(id);
        if(u==null||!CloneRegistry.TYPE.equals(field(u,"userType"))||!Integer.valueOf(0).equals(field(u,"profileGroupId"))||(((Integer)field(u,"flags"))&CloneRegistry.FLAG)==0||Boolean.TRUE.equals(field(u,"partial")))throw new SecurityException("Invalid XSpace CLONE "+id);
        if(id!=999&&!field(u,"serialNumber").toString().equals(p.getProperty("space."+id)))throw new SecurityException("Unowned XSpace profile "+id);
    }
    static int[] spaces(Properties p)throws Exception{
        ArrayList<Integer> list=new ArrayList<>();
        for(int id=CloneRegistry.MAX;id>=CloneRegistry.MIN;id--)if(CloneRegistry.extra(id,p))try{verify(id,p);list.add(id);}catch(Exception ignored){}
        int[] result=new int[list.size()];for(int i=0;i<result.length;i++)result[i]=list.get(i);return result;
    }
    static boolean stockInstalled(String pkg)throws Exception{
        return user(CloneSlots.STOCK)!=null&&installed(pkg,CloneSlots.STOCK);
    }
    static int[] moduleInstances(String pkg,Properties p)throws Exception{
        ArrayList<Integer> list=new ArrayList<>();
        for(int id:spaces(p))if(installed(pkg,id))list.add(id);
        int[] result=new int[list.size()];for(int i=0;i<result.length;i++)result[i]=list.get(i);return result;
    }
    static int[] instances(String pkg,Properties p)throws Exception{
        ArrayList<Integer> list=new ArrayList<>();
        if(user(0)!=null&&installed(pkg,0))list.add(0);
        if(stockInstalled(pkg))list.add(CloneSlots.STOCK);
        for(int id:moduleInstances(pkg,p))list.add(id);
        int[] result=new int[list.size()];for(int i=0;i<result.length;i++)result[i]=list.get(i);return result;
    }
    static void boot(int id)throws Exception{
        ProfileStartup.boot(am,ums,id);
    }
    static boolean trusted(int uid,int pid){
        if(uid==0)return true;
        if(uid!=1000)return false;
        try(FileInputStream in=new FileInputStream("/proc/"+pid+"/cmdline")){
            byte[] bytes=new byte[256];int n=in.read(bytes);int end=0;while(end<n&&bytes[end]!=0)end++;
            String process=new String(bytes,0,end,"UTF-8");
            return process.equals("com.miui.securitycore")||process.equals("com.miui.securitycore.remote")||process.startsWith("com.miui.securitycore:");
        }catch(IOException e){return false;}
    }
    static boolean settings(int uid,int pid){
        if(uid!=1000)return false;
        try(FileInputStream in=new FileInputStream("/proc/"+pid+"/cmdline")){
            byte[] bytes=new byte[256];int n=in.read(bytes),end=0;while(end<n&&bytes[end]!=0)end++;
            return "com.android.settings".equals(new String(bytes,0,end,"UTF-8"));
        }catch(IOException e){return false;}
    }
    static void install(ClassLoader loader)throws Exception{
        Class<?> stub=HookReflect.findClass("android.os.IUserManager$Stub",loader);
        if(Hooks.hookAllMethods(stub,"onTransact",new HookCallback(){
            @Override protected void beforeHookedMethod(Param hook)throws Throwable{
                if(Integer.valueOf(0x00584302).equals(hook.args[0])){
                    Parcel in=(Parcel)hook.args[1],reply=(Parcel)hook.args[2];
                    try{
                        in.enforceInterface("android.os.IUserManager");int id=in.readInt();in.enforceNoDataAvail();
                        long token=Binder.clearCallingIdentity();boolean owned=false;
                        try{ums=hook.thisObject;Properties p=CloneRegistry.read();if(CloneRegistry.extra(id,p)){verify(id,p);owned=true;}}finally{Binder.restoreCallingIdentity(token);}
                        reply.writeNoException();reply.writeInt(owned?1:0);
                    }catch(Throwable e){reply.writeException(new SecurityException(e.toString()));}
                    hook.setResult(true);return;
                }
                if(!Integer.valueOf(ProfileRpc.TRANSACTION).equals(hook.args[0]))return;
                Parcel data=(Parcel)hook.args[1],reply=(Parcel)hook.args[2];
                Bundle result=new Bundle();long identity=0;boolean cleared=false;
                try{
                    data.enforceInterface(ProfileRpc.TOKEN);
                    String op=data.readString(),pkg=data.readString();int id=data.readInt();
                    String extra=data.dataAvail()>0?data.readString():null;data.enforceNoDataAvail();
                    boolean readonly="spaces".equals(op);
                    // OS1 v1: mutations only from root (manager via su) or
                    // SecurityCore. Notification-policy ops are not offered.
                    if(!readonly&&!trusted(Binder.getCallingUid(),Binder.getCallingPid()))throw new SecurityException("Only root or owner SecurityCore may manage XSpace");
                    if(!readonly)RuntimeHealth.requireReady();
                    ums=hook.thisObject;
                    identity=Binder.clearCallingIdentity();cleared=true;
                    if(pm==null)pm=service("package","android.content.pm.IPackageManager");
                    if(am==null)am=service("activity","android.app.IActivityManager");
                    synchronized(ProfileBackend.class){
                        if(readonly){
                            result.putIntArray("ids",spaces(CloneRegistry.read()));
                            result.putString("version",BuildConfig.VERSION_NAME);
                        }
                        else if("instances".equals(op)||"stock-instance".equals(op)||"module-instances".equals(op)||"perm-state".equals(op))execute(op,pkg,id,extra,CloneRegistry.read(),result);
                        else try(FileOutputStream out=new FileOutputStream(new File(Registry.DIR,"profile-control.lock"),true);FileLock lock=out.getChannel().lock()){
                            execute(op,pkg,id,extra,CloneRegistry.read(),result);
                        }
                    }
                }catch(Throwable e){
                    Throwable cause=e;while(cause.getCause()!=null)cause=cause.getCause();
                    result.putString("error",cause.toString());android.util.Log.e(ProfileHook.TAG,"System RPC refused/failed",e);
                }finally{if(cleared)Binder.restoreCallingIdentity(identity);}
                reply.writeNoException();reply.writeBundle(result);hook.setResult(true);
            }
        }).isEmpty())throw new IllegalStateException("XSpace system endpoint missing");
    }

    // Recents fix: dumpsys showed the 998 task present in the system list
    // (inRecents=true) but mUserSetupComplete=false, unlike 999; MiuiHome's
    // UserSetupCompleteHelper then hides it. Mark module spaces setup-complete
    // like the stock clone. Fail-safe: never break clone operations.
    static void markSetupComplete(int id){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return;
        try{
            Object thread=Class.forName("android.app.ActivityThread").getMethod("currentActivityThread").invoke(null);
            Object context=Reflect.call(thread,"getSystemContext");
            Object resolver=Reflect.call(context,"getContentResolver");
            Class<?> secure=Class.forName("android.provider.Settings$Secure");
            secure.getMethod("putIntForUser",android.content.ContentResolver.class,String.class,int.class,int.class)
                    .invoke(null,resolver,"user_setup_complete",1,id);
        }catch(Throwable e){android.util.Log.e(ProfileHook.TAG,"markSetupComplete "+id+" failed",e);}
    }
    static boolean removing(int id){
        try{
            android.util.SparseBooleanArray r=(android.util.SparseBooleanArray)HookReflect.getObjectField(ums,"mRemovingUserIds");
            return r!=null&&r.get(id);
        }catch(Throwable e){return false;}
    }
    // Next usable slot at or below the requested one, wrapping to 998.
    // Skips slots still being removed (no reboot needed) and, for add,
    // slots where this app already has a clone.
    static int pickSlot(String pkg,int requested,Properties p)throws Exception{
        for(int pass=0;pass<2;pass++){
            int from=pass==0?requested:CloneRegistry.MAX;
            int to=pass==0?CloneRegistry.MIN:requested+1;
            for(int id=from;id>=to;id--){
                if(removing(id))continue;
                if(user(id)!=null){
                    try{verify(id,p);}catch(Exception e){continue;}
                    if(pkg!=null&&installed(pkg,id))continue;
                }
                return id;
            }
        }
        throw new IllegalStateException("没有可用分身槽位（刚删除的空间清理中或槽位已满）");
    }
    // ---- Manager-distributed permissions (module spaces only) ----
    static final String[][] PERMS={
        {"notify","通知","android.permission.POST_NOTIFICATIONS"},
        {"installed","获取已安装应用","com.android.permission.GET_INSTALLED_APPS"},
        {"storage","读取存储","android.permission.READ_EXTERNAL_STORAGE"},
        {"media","读取照片/视频","android.permission.READ_MEDIA_IMAGES"},
        {"camera","相机","android.permission.CAMERA"},
        {"mic","麦克风","android.permission.RECORD_AUDIO"},
        {"location","定位","android.permission.ACCESS_FINE_LOCATION"},
        {"contacts","通讯录","android.permission.READ_CONTACTS"},
    };
    static int appUid(String pkg,int id)throws Exception{
        ApplicationInfo app=(ApplicationInfo)Reflect.call(pm,"getApplicationInfo",pkg,0L,0);
        if(app==null)throw new IllegalStateException("Original application missing");
        return id*100000+(app.uid%100000);
    }
    static boolean permGranted(String pkg,String perm,int id){
        try{return Integer.valueOf(0).equals(Reflect.call(pm,"checkPermission",perm,pkg,id));}
        catch(Throwable e){return false;}
    }
    static void setPerm(String pkg,int id,String key,boolean on)throws Exception{
        String[] def=null;for(String[] d:PERMS)if(d[0].equals(key))def=d;
        if(def==null)throw new IllegalArgumentException("Unknown permission "+key);
        String perm=def[2];
        StringBuilder errors=new StringBuilder();
        // Split permissions (device-verified 1.1.9): READ_EXTERNAL_STORAGE
        // is the parent of READ_MEDIA_*; revoking either side while the
        // other is granted throws IllegalStateException, so storage/media
        // could never be closed. For these two switches never revoke the
        // runtime permission: closing only forces the AppOps below to
        // MODE_IGNORED (the effective gate, verified 1.1.6), opening
        // grants runtime + AppOp ALLOWED. State reads combine AppOp.
        boolean split="storage".equals(key)||"media".equals(key);
        if(on||!split){
            try{Reflect.call(pm,on?"grantRuntimePermission":"revokeRuntimePermission",pkg,perm,id);}
            catch(Throwable e){errors.append(perm).append(": ").append(e).append("; ");}
        }
        if("storage".equals(key)&&on){
            // Clone search history not saved (device-verified): WRITE was
            // never granted and WRITE_EXTERNAL_STORAGE AppOp stayed ignore.
            try{Reflect.call(pm,"grantRuntimePermission",pkg,"android.permission.WRITE_EXTERNAL_STORAGE",id);}catch(Throwable e){errors.append("WRITE_EXTERNAL_STORAGE: ").append(e).append("; ");}
        }
        if(split&&on){
            for(String extraPerm:new String[]{"android.permission.READ_MEDIA_VIDEO","android.permission.READ_MEDIA_AUDIO"})
                try{Reflect.call(pm,"grantRuntimePermission",pkg,extraPerm,id);}catch(Throwable e){errors.append(extraPerm).append(": ").append(e).append("; ");}
        }
        if("location".equals(key))
            try{Reflect.call(pm,on?"grantRuntimePermission":"revokeRuntimePermission",pkg,"android.permission.ACCESS_COARSE_LOCATION",id);}catch(Throwable e){errors.append("ACCESS_COARSE_LOCATION: ").append(e).append("; ");}
        // Second layer: AppOps. Verified on device (1.1.6): runtime
        // permission granted=true for 998 but no READ_MEDIA_* AppOp allow
        // record (999 had one), so the clone still could not read media.
        // Set both layers as a pair for every switch; MODE_ALLOWED=0,
        // Closing forces MODE_IGNORED=1: MODE_DEFAULT still allowed access
        // while the runtime permission remained granted, and the manager
        // switch read back "on" and re-opened itself (device-verified).
        String[] ops;
        switch(key){
            case "notify": ops=new String[]{"OP_POST_NOTIFICATION"}; break;
            case "installed": ops=new String[]{"OP_GET_INSTALLED_APPS"}; break;
            case "storage": ops=new String[]{"OP_READ_EXTERNAL_STORAGE","OP_WRITE_EXTERNAL_STORAGE","OP_LEGACY_STORAGE","OP_READ_MEDIA_IMAGES","OP_READ_MEDIA_VIDEO","OP_READ_MEDIA_AUDIO"}; break;
            case "media": ops=new String[]{"OP_READ_MEDIA_IMAGES","OP_READ_MEDIA_VIDEO","OP_READ_MEDIA_AUDIO"}; break;
            case "camera": ops=new String[]{"OP_CAMERA"}; break;
            case "mic": ops=new String[]{"OP_RECORD_AUDIO"}; break;
            case "location": ops=new String[]{"OP_FINE_LOCATION","OP_COARSE_LOCATION"}; break;
            case "contacts": ops=new String[]{"OP_READ_CONTACTS"}; break;
            default: ops=new String[0];
        }
        for(String opName:ops){
            try{
                int code=Class.forName("android.app.AppOpsManager").getField(opName).getInt(null);
                Object appops=service("appops","com.android.internal.app.IAppOpsService");
                Reflect.call(appops,"setMode",code,appUid(pkg,id),pkg,on?0:1);
                // Per-uid mode wins over per-package mode in checkOperation;
                // MIUI may hold an allow uid-mode, so set both (1.1.11:
                // storage/media switches still would not close).
                try{Reflect.call(appops,"setUidMode",code,appUid(pkg,id),on?0:1);}catch(Throwable ignored){}
            }catch(Throwable e){errors.append(opName).append(": ").append(e).append("; ");android.util.Log.e(ProfileHook.TAG,opName+" setMode failed",e);}
        }
        if("notify".equals(key)){
            try{
                Object notif=service("notification","android.app.INotificationManager");
                Reflect.call(notif,"setNotificationsEnabledForPackage",pkg,appUid(pkg,id),on);
            }catch(Throwable e){errors.append("notify switch: ").append(e).append("; ");}
        }
        if("camera".equals(key)&&on){
            // Clone camera fails (device): the stock camera app is not
            // installed in module spaces, so ACTION_IMAGE_CAPTURE /
            // camera intents resolve cross-user and fail; saving the
            // photo also needs the storage/media pair. Install the
            // camera package into this space only and pair the grants.
            String cam=ensureSystemPackage("com.android.camera",id,"相机应用");
            android.util.Log.i(ProfileHook.TAG,"camera ensure "+id+": "+cam);
            try{setPerm(pkg,id,"storage",true);}catch(Throwable e){errors.append("camera storage pair: ").append(e).append("; ");}
            try{setPerm(pkg,id,"media",true);}catch(Throwable e){errors.append("camera media pair: ").append(e).append("; ");}
        }
        // Report failure only when the effective final state is wrong;
        // some revokes throw (GET_INSTALLED_APPS, restricted storage)
        // while the forced AppOp ignore still turns access off.
        boolean now=permOn(pkg,id,def);
        if(now!=on)throw new IllegalStateException((on?"授权":"撤销")+"未生效 "+def[1]+"（当前"+(now?"开":"关")+"）"+(errors.length()>0?": "+errors:""));
        if(errors.length()>0)android.util.Log.w(ProfileHook.TAG,"setPerm "+key+" partial errors: "+errors);
    }
    static String primaryOp(String key){
        switch(key){
            case "notify": return "OP_POST_NOTIFICATION";
            case "installed": return "OP_GET_INSTALLED_APPS";
            case "storage": return "OP_READ_EXTERNAL_STORAGE";
            case "media": return "OP_READ_MEDIA_IMAGES";
            case "camera": return "OP_CAMERA";
            case "mic": return "OP_RECORD_AUDIO";
            case "location": return "OP_FINE_LOCATION";
            case "contacts": return "OP_READ_CONTACTS";
            default: return null;
        }
    }
    static boolean permOn(String pkg,int id,String[] def){
        if("notify".equals(def[0])){
            try{
                Object notif=service("notification","android.app.INotificationManager");
                return Boolean.TRUE.equals(Reflect.call(notif,"areNotificationsEnabledForPackage",pkg,appUid(pkg,id)));
            }catch(Throwable ignored){return false;}
        }
        if(!permGranted(pkg,def[2],id))return false;
        // Combine AppOp: granted runtime permission with MODE_IGNORED is off.
        String opName=primaryOp(def[0]);
        if(opName!=null){
            try{
                int code=Class.forName("android.app.AppOpsManager").getField(opName).getInt(null);
                Object appops=service("appops","com.android.internal.app.IAppOpsService");
                Object mode=Reflect.call(appops,"checkOperation",code,appUid(pkg,id),pkg);
                if(mode instanceof Integer&&((Integer)mode==1||(Integer)mode==2))return false;
                try{Object um=Reflect.call(appops,"getUidMode",code,appUid(pkg,id));
                    if(um instanceof Integer&&((Integer)um==1||(Integer)um==2))return false;}catch(Throwable ignored){}
            }catch(Throwable ignored){}
        }
        return true;
    }
    static String permState(String pkg,int id)throws Exception{
        StringBuilder sb=new StringBuilder();
        for(String[] def:PERMS){
            // notify: old-targetSdk apps keep POST_NOTIFICATIONS
            // granted=false yet notifications arrive via the per-uid
            // switch (verified on device); permOn handles that plus the
            // AppOp layer for every other switch.
            sb.append(def[0]).append('=').append(permOn(pkg,id,def)?1:0).append('\n');
        }
        return sb.toString();
    }
    // Media rescan for a module space. Force-stopping the provider (1.1.8)
    // did not rescan: files were copied but the space gallery stayed empty.
    // Ask MediaProvider itself, as the target user, to scan the whole
    // external volume (covers previously synced files too), via the
    // system context. pm/cmd shell is broken in app context on device.
    // MediaProvider was never installed into module spaces (device
    // evidence: User 998 installed=false, no databases dir), so the
    // clone gallery/MediaStore was empty no matter how often we scanned.
    static String ensureSystemPackage(String pkg,int id,String label){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return "";
        try{
            if(installed(pkg,id))return label+"已在空间"+id+"; ";
            Object r=Reflect.call(pm,"installExistingPackageAsUser",pkg,id,4210688,4,null);
            boolean ok=Integer.valueOf(1).equals(r)&&installed(pkg,id);
            return ok?label+"已补装到空间"+id+"; ":label+"补装失败(result="+r+"); ";
        }catch(Throwable e){
            android.util.Log.e(ProfileHook.TAG,"ensureSystemPackage "+pkg+" "+id+" failed",e);
            return label+"补装失败:"+e+"; ";
        }
    }
    // Dex-verified 1.1.13: supportsExternalStorage(user) is
    // StorageSessionController.resolveExternalStorageServiceAsUser,
    // which resolves the external-storage service package
    // (mExternalStorageServicePackageName, AOSP com.android.externalstorage)
    // as that user -- NOT MediaProvider. Module spaces never had it
    // installed, so onVolumeCreatedLocked ignored the emulated volume
    // (UNMOUNTABLE) and IStorageManager.mount alone could not start
    // the FUSE session (1.1.12 device: mount requested, state stayed
    // 6). Install both system packages into the module space only;
    // these are the only system-app exceptions, never 999/owner.
    static String ensureMediaProvider(int id){
        return ensureSystemPackage("com.android.providers.media.module",id,"MediaProvider")
              +ensureSystemPackage("com.android.externalstorage",id,"ExternalStorage");
    }
    static Object volumeObject(Object binder,int id)throws Exception{
        java.lang.reflect.Field f=binder.getClass().getDeclaredField("mVolumes");
        f.setAccessible(true);
        return ((java.util.Map<?,?>)f.get(binder)).get("emulated;"+id);
    }
    static int volumeState(Object binder,int id){
        try{
            Object vol=volumeObject(binder,id);
            if(vol==null)return -1;
            return (Integer)vol.getClass().getMethod("getState").invoke(vol);
        }catch(Throwable e){return -2;}
    }
    static String ensureStorageMounted(int id){return ensureStorageMounted(id,false);}
    static String ensureStorageMounted(int id,boolean allowRestart){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return "";
        StringBuilder log=new StringBuilder();
        try{
            Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,"mount");
            if(binder==null)return "mount服务不可用; ";
            int state=volumeState(binder,id);
            log.append("卷状态=").append(state).append("; ");
            if(state==2||state==3){log.append("卷已挂载; ");return log.toString();}
            // Diagnostics: which external-storage package the session
            // controller resolves, whether it resolves for this space,
            // and whether mount policy blocks the volume.
            Object controller=null;
            try{
                java.lang.reflect.Field cf=binder.getClass().getDeclaredField("mStorageSessionController");
                cf.setAccessible(true);controller=cf.get(binder);
                java.lang.reflect.Field pf=controller.getClass().getDeclaredField("mExternalStorageServicePackageName");
                pf.setAccessible(true);
                log.append("外部存储包=").append(pf.get(controller)).append("; ");
                Object supports=controller.getClass().getMethod("supportsExternalStorage",int.class).invoke(controller,id);
                log.append("supportsExternalStorage=").append(supports).append("; ");
            }catch(Throwable e){log.append("supportsExternalStorage诊断失败:").append(e.getCause()!=null?e.getCause():e).append("; ");}
            try{
                Object vol=volumeObject(binder,id);
                if(vol!=null){
                    java.lang.reflect.Method dm=binder.getClass().getDeclaredMethod("isMountDisallowed",vol.getClass());
                    dm.setAccessible(true);
                    log.append("isMountDisallowed=").append(dm.invoke(binder,vol)).append("; ");
                }
            }catch(Throwable e){log.append("isMountDisallowed诊断失败:").append(e.getCause()!=null?e.getCause():e).append("; ");}
            // Let the session controller (re)init its external-storage
            // component for this space now that the package exists,
            // then request the official mount.
            if(controller!=null)try{
                controller.getClass().getMethod("onUnlockUser",int.class).invoke(controller,id);
                log.append("session onUnlockUser已请求; ");
            }catch(Throwable e){log.append("session onUnlockUser失败:").append(e.getCause()!=null?e.getCause():e).append("; ");}
            try{
                java.lang.reflect.Method mm=binder.getClass().getMethod("mount",String.class);
                mm.invoke(binder,"emulated;"+id);
                log.append("mount已请求; ");
            }catch(Throwable e){log.append("mount失败:").append(e.getCause()!=null?e.getCause():e).append("; ");}
            for(int i=0;i<20;i++){
                try{Thread.sleep(250);}catch(InterruptedException ignored){}
                state=volumeState(binder,id);
                if(state==2||state==3)break;
            }
            log.append("挂载后卷状态=").append(state).append(state==2||state==3?"(MOUNTED); ":"(未挂载); ");
            // 1.1.14: dex shows private mount(VolumeInfo) has no state
            // gate; it calls IVold.mount directly. State stayed 6
            // (UNMOUNTABLE) on device even with supports=true, so vold
            // itself refuses the volume created while the external
            // storage service was missing. Recreate the volume: stop
            // the profile (vold destroys emulated;<id>), ensure the
            // system packages, start it again (vold recreates the
            // volume, onVolumeCreatedLocked now sees supports=true),
            // then mount once more. Only on explicit sync-media,
            // never silently at boot: stopping kills clone apps.
            if(allowRestart&&state!=2&&state!=3){
                try{
                    try{Reflect.call(am,"stopProfile",id);}
                    catch(Throwable e){Reflect.call(am,"stopUser",id,false,null);}
                    log.append("空间已停止重建卷; ");
                    for(int i=0;i<50;i++){
                        try{Thread.sleep(200);}catch(InterruptedException ignored){}
                        if(volumeState(binder,id)==-1)break;
                    }
                    log.append(ensureMediaProvider(id));
                    boot(id);markSetupComplete(id);
                    log.append("空间已重启; ");
                    if(controller!=null)try{
                        controller.getClass().getMethod("onUnlockUser",int.class).invoke(controller,id);
                    }catch(Throwable ignored){}
                    try{
                        java.lang.reflect.Method mm=binder.getClass().getMethod("mount",String.class);
                        mm.invoke(binder,"emulated;"+id);
                        log.append("重启后mount已请求; ");
                    }catch(Throwable e){log.append("重启后mount失败:").append(e.getCause()!=null?e.getCause():e).append("; ");}
                    for(int i=0;i<40;i++){
                        try{Thread.sleep(250);}catch(InterruptedException ignored){}
                        state=volumeState(binder,id);
                        if(state==2||state==3)break;
                    }
                    log.append("重启后卷状态=").append(state).append(state==2||state==3?"(MOUNTED); ":"(未挂载); ");
                }catch(Throwable e){
                    log.append("空间重启重建卷失败:").append(e).append("; ");
                    try{boot(id);}catch(Throwable ignored){}
                }
            }
        }catch(Throwable e){
            android.util.Log.e(ProfileHook.TAG,"ensureStorageMounted "+id+" failed",e);
            log.append("卷挂载失败:").append(e).append("; ");
        }
        return log.toString();
    }
    static String scanMedia(int id){
        StringBuilder log=new StringBuilder();
        log.append(ensureMediaProvider(id));
        log.append(ensureStorageMounted(id,true));
        try{
            Object thread=Class.forName("android.app.ActivityThread").getMethod("currentActivityThread").invoke(null);
            Object context=Reflect.call(thread,"getSystemContext");
            Object userHandle=Class.forName("android.os.UserHandle").getConstructor(int.class).newInstance(id);
            Object userContext;
            try{userContext=Reflect.call(context,"createContextAsUser",userHandle,0);}
            catch(Throwable e){
                java.lang.reflect.Method m=context.getClass().getDeclaredMethod("createContextAsUser",Class.forName("android.os.UserHandle"),int.class);
                m.setAccessible(true);userContext=m.invoke(context,userHandle,0);
            }
            Object resolver=Reflect.call(userContext,"getContentResolver");
            android.net.Uri uri=android.net.Uri.parse("content://media");
            try{
                Object r=((android.content.ContentResolver)resolver).call(uri,"scan_volume","external_primary",null);
                log.append("scan_volume=").append(r).append("; ");
            }catch(Throwable e){log.append("scan_volume失败:").append(e).append("; ");}
            for(String dir:new String[]{"/storage/emulated/"+id+"/DCIM","/storage/emulated/"+id+"/Pictures"}){
                try{
                    Bundle extras=new Bundle();extras.putString("path",dir);
                    Object r=((android.content.ContentResolver)resolver).call(uri,"scan_file",dir,extras);
                    log.append("scan_file ").append(dir).append("=").append(r).append("; ");
                }catch(Throwable e){log.append("scan_file失败 ").append(dir).append(":").append(e).append("; ");}
            }
        }catch(Throwable e){
            log.append("媒体重扫失败:").append(e);
            android.util.Log.e(ProfileHook.TAG,"scanMedia "+id+" failed",e);
        }
        return log.toString();
    }
    static void execute(String op,String pkg,int id,String extra,Properties p,Bundle out)throws Exception{
        // OS1 additions: space-level operations and a full instance listing
        // for the manager app. All run with system identity via direct
        // binder APIs; no pm/cmd shell commands are involved.
        if("all-instances".equals(op)){
            ArrayList<String> entries=new ArrayList<>();
            for(String key:new TreeSet<>(p.stringPropertyNames())){
                if(!key.startsWith("app."))continue;
                String[] parts=key.split("\\.",3);
                if(parts.length<3)continue;
                int space;
                try{space=Integer.parseInt(parts[1]);}catch(NumberFormatException e){continue;}
                if(space<CloneRegistry.MIN||space>CloneRegistry.MAX)continue;
                try{verify(space,p);if(installed(parts[2],space))entries.add(parts[2]+"@"+space);}
                catch(Exception ignored){}
            }
            out.putStringArray("entries",entries.toArray(new String[0]));
            out.putIntArray("ids",spaces(p));
            return;
        }
        if("scan-media".equals(op)){
            if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)throw new SecurityException("Invalid clone target");
            verify(id,p);out.putString("scan",scanMedia(id));out.putInt("user",id);return;
        }
        if("boot".equals(op)){
            if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)throw new SecurityException("Invalid clone target");
            verify(id,p);ensureMediaProvider(id);boot(id);markSetupComplete(id);ensureStorageMounted(id);out.putInt("user",id);return;
        }
        if("create-space".equals(op)){
            if(id==CloneSlots.STOCK||!CloneSlots.allowed(id))throw new IllegalArgumentException("新增空间只允许 998.."+CloneSlots.MIN_ACTIVE+"；999 由系统双开服务创建。");
            if(user(id)!=null&&!removing(id)){verify(id,p);markSetupComplete(id);out.putInt("user",id);return;}
            id=pickSlot(null,id,p);
            if(user(id)!=null){verify(id,p);markSetupComplete(id);out.putInt("user",id);return;}
            String token=java.util.UUID.randomUUID().toString();
            p.setProperty("space."+id,"pending:"+token);p.setProperty("pending."+id,token);CloneRegistry.write(p);
            try{
                Object u=Reflect.call(ums,"createProfileForUserWithThrow",CloneRegistry.name(id),CloneRegistry.TYPE,0,0,null);
                if(!Integer.valueOf(id).equals(field(u,"id")))throw new IllegalStateException("Unexpected created profile ID");
                p.setProperty("space."+id,field(u,"serialNumber").toString());p.remove("pending."+id);CloneRegistry.write(p);
            }catch(Exception e){if(user(id)==null){p.remove("space."+id);p.remove("pending."+id);CloneRegistry.write(p);}throw e;}
            verify(id,p);ensureMediaProvider(id);boot(id);markSetupComplete(id);ensureStorageMounted(id);out.putInt("user",id);return;
        }
        if("remove-space".equals(op)){
            if(id==CloneSlots.STOCK)throw new IllegalArgumentException("Never removes the stock profile 999");
            if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)throw new SecurityException("Invalid clone target");
            if(!p.getProperty("space."+id,"").matches("[0-9]+"))throw new IllegalStateException("No completed module-owned profile record");
            java.util.List<String> spacePkgs=new ArrayList<>(),stockBefore=new ArrayList<>();
            for(String k:p.stringPropertyNames())if(k.startsWith("app."+id+".")){
                String sp=k.substring(("app."+id+".").length());spacePkgs.add(sp);
                try{if(stockInstalled(sp))stockBefore.add(sp);}catch(Exception ignored){}
            }
            if(user(id)!=null){
                verify(id,p);
                Object removed=Reflect.call(ums,"removeUser",id);
                for(int attempts=0;attempts<80&&user(id)!=null;attempts++)SystemClock.sleep(250);
                if(user(id)!=null)throw new IllegalStateException("Profile cleanup still pending (removeUser="+removed+"); registry retained, retry later");
            }
            p.remove("space."+id);p.remove("pending."+id);
            for(String k:new HashSet<>(p.stringPropertyNames()))if(k.startsWith("app."+id+"."))p.remove(k);
            CloneRegistry.write(p);out.putInt("user",id);
            StringBuilder check=new StringBuilder();
            for(String sp:stockBefore){
                boolean intact=false;try{intact=stockInstalled(sp);}catch(Exception ignored){}
                check.append(sp).append(intact?" 999完好":" ⚠999分身已消失，请检查系统双开").append('\n');
            }
            out.putString("stockCheck",check.toString());
            return;
        }
        if(pkg==null||!Registry.PACKAGE.matcher(pkg).matches())throw new IllegalArgumentException("Invalid package");
        if("instances".equals(op)){out.putIntArray("ids",instances(pkg,p));return;}
        if("stock-instance".equals(op)){out.putBoolean("installed",stockInstalled(pkg));return;}
        if("module-instances".equals(op)){out.putIntArray("ids",moduleInstances(pkg,p));return;}
        if("add".equals(op)){
            if(!installed(pkg,0))throw new IllegalStateException("Original application missing");
            ApplicationInfo original=(ApplicationInfo)Reflect.call(pm,"getApplicationInfo",pkg,0L,0);
            if((original.flags&ApplicationInfo.FLAG_SYSTEM)!=0)throw new SecurityException("System applications cannot be cloned here");
            if(id==CloneSlots.STOCK||!CloneSlots.allowed(id))throw new IllegalArgumentException("应用分身只能创建模块槽位 998.."+CloneSlots.MIN_ACTIVE+"（系统分身 999 请使用顶部开关）。");
            id=pickSlot(pkg,id,p);
            if(user(id)==null){
                String token=UUID.randomUUID().toString();p.setProperty("space."+id,"pending:"+token);p.setProperty("pending."+id,token);CloneRegistry.write(p);
                try{
                    Object u=Reflect.call(ums,"createProfileForUserWithThrow",CloneRegistry.name(id),CloneRegistry.TYPE,0,0,null);
                    if(!Integer.valueOf(id).equals(field(u,"id")))throw new IllegalStateException("Unexpected created profile ID");
                    p.setProperty("space."+id,field(u,"serialNumber").toString());p.remove("pending."+id);CloneRegistry.write(p);
                }catch(Exception e){if(user(id)==null){p.remove("space."+id);p.remove("pending."+id);CloneRegistry.write(p);}throw e;}
            }
            verify(id,p);boot(id);markSetupComplete(id);
            if(!Integer.valueOf(1).equals(Reflect.call(pm,"installExistingPackageAsUser",pkg,id,4210688,4,null))||!installed(pkg,id))throw new IllegalStateException("Native package install failed");
            p.setProperty("app."+id+"."+pkg,field(user(id),"serialNumber").toString());CloneRegistry.write(p);
            ensureMediaProvider(id);
            try{setPerm(pkg,id,"notify",true);}catch(Throwable e){android.util.Log.e(ProfileHook.TAG,"default notify grant failed",e);}
            out.putInt("user",id);out.putIntArray("ids",moduleInstances(pkg,p));return;
        }
        if("perm-state".equals(op)||"perm-set".equals(op)){
            if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)throw new SecurityException("权限只管理模块空间 998..900");
            verify(id,p);
            if(!field(user(id),"serialNumber").toString().equals(p.getProperty("app."+id+"."+pkg)))
                throw new SecurityException("该应用在空间 "+id+" 没有模块分身");
            if("perm-set".equals(op)){
                String[] parts=extra==null?new String[0]:extra.split(":");
                if(parts.length!=2)throw new IllegalArgumentException("perm-set needs key:0|1");
                setPerm(pkg,id,parts[0],"1".equals(parts[1]));
            }
            out.putString("permState",permState(pkg,id));out.putInt("user",id);return;
        }
        if(id==999){
            verify(id,p);
            if("start".equals(op)){if(!installed(pkg,id))throw new IllegalStateException("Instance missing");boot(id);out.putInt("user",id);return;}
            if("remove".equals(op)){
                out.putBoolean("stock",true);out.putInt("user",999);return;
            }
        }
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)throw new SecurityException("Invalid clone target");
        verify(id,p);
        if("start".equals(op)){if(!installed(pkg,id))throw new IllegalStateException("Instance missing");boot(id);markSetupComplete(id);out.putInt("user",id);return;}
        if("remove".equals(op)){
            boolean stockBefore=false;try{stockBefore=stockInstalled(pkg);}catch(Exception ignored){}
            String key="app."+id+"."+pkg;
            if(!field(user(id),"serialNumber").toString().equals(p.getProperty(key)))throw new SecurityException("Instance installation not owned");
            if(installed(pkg,id)){
                CountDownLatch done=new CountDownLatch(1);int[] status={Integer.MIN_VALUE};
                Binder callback=new Binder(){
                    @Override protected boolean onTransact(int code,Parcel in,Parcel reply,int flags){
                        if(code==1){in.enforceInterface("android.content.pm.IPackageDeleteObserver");in.readString();status[0]=in.readInt();done.countDown();if(reply!=null)reply.writeNoException();return true;}return false;
                    }
                };
                Object observer=Class.forName("android.content.pm.IPackageDeleteObserver$Stub").getMethod("asInterface",IBinder.class).invoke(null,callback);
                Reflect.call(pm,"deletePackageAsUser",pkg,-1,observer,id,0);
                if(!done.await(25,TimeUnit.SECONDS)||status[0]!=1||installed(pkg,id))throw new IllegalStateException("Instance removal failed "+status[0]);
            }
            p.remove(key);CloneRegistry.write(p);out.putIntArray("ids",instances(pkg,p));
            if(stockBefore){
                boolean intact=false;try{intact=stockInstalled(pkg);}catch(Exception ignored){}
                out.putString("stockCheck",pkg+(intact?" 999完好":" ⚠999分身已消失，请检查系统双开"));
                if(!intact)throw new IllegalStateException("⚠ 删除后复查：系统分身 999 的 "+pkg+" 已消失，请立即检查系统双开页面");
            }
            return;
        }
        throw new IllegalArgumentException("Unknown operation "+op);
    }
}
