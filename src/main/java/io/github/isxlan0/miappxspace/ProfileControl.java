// OS1 adaptation: root control entry. All clone operations go through the
// system-server ProfileBackend RPC or direct binder APIs. pm/cmd/am shell
// commands are never used: on the target device their shell-command fd
// channel fails with "Failed transaction" from app contexts.
package io.github.isxlan0.miappxspace;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.*;
import java.io.*;
import java.util.*;

public final class ProfileControl {
    static Object users,packages;
    static Object field(Object o,String name)throws Exception{return o.getClass().getField(name).get(o);}
    static Object service(String name,String type)throws Exception{
        Object binder=Class.forName("android.os.ServiceManager").getMethod("getService",String.class).invoke(null,name);
        return Class.forName(type+"$Stub").getMethod("asInterface",IBinder.class).invoke(null,binder);
    }
    static Object info(int id)throws Exception{
        if(users==null)users=service("user","android.os.IUserManager");
        return Reflect.call(users,"getUserInfo",id);
    }
    static boolean installed(String pkg,int id)throws Exception{
        if(packages==null)packages=service("package","android.content.pm.IPackageManager");
        ApplicationInfo app=(ApplicationInfo)Reflect.call(packages,"getApplicationInfo",pkg,0L,id);
        return app!=null&&(app.flags&ApplicationInfo.FLAG_INSTALLED)!=0;
    }
    static int id(String arg){int id=Integer.parseInt(arg);if(id<CloneRegistry.MIN||id>999)throw new IllegalArgumentException("Use CLONE profile ID 900..999");return id;}
    static void pkg(String name){if(!Registry.PACKAGE.matcher(name).matches())throw new IllegalArgumentException("Invalid package name");}
    static void ready()throws Exception{
        if(!Control.ready())throw new IllegalStateException("System Hook not active; enable System Framework (system) scope and reboot");
        Properties s=new Properties();try(FileInputStream in=new FileInputStream(new File(Registry.DIR,"hook.status"))){s.load(in);}
        if(!"native-clone-profiles".equals(s.getProperty("mode")))throw new IllegalStateException("Previous alias Hook still loaded; reboot to load native CLONE Hook");
    }
    static Object verify(int id,Properties p,boolean own)throws Exception{
        Object user=info(id);if(user==null)throw new IllegalStateException("Profile not found: "+id);
        if(!CloneRegistry.TYPE.equals(field(user,"userType"))||((Integer)field(user,"profileGroupId"))!=0||(((Integer)field(user,"flags"))&CloneRegistry.FLAG)==0||Boolean.TRUE.equals(field(user,"partial")))throw new IllegalStateException("Not a complete parent-0 XSpace CLONE profile: "+user);
        if(own&&id!=999){
            String serial=p.getProperty("space."+id);
            if(!Integer.toString((Integer)field(user,"serialNumber")).equals(serial))throw new IllegalStateException("Profile ownership/serial mismatch; refusing operation on "+id);
        }
        return user;
    }
    static void launch(String packageName,int id)throws Exception{
        if(packages==null)packages=service("package","android.content.pm.IPackageManager");
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName);
        Object slice=Reflect.call(packages,"queryIntentActivities",query,null,0L,id);
        List<?> resolved=(List<?>)Reflect.call(slice,"getList");
        if(resolved==null||resolved.isEmpty())throw new IllegalStateException("No launcher activity for "+packageName+" in user "+id);
        Object activityInfo=field(resolved.get(0),"activityInfo");
        ComponentName component=new ComponentName((String)field(activityInfo,"packageName"),(String)field(activityInfo,"name"));
        Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Pure binder launch. ActivityThread.systemMain() must not be used here:
        // this root app_process has no main Looper, so systemMain crashes with
        // "Can't create handler inside thread that has not called Looper.prepare()"
        // (verified on device, v1.1.1). IActivityManager.startActivityAsUser on
        // Android 13 is (IApplicationThread, String, Intent, String, IBinder,
        // String, int, int, ProfilerInfo, Bundle, int) -> int, verified against
        // this ROM's services.jar (ActivityManagerService).
        Object activity=service("activity","android.app.IActivityManager");
        Object result=Reflect.call(activity,"startActivityAsUser",
                null,"android",intent,null,null,null,0,0,null,null,id);
        int code=result instanceof Integer?(Integer)result:-999;
        if(code<0)throw new IllegalStateException("startActivityAsUser failed for "+packageName+" user "+id+" code "+code);
        System.out.println("Launched "+component.flattenToShortString()+" as user "+id+" result "+code);
    }
    static void forceStop(String packageName,int id)throws Exception{
        // Pure binder force-stop. IActivityManager.forceStopPackage(String,int)
        // verified against this ROM's services.jar (ActivityManagerService).
        // Clears the clone's background tasks/processes; data is untouched.
        Object activity=service("activity","android.app.IActivityManager");
        Reflect.call(activity,"forceStopPackage",packageName,id);
        System.out.println("Force-stopped "+packageName+" user="+id);
    }
    static void stop(String packageName,int id)throws Exception{
        if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 不由本工具停止，请在系统双开/最近任务里管理。");
        Properties p=CloneRegistry.read();verify(id,p,true);
        if(!p.containsKey("app."+id+"."+packageName))
            throw new IllegalStateException("该应用在空间 "+id+" 没有模块分身，拒绝停止。");
        if(packages==null)packages=service("package","android.content.pm.IPackageManager");
        ApplicationInfo app=(ApplicationInfo)Reflect.call(packages,"getApplicationInfo",packageName,0L,id);
        if(app==null||(app.flags&ApplicationInfo.FLAG_INSTALLED)==0)
            throw new IllegalStateException("应用未安装在空间 "+id+"："+packageName);
        if((app.flags&ApplicationInfo.FLAG_SYSTEM)!=0)
            throw new IllegalStateException("拒绝停止系统应用："+packageName);
        forceStop(packageName,id);
    }
    static void stopSpace(int id)throws Exception{
        if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 不由本工具停止。");
        Properties p=CloneRegistry.read();verify(id,p,true);
        java.util.List<String> targets=new java.util.ArrayList<>();
        for(String k:p.stringPropertyNames())
            if(k.startsWith("app."+id+"."))targets.add(k.substring(("app."+id+".").length()));
        if(targets.isEmpty()){System.out.println("空间 "+id+" 没有分身应用，无需停止。");return;}
        int stopped=0;StringBuilder failures=new StringBuilder();
        for(String pkg:targets){
            try{stop(pkg,id);stopped++;}
            catch(Exception e){failures.append(pkg).append(": ").append(e.getMessage()).append('\n');}
        }
        System.out.println("空间 "+id+" 已停止 "+stopped+"/"+targets.size()+" 个分身应用。");
        if(failures.length()>0)throw new IllegalStateException("部分停止失败：\n"+failures);
    }
    // ---- External storage dirs / media sync / launcher refresh ----
    // Device evidence: /data/media/998 existed with only Android/, no
    // DCIM/Pictures/Download; apps could not write external storage and
    // search history was lost. Create standard dirs with the space media
    // owner (uid read from the space root) and setgid 0770 like Android/.
    static int mediaOwner(int id){
        try{return android.system.Os.stat("/data/media/"+id).st_uid;}catch(Exception e){return id*100000+1023;}
    }
    static void ensureStorageDirs(int id){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return;
        int owner=mediaOwner(id);
        for(String name:new String[]{"DCIM","Pictures","Download","Documents","Movies","Music","Android/data","Android/media","Android/obb"}){
            File dir=new File("/data/media/"+id+"/"+name);
            try{
                if(!dir.exists())dir.mkdirs();
                android.system.Os.chown(dir.getPath(),owner,owner);
                android.system.Os.chmod(dir.getPath(),02770);
            }catch(Exception e){System.err.println("ensureStorageDirs "+dir+": "+e);}
        }
    }
    static int launcherPid(){
        File[] procs=new File("/proc").listFiles();
        if(procs==null)return -1;
        for(File proc:procs){
            try{
                int pid=Integer.parseInt(proc.getName());
                byte[] raw=java.nio.file.Files.readAllBytes(new File(proc,"cmdline").toPath());
                String cmd=new String(raw,java.nio.charset.StandardCharsets.UTF_8).split("\0")[0];
                if("com.miui.home".equals(cmd))return pid;
            }catch(Exception ignored){}
        }
        return -1;
    }
    static boolean restartLauncher(){
        // Remark realtime: launcher binds icon titles once; restarting
        // com.miui.home makes it rebind with the new remark. killProcess
        // alone silently failed on device (no flash, remark not synced),
        // so force-stop via binder, fall back to kill, verify the pid
        // actually changed/gone, retry once, and report honestly.
        for(int attempt=0;attempt<2;attempt++){
            int pid=launcherPid();
            if(pid<0){System.out.println("未找到桌面进程，备注将在桌面下次启动后生效。");return false;}
            try{forceStop("com.miui.home",0);}catch(Exception e){System.err.println("forceStop home: "+e);}
            try{android.os.Process.killProcess(pid);}catch(Exception ignored){}
            for(int i=0;i<30;i++){
                int now=launcherPid();
                if(now!=pid){
                    System.out.println("桌面已刷新（重启 com.miui.home pid="+pid+"->"+now+"），备注名立即生效。");
                    return true;
                }
                try{Thread.sleep(100);}catch(Exception ignored){}
            }
            System.err.println("桌面进程未重启（pid="+pid+" 仍在），重试…");
        }
        System.out.println("⚠ 桌面刷新失败：备注已保存，但桌面未重启，名称将在桌面下次重启/重建分身后生效。");
        return false;
    }
    static long[] syncTree(File src,File dst,int owner){
        long[] stats=new long[3]; // files, bytes, failures
        File[] children=src.listFiles();
        if(children==null)return stats;
        for(File child:children){
            File target=new File(dst,child.getName());
            try{
                if(child.isDirectory()){
                    if(!target.exists())target.mkdirs();
                    android.system.Os.chown(target.getPath(),owner,owner);
                    android.system.Os.chmod(target.getPath(),02770);
                    long[] sub=syncTree(child,target,owner);
                    stats[0]+=sub[0];stats[1]+=sub[1];stats[2]+=sub[2];
                }else if(child.isFile()){
                    if(target.exists()&&target.length()==child.length())continue; // incremental skip
                    try(InputStream in=new FileInputStream(child);OutputStream out=new FileOutputStream(target)){
                        byte[] buf=new byte[131072];int n;
                        while((n=in.read(buf))>0)out.write(buf,0,n);
                    }
                    target.setLastModified(child.lastModified());
                    android.system.Os.chown(target.getPath(),owner,owner);
                    android.system.Os.chmod(target.getPath(),0660);
                    stats[0]++;stats[1]+=child.length();
                }
            }catch(Exception e){stats[2]++;System.err.println("sync "+child+": "+e);}
        }
        return stats;
    }
    static void syncMedia(int id)throws Exception{
        if(id==CloneSlots.STOCK||id==0)throw new IllegalArgumentException("同步目标只能是模块空间 998.."+CloneSlots.MIN_ACTIVE+"，不碰 999/主空间。");
        Properties p=CloneRegistry.read();verify(id,p,true);
        ensureStorageDirs(id);
        int owner=mediaOwner(id);
        long files=0,bytes=0,failures=0;
        for(String name:new String[]{"DCIM","Pictures"}){
            long[] s=syncTree(new File("/data/media/0/"+name),new File("/data/media/"+id+"/"+name),owner);
            files+=s[0];bytes+=s[1];failures+=s[2];
        }
        // Rescan via MediaProvider as the target user (backend scan-media);
        // force-stopping the provider (1.1.8) never rescanned and the
        // gallery stayed empty. Volume scan covers already-synced files.
        String scan;
        try{scan=ProfileRpc.call("scan-media",null,id).getString("scan");}
        catch(Exception e){scan="媒体重扫调用失败: "+e.getMessage();}
        System.out.println("媒体同步完成：空间 "+id+" 新增/更新 "+files+" 个文件，"
            +String.format(java.util.Locale.ROOT,"%.1f",bytes/1048576.0)+" MB，失败 "+failures
            +"。已触发媒体重扫（"+scan+"），稍等片刻在分身相册/应用里查看。");
    }
    public static void main(String[] a){
        try{
            if(android.os.Process.myUid()!=0)throw new SecurityException("Root required");
            if(a.length==2&&a[0].equals("health")){ModuleHealth.update(new File(a[1]));System.exit(0);return;}
            if(a.length==0||a[0].equals("help")){System.out.println("MiApp XSpace "+BuildConfig.VERSION_NAME+" (OS1)\nstatus | list | instances-all | create-space ID | create PACKAGE ID | start PACKAGE ID | stop PACKAGE ID | stop-space ID | remove PACKAGE ID | remove-space ID | recover ID | boot-spaces\n系统分身 999 由系统双开管理，本工具不创建/删除 999；模块槽位 998.."+CloneSlots.MIN_ACTIVE+"（共 "+CloneSlots.MAX_MODULE_CLONES+" 个）。删除会清除对应分身数据。");return;}
            if(a[0].equals("status")){
                System.out.println("System hook active: "+Control.ready());
                try{ready();System.out.println("Mode: native-clone-profiles");}catch(Exception e){System.out.println(e.getMessage());}
                Properties p=CloneRegistry.read();
                for(int id=CloneRegistry.MAX;id>=CloneRegistry.MIN;id--)if(CloneRegistry.extra(id,p)){
                    Object u=info(id);
                    System.out.println("space "+id+": "+(u==null?"missing":"serial="+field(u,"serialNumber")+" partial="+field(u,"partial")));
                }
                Object stock=info(999);
                System.out.println("stock 999: "+(stock==null?"not created":"present (managed by system dual-app, untouched)"));
                return;
            }
            if(a[0].equals("list")){Properties p=CloneRegistry.read();for(String k:new TreeSet<>(p.stringPropertyNames()))System.out.println(k+"="+p.getProperty(k));return;}
            if(a[0].equals("refresh-titles")||a[0].equals("launcher-plan")||a[0].equals("repair-launcher")){
                System.out.println("OS1 v1: launcher titles/badges are not managed; nothing to do.");return;
            }
            Registry.DIR.mkdirs();
            String cmd=a[0];
            if(cmd.equals("instances-all")){
                ready();
                Bundle result=ProfileRpc.call("all-instances",null,-1);
                String[] entries=result.getStringArray("entries");
                if(entries!=null)for(String entry:entries)System.out.println(entry);
                int[] spaces=result.getIntArray("ids");
                if(spaces!=null)for(int space:spaces)System.out.println("space@"+space);
            }else if(cmd.equals("create-space")){
                ready();int id=id(a[1]);
                Bundle result=ProfileRpc.call("create-space",null,id);
                System.out.println("Created/verified native XSpace CLONE profile "+result.getInt("user"));
            }else if(cmd.equals("create")){
                pkg(a[1]);int id=id(a[2]);ready();
                if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 由系统双开管理，请在系统双开里创建；本工具只创建模块槽位。");
                Bundle result=ProfileRpc.call("add",a[1],id);
                ensureStorageDirs(result.getInt("user"));
                System.out.println("Clone created: "+a[1]+" user="+result.getInt("user")+(result.getInt("user")!=id?"（空间 "+id+" 不可用，已自动顺延）":""));
            }else if(cmd.equals("remove")){
                pkg(a[1]);int id=id(a[2]);ready();
                if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 由系统双开管理，本工具不删除。");
                Bundle result=ProfileRpc.call("remove",a[1],id);
                System.out.println("Clone removed: "+a[1]+" user="+id);
                String check=result.getString("stockCheck");
                if(check!=null&&!check.isEmpty())System.out.println("999复查: "+check);
            }else if(cmd.equals("remove-space")){
                int id=id(a[1]);ready();
                if(id==CloneSlots.STOCK)throw new IllegalArgumentException("Never removes the stock profile 999");
                Bundle result=ProfileRpc.call("remove-space",null,id);
                System.out.println("Space removed: "+id);
                String check=result.getString("stockCheck");
                if(check!=null&&!check.trim().isEmpty())System.out.println("999复查:\n"+check.trim());
            }else if(cmd.equals("recover")){
                int id=id(a[1]);Properties p=CloneRegistry.read();
                if(id==999||!p.containsKey("pending."+id))throw new IllegalArgumentException("No module creation pending for this ID");
                Object u=verify(id,p,false);
                if(!CloneRegistry.name(id).equals(field(u,"name")))throw new IllegalStateException("Profile name mismatch");
                p.setProperty("space."+id,field(u,"serialNumber").toString());p.remove("pending."+id);CloneRegistry.write(p);
                System.out.println("Recovered "+id);
            }else if(cmd.equals("start")){
                pkg(a[1]);int id=id(a[2]);ready();
                if(id==CloneSlots.STOCK){
                    if(!installed(a[1],id))throw new IllegalStateException("App not installed in stock clone 999");
                }else{
                    ProfileRpc.call("start",a[1],id);
                }
                launch(a[1],id);
            }else if(cmd.equals("stop")){
                pkg(a[1]);int id=id(a[2]);ready();stop(a[1],id);
            }else if(cmd.equals("note")){
                pkg(a[1]);int id=id(a[2]);
                if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 不使用模块备注。");
                String value="-".equals(a[3])?"":new String(java.util.Base64.getDecoder().decode(a[3]),java.nio.charset.StandardCharsets.UTF_8);
                String old=CloneNotes.get(a[1],id);
                CloneNotes.set(a[1],id,value);
                System.out.println("备注已同步到桌面："+a[1]+" 空间 "+id);
                // Always restart: even when the file already held the
                // value, the launcher may still show the old title.
                restartLauncher();
            }else if(cmd.equals("notes-list")){
                // Authoritative remarks live in the registry dir and
                // survive module upgrades; manager prefs are only a cache.
                java.util.Properties notes=new java.util.Properties();
                if(CloneNotes.FILE.isFile())try(java.io.InputStream in=new java.io.FileInputStream(CloneNotes.FILE)){notes.load(in);}
                for(String k:new TreeSet<>(notes.stringPropertyNames()))
                    System.out.println(k+"="+java.util.Base64.getEncoder().encodeToString(notes.getProperty(k).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            }else if(cmd.equals("perm-state")||cmd.equals("perm-set")){
                pkg(a[1]);int id=id(a[2]);ready();
                if(id==CloneSlots.STOCK)throw new IllegalArgumentException("系统分身 999 权限由系统双开管理。");
                Bundle result=cmd.equals("perm-state")
                    ?ProfileRpc.call("perm-state",a[1],id)
                    :ProfileRpc.call("perm-set",a[1],id,a[3]+":"+a[4]);
                System.out.print(result.getString("permState"));
            }else if(cmd.equals("repair-storage")){
                int id=id(a[1]);ready();ensureStorageDirs(id);
                System.out.println(ProfileRpc.call("repair-storage",null,id).getString("scan"));
            }else if(cmd.equals("setting")){
                if(a.length>=4)ParitySettings.set(a[1], "1".equals(a[2]));
                System.out.println(a[1]+"="+(ParitySettings.get(a[1],true)?1:0));
            }else if(cmd.equals("autostart")){
                pkg(a[1]);int id=id(a[2]);
                if(a.length>=4)ParitySettings.set("autostart."+id+"."+a[1],"1".equals(a[3]));
                System.out.println("autostart="+(ParitySettings.get("autostart."+id+"."+a[1],false)?1:0));
            }else if(cmd.equals("sync-media")){
                int id=id(a[1]);ready();syncMedia(id);
            }else if(cmd.equals("stop-space")){
                int id=id(a[1]);ready();stopSpace(id);
            }else if(cmd.equals("boot-spaces")){
                Properties p=CloneRegistry.read();
                for(String k:new TreeSet<>(p.stringPropertyNames()))if(k.startsWith("space.")){
                    int id=id(k.substring(6));
                    try{verify(id,p,true);ProfileRpc.call("boot",null,id);ensureStorageDirs(id);System.out.println("booted "+id);}
                    catch(Exception e){System.err.println(k+": "+e);}
                }
            }else throw new IllegalArgumentException("Unknown command or wrong arguments; use help");
        }catch(Throwable e){e.printStackTrace(System.err);System.exit(1);}
    }
}
