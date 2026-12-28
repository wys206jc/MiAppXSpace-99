package io.github.isxlan0.miappxspace;

import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.os.Binder;
import java.util.*;


/** Labels only copies returned to launcher/UI callers; stored package identity is unchanged.
 *  OS1 1.1.12: installed in system_server so remark names apply at the
 *  data source and survive reboot. The launcher-process hook could not
 *  read notes.properties reliably after reboot (device evidence: file
 *  and remarks present, desktop still showed the suffix name until the
 *  remark was re-saved). Only module spaces 998..900 are relabelled;
 *  999 is never touched and securitycore/securitycenter are not UI
 *  callers here (delete-linkage incident, 1.1.6). Any failure returns
 *  the original result. */
final class DisplayHooks {
    static Context context;
    private static final ThreadLocal<Boolean> inBaseLabel=new ThreadLocal<>();
    static boolean isClone(int id){return id==999||ProfileHook.extra(id);}
    static boolean isModuleClone(int id){return id>=CloneRegistry.MIN&&id<=CloneRegistry.MAX&&ProfileHook.extra(id);}
    static boolean uiCaller(){
        try{
            if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
            String[] names=(String[])Reflect.call(ProfileBackend.pm,"getPackagesForUid",Binder.getCallingUid());
            if(names!=null)for(String name:names)if(name.equals("com.miui.home")||name.equals("com.android.systemui")||name.equals("com.android.settings"))return true;
        }catch(Exception ignored){}
        return false;
    }
    static CharSequence baseLabel(String pkg)throws Exception{
        if(Boolean.TRUE.equals(inBaseLabel.get()))return pkg;
        inBaseLabel.set(true);
        try{
            if(ProfileBackend.pm==null)ProfileBackend.pm=ProfileBackend.service("package","android.content.pm.IPackageManager");
            ApplicationInfo owner=(ApplicationInfo)Reflect.call(ProfileBackend.pm,"getApplicationInfo",pkg,0L,0);
            if(owner==null)return pkg;
            if(context==null)context=(Context)HookReflect.callMethod(HookReflect.callStaticMethod(Class.forName("android.app.ActivityThread"),"currentActivityThread"),"getSystemContext");
            CharSequence label=owner.loadLabel(context.getPackageManager());
            return label==null?pkg:label;
        }finally{inBaseLabel.remove();}
    }
    // Remark name wins; otherwise "原名·空间号" so clones stay distinct.
    static String displayLabel(String pkg,int id)throws Exception{
        String note=CloneNotes.get(pkg,id);
        if(note!=null&&!note.isEmpty()){
            while(note.endsWith("\u00b7"+id)||note.endsWith("."+id))
                note=note.substring(0,note.length()-String.valueOf(id).length()-1);
            return note;
        }
        return ParitySettings.get("name.number",true)?baseLabel(pkg)+"·"+id:baseLabel(pkg).toString();
    }
    static ApplicationInfo app(ApplicationInfo original,int id)throws Exception{
        ApplicationInfo copy=new ApplicationInfo(original);copy.nonLocalizedLabel=displayLabel(copy.packageName,id);return copy;
    }
    static ActivityInfo activity(ActivityInfo original,int id)throws Exception{
        ActivityInfo copy=new ActivityInfo(original);copy.nonLocalizedLabel=displayLabel(copy.packageName,id);
        copy.applicationInfo=app(original.applicationInfo,id);return copy;
    }
    static PackageInfo copyPackage(PackageInfo original){
        android.os.Parcel parcel=android.os.Parcel.obtain();
        try{original.writeToParcel(parcel,0);parcel.setDataPosition(0);return PackageInfo.CREATOR.createFromParcel(parcel);}
        finally{parcel.recycle();}
    }
    static void install(ClassLoader loader)throws Throwable{
        Class<?> packages=HookReflect.findClass("com.android.server.pm.PackageManagerService$IPackageManagerImpl",loader);
        for(String method:new String[]{"getApplicationInfo","getActivityInfo","getPackageInfo"})Hooks.hookAllMethods(Reflect.declaringClass(packages,method),method,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable()||m.getResult()==null)return;
                    Object value=m.getResult();ApplicationInfo info=value instanceof ActivityInfo?((ActivityInfo)value).applicationInfo:value instanceof PackageInfo?((PackageInfo)value).applicationInfo:value instanceof ApplicationInfo?(ApplicationInfo)value:null;
                    if(info==null||!isModuleClone(info.uid/100000)||!uiCaller())return;
                    int id=info.uid/100000;
                    if(value instanceof PackageInfo){PackageInfo copy=copyPackage((PackageInfo)value);copy.applicationInfo=app(info,id);m.setResult(copy);}
                    else m.setResult(value instanceof ActivityInfo?activity((ActivityInfo)value,id):app(info,id));
                }catch(Throwable ignored){/* original result stands */}
            }
        });
        Class<?> launcher=HookReflect.findClass("com.android.server.pm.LauncherAppsService$LauncherAppsImpl",loader);
        HookCallback launcherLabels=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable()||m.getResult()==null)return;
                    Object result=m.getResult();List<?> list=(List<?>)Reflect.call(result,"getList");
                    for(Object entry:list){
                        ActivityInfo info=(ActivityInfo)Reflect.call(entry,"getActivityInfo");int id=info.applicationInfo.uid/100000;
                        if(isModuleClone(id))Reflect.field(entry,"mActivityInfo",activity(info,id));
                    }
                }catch(Throwable ignored){}
            }
        };
        Hooks.hookAllMethods(launcher,"getLauncherActivities",launcherLabels);
        Class<?> tasks=HookReflect.findClass("com.android.server.wm.ActivityTaskManagerService",loader);
        HookCallback taskLabels=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable()||m.getResult()==null||m.args.length==0)return;
                    Object result=m.getResult();List<?> list=result instanceof List?(List<?>)result:(List<?>)Reflect.call(result,"getList");
                    for(Object task:list){
                        int id=HookReflect.getIntField(task,"userId");if(!isModuleClone(id))continue;
                        Intent base=(Intent)HookReflect.getObjectField(task,"baseIntent");
                        if(base==null||base.getComponent()==null)continue;
                        ActivityManager.TaskDescription old=(ActivityManager.TaskDescription)HookReflect.getObjectField(task,"taskDescription");
                        if(old==null)continue;
                        ActivityManager.TaskDescription copy=new ActivityManager.TaskDescription(old);
                        HookReflect.callMethod(copy,"setLabel",displayLabel(base.getComponent().getPackageName(),id));
                        HookReflect.setObjectField(task,"taskDescription",copy);
                    }
                }catch(Throwable ignored){}
            }
        };
        Hooks.hookAllMethods(tasks,"getRecentTasks",taskLabels);Hooks.hookAllMethods(tasks,"getTasks",taskLabels);
    }
}
