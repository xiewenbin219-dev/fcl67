package com.tungsten.fcl.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import com.bumptech.glide.Glide;
import com.tungsten.fclauncher.utils.FCLPath;
import com.tungsten.fcl.setting.Profiles;
import com.tungsten.fcl.ui.download.modpack.ModpackInstaller;
import com.tungsten.fclcore.auth.authlibinjector.AuthlibInjectorAccount;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.Random;

public final class Realm67 {
    public static final String AUTH="https://accounts.alasxwb.top/api/yggdrasil/";
    static final String BASE="https://dl.alasxwb.top/fcl/";
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static InputStream open(String path) throws IOException {
        URLConnection c=new URL(BASE+path).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(60000); c.setUseCaches(false);
        return c.getInputStream();
    }
    static JSONObject json(String name) throws Exception {
        try(BufferedReader r=new BufferedReader(new InputStreamReader(open(name),StandardCharsets.UTF_8))){
            StringBuilder b=new StringBuilder(); String line;
            while((line=r.readLine())!=null)b.append(line);
            return new JSONObject(b.toString());
        }
    }
    static String hash(File file) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf=new byte[65536]; int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
        }
        return String.format("%064x",new java.math.BigInteger(1,md.digest()));
    }
    static void fetch(File dest,String sha) throws Exception {
        if(!sha.matches("[0-9a-f]{64}"))throw new IOException("无效的文件摘要");
        if(dest.isFile() && hash(dest).equals(sha))return;
        File tmp=File.createTempFile("f67",".part",dest.getParentFile());
        try (InputStream in = open("files/" + sha)) {
            Files.copy(in,tmp.toPath(),StandardCopyOption.REPLACE_EXISTING);
            if(!hash(tmp).equals(sha))throw new IOException("下载校验失败 "+dest.getName());
            Files.move(tmp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }
    public static synchronized void sync(File root,Object account) throws Exception {
        if (!(account instanceof AuthlibInjectorAccount a) || !AUTH.equals(a.getServer().getUrl()))
            throw new IOException("请在账号页登录 67 神殿外置账号");
        File mods=new File(root,"mods");mods.mkdirs();
        if(!mods.getCanonicalFile().equals(new File(root.getCanonicalFile(),"mods")))throw new IOException("模组目录异常");
        JSONArray list=json("pack.json").getJSONArray("mods");
        for(int i=0;i<list.length();i++){
            JSONObject m=list.getJSONObject(i);
            String name=m.getString("name");
            if(!name.matches("[a-zA-Z0-9_+ .-]+[.]jar"))throw new IOException("模组名异常");
            fetch(new File(mods,name),m.getString("sha256"));
        }
        File incompatibleRenderer = new File(mods, "VulkanMod-0.6.7+1.21.1.jar");
        if (incompatibleRenderer.isFile()) {
            Files.delete(incompatibleRenderer.toPath());
        }
    }
    static void browse(Activity a,String url){
        a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
    }
    public static void menu(Activity a){
        new AlertDialog.Builder(a).setTitle("67 神殿 · Fabric 1.21.1")
          .setItems(new String[]{"注册、补填 QQ 或更换皮肤","安装 FCL67 手机整合包","服务器介绍","下载新版启动器"}, (d, i) -> {
            if (i != 1) {
                browse(a, new String[]{"https://accounts.alasxwb.top/", "", "https://mc.alasxwb.top/", BASE}[i]);
                return;
            }
            var p=Profiles.getSelectedProfile();
            if(p.getRepository().versionIdConflicts("FCL67")){
                Toast.makeText(a,"请选择 FCL67 实例，启动时自动同步模组",Toast.LENGTH_LONG).show();return;
            }
            Toast.makeText(a,"正在获取手机整合包，请稍候",Toast.LENGTH_LONG).show();
            worker.execute(() -> {
                try {
                    File pack=new File(a.getCacheDir(),"FCL67.mrpack");
                    fetch(pack,json("pack.json").getString("archive"));
                    var manifest=ModpackHelper.readModpackManifest(pack.toPath(),StandardCharsets.UTF_8);
                    a.runOnUiThread(() -> {
                        if (!a.isDestroyed() && !a.isFinishing() && !p.getRepository().versionIdConflicts("FCL67")) {
                            ModpackInstaller.installModpack(a, ModpackInstaller.getModpackInstallTask(a, p, pack, manifest, "FCL67"), false);
                        }
                    });
                } catch (Exception e) {
                    a.runOnUiThread(() -> Toast.makeText(a, "整合包获取失败 " + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            });
          }).setNegativeButton("关闭",null).show();
    }
    public static void start(Activity a){
        var prefs=a.getSharedPreferences("realm67",0);
        if (!prefs.getBoolean("seen", false)) {
            menu(a);
            prefs.edit().putBoolean("seen", true).apply();
        }
        worker.execute(() -> {
            try {
                JSONObject latest=json("latest.json");
                if (latest.getInt("code") > a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode) {
                    a.runOnUiThread(() -> {
                        if (!a.isDestroyed() && !a.isFinishing()) {
                            new AlertDialog.Builder(a).setTitle("FCL67 有新版本")
                                    .setPositiveButton("下载更新", (d, i) -> browse(a, latest.optString("url", BASE)))
                                    .setNegativeButton("稍后", null).show();
                        }
                    });
                }
            } catch (Exception ignored) {
                // Ignore update check failures and keep the launcher available offline.
            }
        });
        // 每次启动随机挑选一张内置二次元背景；用户自定义背景优先。
        worker.execute(() -> {
            try {
                File light=new File(FCLPath.LT_BACKGROUND_PATH),dark=new File(FCLPath.DK_BACKGROUND_PATH);
                if(light.exists()||dark.exists())return;
                JSONObject index;
                try (InputStream input = a.getAssets().open("backgrounds/index.json")) {
                    StringBuilder content = new StringBuilder();
                    byte[] chunk = new byte[1024];
                    int count;
                    while ((count = input.read(chunk)) != -1) {
                        content.append(new String(chunk, 0, count, StandardCharsets.UTF_8));
                    }
                    index = new JSONObject(content.toString());
                }
                JSONArray images=index.getJSONArray("images");
                if(images.length()==0)return;
                String image=images.getString(new Random().nextInt(images.length()));
                if(!image.matches("[a-zA-Z0-9_-]+\\.(png|jpg|webp)"))return;
                a.runOnUiThread(() -> {
                    if (a.isDestroyed() || a.isFinishing() || light.exists() || dark.exists()) {
                        return;
                    }
                    Glide.with(a).load("file:///android_asset/backgrounds/" + image).centerCrop().into(new com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>(){
                        @Override public void onResourceReady(android.graphics.drawable.Drawable resource,com.bumptech.glide.request.transition.Transition<? super android.graphics.drawable.Drawable> transition) {
                            if (a.isDestroyed() || a.isFinishing() || light.exists() || dark.exists()) {
                                return;
                            }
                            android.view.View view=a.findViewById(com.tungsten.fcl.R.id.background);
                            android.graphics.drawable.Drawable old=view.getBackground();
                            android.graphics.drawable.TransitionDrawable fade=new android.graphics.drawable.TransitionDrawable(new android.graphics.drawable.Drawable[]{old,resource});
                            fade.setCrossFadeEnabled(true);view.setBackground(fade);fade.startTransition(650);
                        }
                        @Override public void onLoadCleared(android.graphics.drawable.Drawable placeholder) {
                        }
                    });
                });
            } catch (Exception ignored) {
                // The launcher keeps its existing theme when the background pool is unreachable.
            }
        });
    }
}
