package io.github.isxlan0.miappxspace;

import android.os.Binder;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import java.io.*;
import java.util.*;



/** Narrow extension of native CLONE profiles; no APK or PackageSetting rewrites. */
public final class ProfileHook extends io.github.libxposed.api.XposedModule {
    static final String TAG="MiAppXSpace";
    private static final ThreadLocal<Integer> requested=new ThreadLocal<>();
    private static volatile Properties cached=new Properties();
    private static volatile long checked;
    private String processName;
    private boolean systemServer;
    private final Set<String> loaded=new HashSet<>();
    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        Hooks.api=this; processName=param.getProcessName();systemServer=param.isSystemServer();
        RuntimeHealth.initialize(this,processName,param.isSystemServer());
    }
    @Override public void onSystemServerStarting(SystemServerStartingParam param) {
        load(new PackageContext("android",processName,param.getClassLoader(),null));
    }
    @Override public void onPackageReady(PackageReadyParam param) {
        if(!systemServer&&!"android".equals(param.getPackageName()))
            load(new PackageContext(param.getPackageName(),processName,param.getClassLoader(),param.getApplicationInfo()));
    }
    private synchronized void load(PackageContext p) {
        if(!RuntimeHealth.scoped(p.packageName)||!loaded.add(p.packageName))return;
        RuntimeHealth.begin(p.packageName);
        try {
            if("android".equals(p.packageName))RuntimeHealth.installEndpoint(p.classLoader);
            Hooks.begin();
            handleLoadPackage(p);
            RuntimeHealth.ready(Hooks.commit());
        }catch(Throwable error) {
            Hooks.rollback();
            RuntimeHealth.failure("加载/适配失败",error);
            Hooks.log(error);
        }
    }
    static void logEnvironment(PackageContext p){
        Hooks.log(TAG+": Runtime environment: module="+BuildConfig.VERSION_NAME+" ("+BuildConfig.VERSION_CODE+")"+
                "; libxposed API="+Hooks.api.getApiVersion()+"; package="+p.packageName+"; process="+p.processName);
        Hooks.log(TAG+": device="+Build.MANUFACTURER+" "+Build.MODEL+" ("+Build.DEVICE+")"+
                "; Android="+Build.VERSION.RELEASE+"; SDK="+Build.VERSION.SDK_INT+"; incremental="+Build.VERSION.INCREMENTAL);
        Hooks.log(TAG+": fingerprint="+Build.FINGERPRINT);
    }
    static void logRefusal(String stage,Exception error){
        // A single giant exception line is truncated by Android's log buffer.
        for(String line:(stage+": "+error).split("\n"))Hooks.log(TAG+": "+line);
    }
    static boolean extra(int id){
        if(id<CloneRegistry.MIN||id>CloneRegistry.MAX)return false;
        long now=android.os.SystemClock.elapsedRealtime();
        if(now-checked>500){
            try{cached=CloneRegistry.read();checked=now;}catch(IOException e){Log.e(TAG,"Registry unavailable",e);return false;}
        }
        return CloneRegistry.extra(id,cached)||(requested.get()!=null&&requested.get()==id);
    }
    private void handleLoadPackage(PackageContext p)throws Throwable{
        if("android".equals(p.packageName)||"com.miui.home".equals(p.packageName)||"com.miui.securitycore".equals(p.packageName)||"com.miui.securitycenter".equals(p.packageName)||"com.android.systemui".equals(p.packageName)||"com.android.settings".equals(p.packageName))logEnvironment(p);
        // OS1 test build: exactly one verified device/ROM. Anything else is
        // refused before any hook is installed (fail-closed rollback in load()).
        if(Build.VERSION.SDK_INT!=33||!"cmi".equals(Build.DEVICE)
                ||Build.FINGERPRINT==null||!Build.FINGERPRINT.contains("V816.0.9.0.TJACNXM")){
            throw new IllegalStateException("Unsupported device/ROM for OS1 build: device="+Build.DEVICE
                    +" SDK="+Build.VERSION.SDK_INT+" fingerprint="+Build.FINGERPRINT);
        }
        if(!"android".equals(p.packageName)){
            if("com.miui.home".equals(p.packageName)||"com.miui.securitycore".equals(p.packageName)||"com.miui.securitycenter".equals(p.packageName)||"com.android.systemui".equals(p.packageName)||"com.android.settings".equals(p.packageName)){
                // OS1 v1 skips SecurityUi/ManagementHooks/NotificationHooks/
                // PermissionSettingsHooks; only the verified identity hook runs.
                ClientHook.install(p);
            }
            return;
        }
        // API 102 identifies this process through its lifecycle. LSPosed reports
        // its name as "system"; legacy process-name filters skip every hook here.
        if(!systemServer)throw new IllegalStateException("System hooks require the system-server lifecycle");
        Class<?> ums=HookReflect.findClass("com.android.server.pm.UserManagerService",p.classLoader);
        final java.lang.reflect.Method creation;
        try{
            // OS1: exact signature verified from this ROM's services.jar.
            // No dynamic pattern binding; a mismatch aborts the whole group.
            creation=HookReflect.findMethodExact(ums,"createUserInternalUnchecked",
                    String.class,String.class,int.class,int.class,boolean.class,String[].class,Object.class);
            Hooks.log(TAG+": Verified OS1 user creation method: "+creation);
        }
        catch(Exception error){logRefusal("Framework adaptation refused",error);throw error;}
        Class<?> details=HookReflect.findClass("com.android.server.pm.UserTypeDetails",p.classLoader);
        Class<?> xspace=HookReflect.findClass("miui.securityspace.XSpaceUserHandle",p.classLoader);
        // The stock SecurityCore selector uses the first XSpace entry; preserve its 999 target.
        if(Hooks.hookAllMethods(ums,"getProfiles",new HookCallback(){
            @Override protected void afterHookedMethod(Param m)throws Throwable{
                if(m.hasThrowable()||!(m.getResult() instanceof List))return;
                List<?> result=(List<?>)m.getResult();Object stock=null;
                for(Object user:result)if(user.getClass().getField("id").getInt(user)==999){stock=user;break;}
                if(stock==null)return;
                List<Object> ordered=new ArrayList<>(result);ordered.remove(stock);
                int at=0;if(!ordered.isEmpty()&&ordered.get(0).getClass().getField("id").getInt(ordered.get(0))==0)at=1;
                ordered.add(at,stock);m.setResult(ordered);
            }
        }).isEmpty())throw new IllegalStateException("Profile query method missing");
        HookCallback quota=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                // OS1: mName holds the full type name (verified in services.jar;
                // getName() also exists). On the real device this getter hook
                // alone did not change the value seen by the quota formula
                // (tiny getter inlined into its AOT caller, or a silently
                // restored callback), so log loudly and rely on the larger
                // quota methods hooked below as the primary path.
                try{
                    Object name=HookReflect.getObjectField(m.thisObject,"mName");
                    if(CloneRegistry.TYPE.equals(name)){
                        Log.i(TAG,"Quota getter "+m.method.getName()+" stock="+m.getResult()
                                +" -> "+CloneRegistry.LIMIT);
                        m.setResult(CloneRegistry.LIMIT);
                    }else if(name!=null&&name.toString().contains("CLONE")){
                        Log.e(TAG,"Quota getter "+m.method.getName()+" unexpected mName="+name);
                    }
                }catch(Throwable error){
                    Log.e(TAG,"Quota getter callback failed",error);
                }
            }
        };
        if(Hooks.hookAllMethods(details,"getMaxAllowed",quota).isEmpty()||Hooks.hookAllMethods(details,"getMaxAllowedPerParent",quota).isEmpty())throw new IllegalStateException("CLONE quota methods missing");
        // Primary quota path on OS1: hook the larger UMS methods that the
        // creation flow actually consults (verified call chain in this ROM:
        // createProfileForUserWithThrow -> createUserInternal ->
        // createUserInternalUncheckedNoTracing -> canAddMoreProfilesToUser ->
        // getRemainingCreatableProfileCount, whose formula is
        // min(global, perParent-count, maxAllowed-count) with stock
        // perParent=1 and count=1 for the existing 999 profile).
        // Scoped strictly to CLONE profiles of parent 0, capped at LIMIT.
        HookCallback remaining=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable()||!CloneRegistry.TYPE.equals(m.args[0])
                            ||!Integer.valueOf(0).equals(m.args[1]))return;
                    int[] ids=(int[])Reflect.call(m.thisObject,"getProfileIds",0,CloneRegistry.TYPE,false);
                    int count=ids==null?0:ids.length;
                    int allowed=CloneRegistry.LIMIT-count+(Boolean.TRUE.equals(m.args[2])?1:0);
                    int original=m.getResult() instanceof Integer?(Integer)m.getResult():0;
                    Log.i(TAG,"Remaining CLONE profiles stock="+original+" count="+count
                            +" -> "+Math.max(original,allowed));
                    if(allowed>original)m.setResult(allowed);
                }catch(Throwable error){
                    Log.e(TAG,"Remaining-profiles callback failed; keeping stock result",error);
                }
            }
        };
        HookReflect.findAndHookMethod(ums,"getRemainingCreatableProfileCount",
                String.class,int.class,boolean.class,remaining);
        HookCallback canAdd=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable()||Boolean.TRUE.equals(m.getResult())
                            ||!CloneRegistry.TYPE.equals(m.args[0])
                            ||!Integer.valueOf(0).equals(m.args[1]))return;
                    int[] ids=(int[])Reflect.call(m.thisObject,"getProfileIds",0,CloneRegistry.TYPE,false);
                    int count=ids==null?0:ids.length;
                    Log.i(TAG,"canAddMoreProfilesToUser CLONE stock=false count="+count);
                    if(count<CloneRegistry.LIMIT)m.setResult(true);
                }catch(Throwable error){
                    Log.e(TAG,"canAddMoreProfilesToUser callback failed; keeping stock result",error);
                }
            }
        };
        HookReflect.findAndHookMethod(ums,"canAddMoreProfilesToUser",
                String.class,int.class,boolean.class,canAdd);
        HookCallback perParent=new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                try{
                    if(m.hasThrowable())return;
                    Object arg=m.args[0];
                    boolean clone=CloneRegistry.TYPE.equals(arg)
                            ||(arg!=null&&CloneRegistry.TYPE.equals(
                                HookReflect.getObjectField(arg,"mName")));
                    if(clone){
                        Log.i(TAG,"getMaxUsersOfTypePerParent CLONE stock="+m.getResult()
                                +" -> "+CloneRegistry.LIMIT);
                        m.setResult(CloneRegistry.LIMIT);
                    }
                }catch(Throwable error){
                    Log.e(TAG,"getMaxUsersOfTypePerParent callback failed; keeping stock result",error);
                }
            }
        };
        HookReflect.findAndHookMethod(ums,"getMaxUsersOfTypePerParent",details,perParent);
        HookReflect.findAndHookMethod(ums,"getMaxUsersOfTypePerParent",String.class,perParent);
        // The global user cap (UserManager.getMaxSupportedUsers) is checked
        // separately during creation. Only bypass it on the exact thread
        // carrying an approved module creation request (requested is set by
        // the creation hook below after registry validation).
        HookReflect.findAndHookMethod(ums,"isUserLimitReached",new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                if(Boolean.TRUE.equals(m.getResult())&&requested.get()!=null){
                    Log.i(TAG,"isUserLimitReached bypassed for approved CLONE creation id="+requested.get());
                    m.setResult(false);
                }
            }
        });
        // Only a root request matching the protected registry may select a reserved ID.
        // Hook exactly the reviewed signature selected from this ROM, including trailing parameters.
        Hooks.hookMethod(creation,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m)throws Throwable{
                m.setObjectExtra("previous",requested.get());
                if(!CloneRegistry.TYPE.equals(m.args[1])||!Integer.valueOf(0).equals(m.args[3])||(Binder.getCallingUid()!=0&&Binder.getCallingUid()!=1000))return;
                int target=-1;
                for(int id=CloneRegistry.MAX;id>=CloneRegistry.MIN;id--)if(CloneRegistry.name(id).equals(m.args[0])){target=id;break;}
                if(target<0)return;
                try{
                    int id=target;Properties registry=CloneRegistry.read();
                    if(id==CloneSlots.STOCK||!CloneSlots.allowed(id))throw new SecurityException("Only 998.."+CloneSlots.MIN_ACTIVE+" may be created by this module");
                    if(!registry.containsKey("pending."+id)||!CloneRegistry.extra(id,registry))throw new SecurityException("No protected creation request for "+id);
                        Object existing=Reflect.call(m.thisObject,"getUserInfo",id);
                        if(existing!=null)throw new IllegalStateException("Requested ID already exists: "+id);
                        synchronized(HookReflect.getObjectField(m.thisObject,"mUsersLock")){
                            android.util.SparseBooleanArray removing=(android.util.SparseBooleanArray)HookReflect.getObjectField(m.thisObject,"mRemovingUserIds");
                            if(removing.get(id))throw new IllegalStateException("ID "+id+" is reserved after removal until reboot; use another ID or reboot before reusing it");
                        }
                        requested.set(id);m.args[2]=((Integer)m.args[2])|CloneRegistry.FLAG;
                        cached=registry;checked=android.os.SystemClock.elapsedRealtime();
                        Log.i(TAG,"Approved native CLONE creation id="+id);return;
                }catch(Throwable error){
                    // Xposed swallows callback exceptions; explicitly abort to prevent fallback ID allocation.
                    Log.e(TAG,"Refused module profile request "+target,error);m.setThrowable(error);
                }
            }
            @Override protected void afterHookedMethod(Param m){
                Integer previous=(Integer)m.getObjectExtra("previous");if(previous==null)requested.remove();else requested.set(previous);
            }
        });
        HookReflect.findAndHookMethod(xspace,"checkAndGetXSpaceUserId",int.class,int.class,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m){
                Integer id=requested.get();if(id!=null&&(((Integer)m.args[0])&CloneRegistry.FLAG)!=0)m.setResult(id);
            }
        });
        HookReflect.findAndHookMethod(xspace,"isXSpaceUserId",int.class,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){if(extra((Integer)m.args[0]))m.setResult(true);}
        });
        HookReflect.findAndHookMethod(xspace,"canCrossUser",int.class,int.class,new HookCallback(){
            @Override protected void afterHookedMethod(Param m){
                int from=(Integer)m.args[0],to=(Integer)m.args[1];
                if(ProfileRouting.crossUser(from,to))m.setResult(true);
            }
        });
        // OS1 manager class and exact routing signatures, verified from
        // this ROM's services.jar. DisplayHooks/ManagementRouting/
        // RoutingIdentity are skipped in v1; getUserTypeCount does not
        // exist on OS1 and is not hooked.
        Class<?> manager=HookReflect.findClass("com.miui.server.xspace.XSpaceManagerServiceStub",p.classLoader);
        java.lang.reflect.Method checkControl=HookReflect.findMethodExact(manager,"checkXSpaceControl",
            android.content.Context.class,android.content.pm.ActivityInfo.class,android.content.Intent.class,
            boolean.class,int.class,int.class,String.class,int.class,
            HookReflect.findClass("com.android.server.wm.SafeActivityOptions",p.classLoader));
        java.lang.reflect.Method resolveIntent=HookReflect.findMethodExact(manager,"resolveXSpaceIntent",
            android.content.pm.ActivityInfo.class,android.content.Intent.class,
            HookReflect.findClass("com.android.server.wm.ActivityTaskSupervisor",p.classLoader),
            HookReflect.findClass("android.app.ProfilerInfo",p.classLoader),
            String.class,int.class,int.class,String.class,int.class);
        ProfileBackend.install(p.classLoader);
        // 1.1.12: server-side remark labels (DisplayHooks). Fail-safe:
        // a label-hook failure must never take down the core clone hooks.
        try{DisplayHooks.install(p.classLoader);Log.i(TAG,"DisplayHooks installed");}
        catch(Throwable e){Log.e(TAG,"DisplayHooks install failed, launcher hook remains",e);}
        Hooks.hookMethod(checkControl,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m){ProfileRouting.check(m);}
        });
        Hooks.hookMethod(resolveIntent,new HookCallback(){
            @Override protected void beforeHookedMethod(Param m){ProfileRouting.resolve(m);}
        });
        Hooks.log(TAG+": OS1 native CLONE hooks ready pid="+Process.myPid());
    }
}
