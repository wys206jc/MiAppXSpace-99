package io.github.isxlan0.miappxspace;
import java.io.*;import java.util.*;
final class ParitySettings{
 static final File FILE=new File(Registry.DIR,"settings.properties");
 static Properties read(){Properties p=new Properties();try{if(FILE.isFile())try(FileInputStream i=new FileInputStream(FILE)){p.load(i);}}catch(Exception ignored){}return p;}
 static boolean get(String k,boolean d){return "1".equals(read().getProperty(k,d?"1":"0"));}
 static void set(String k,boolean v)throws Exception{Properties p=read();p.setProperty(k,v?"1":"0");Registry.DIR.mkdirs();File t=new File(Registry.DIR,"settings.properties.new");try(FileOutputStream o=new FileOutputStream(t)){p.store(o,"MiApp settings");o.getFD().sync();}android.system.Os.chmod(t.getPath(),0644);if(!t.renameTo(FILE))throw new IOException("settings rename failed");}
 static boolean spaceShown(String kind,int id){return get(kind+"."+id,true);}
}
