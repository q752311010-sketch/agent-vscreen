package com.jj.musechat;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.AssetManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;

// Remaining chat-side settings, shown as rows in the chat left drawer.
// The old Muse settings page is gone: anything Agent-VScreen already
// owns (permissions, connection, MCP, Tailscale, voice engine, shell)
// is NOT duplicated here; those live in the base interface and the
// chat layer calls them over the in-process channel.
class DrawerSettings {
final Activity host;
android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
static final int MODE_PRIVATE=Context.MODE_PRIVATE;
static final int RESULT_OK=Activity.RESULT_OK;
static final String CLIPBOARD_SERVICE=Context.CLIPBOARD_SERVICE;
static final String SHORTCUT_SERVICE=Context.SHORTCUT_SERVICE;
DrawerSettings(Activity host){this.host=host;}
int dp(int v){return (int)(v*host.getResources().getDisplayMetrics().density+0.5f);}
void toast(String s){Toast.makeText(host,s,Toast.LENGTH_SHORT).show();}
void refresh(){}
SharedPreferences getSharedPreferences(String n,int m){return host.getSharedPreferences(n,m);}
AssetManager getAssets(){return host.getAssets();}
File getFilesDir(){return host.getFilesDir();}
File getExternalFilesDir(String t){return host.getExternalFilesDir(t);}
String getPackageName(){return host.getPackageName();}
PackageManager getPackageManager(){return host.getPackageManager();}
android.content.ContentResolver getContentResolver(){return host.getContentResolver();}
Object getSystemService(String n){return host.getSystemService(n);}
void startActivity(Intent i){host.startActivity(i);}
void startActivityForResult(Intent i,int r){host.startActivityForResult(i,r);}
FileOutputStream openFileOutput(String n,int m) throws java.io.FileNotFoundException {return host.openFileOutput(n,m);}
 java.io.File logFile(){
        java.io.File dir=getExternalFilesDir(null);
        if(dir!=null)return new java.io.File(dir,"logs.txt");
        return new java.io.File(getFilesDir(),"wechat-send.log");
    }
    String readLogs(){
        try{
            java.io.File f=logFile();
            if(!f.exists())f=new java.io.File(getFilesDir(),"wechat-send.log");
            if(!f.exists())return "还没有日志。执行一次发送或本地指令后，这里会显示每一步。";
            java.io.FileInputStream is=new java.io.FileInputStream(f);
            java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;
            while((n=is.read(buf))>0)bo.write(buf,0,n);
            is.close();
            String t=new String(bo.toByteArray(),"UTF-8");
            if(t.length()>30000)t="……（只显示最近部分）\n"+t.substring(t.length()-30000);
            return t;
        }catch(Exception e){return "日志读取失败："+e.getMessage();}
    }
    void showLogs(){
        final String text=readLogs();
        ScrollView sv=new ScrollView(host);
        TextView tv=new TextView(host);tv.setText(text);tv.setTextColor(Color.WHITE);tv.setTextSize(12);
        tv.setPadding(dp(14),dp(10),dp(14),dp(10));tv.setTextIsSelectable(true);
        sv.addView(tv);
        new android.app.AlertDialog.Builder(host)
            .setTitle("操作日志")
            .setView(sv)
            .setPositiveButton("复制日志",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("logs",text));
                    toast("日志已复制");
                }})
            .setNeutralButton("清空",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    try{new java.io.FileOutputStream(logFile()).close();}catch(Exception e){}
                    try{new java.io.FileOutputStream(new java.io.File(getFilesDir(),"wechat-send.log")).close();}catch(Exception e){}
                    toast("日志已清空");
                }})
            .setNegativeButton("关闭",null)
            .show();
    }
    String appVersion(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(Exception e){return "?";}
    }
    void showAbout(){
        String msg="软件名称：Muse隧道\n版本号：v"+appVersion()+"\n包名："+getPackageName()+"\nGitHub：https://github.com/q752311010-sketch/agent-vscreen"
            +"\n\n说明：JJ 专属的 Muse 隧道与手机操作软件。在大陆国内网络环境下不用梯子，也能正常使用 Muse 部分功能；后期内置 Tailscale 内网穿透组网。简单指令在手机本地直接执行（打开应用、发微信、视频/语音通话、红包、天气等），优先调用系统层面权限（Shizuku/Stellar），不依赖服务器。操作日志在设置→操作日志里查看。目标：用户只需告诉 Muse 想做什么，Muse 通过本软件取得手机最高控制权限独自完成——软件聊天里的指令偏向本地化调取系统命令执行，Muse 云端指令偏向更高效、更快捷、更智能地执行，最终实现本地化独立完成用户所有指令需求。"
            +"\n\n版本规律：小版本号逐次叠加（1.0、1.1、1.2……），每 10 个小版本号进一位大版本号（1.9 之后是 2.0）。"
            +"\n\n"+changelogText();
        new android.app.AlertDialog.Builder(host)
            .setTitle("关于本软件").setMessage(msg)
            .setPositiveButton("打开 GitHub",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/q752311010-sketch/agent-vscreen")));
                }})
            .setNegativeButton("关闭",null).show();
    }
    String changelogText(){
        try{
            java.io.InputStream is=getAssets().open("changelog.txt");
            java.io.ByteArrayOutputStream bo=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            while((n=is.read(buf))>0)bo.write(buf,0,n);
            is.close();
            return new String(bo.toByteArray(),"UTF-8");
        }catch(Exception e){return "";}
    }
    void updateDialog(){
        final boolean auto=getSharedPreferences("notify",MODE_PRIVATE).getBoolean("autoUpdate",false);
        new android.app.AlertDialog.Builder(host)
            .setTitle("检查更新")
            .setMessage("当前版本 v"+appVersion()+"\n更新通道：GitHub 项目 version.json\n自动检查更新："+(auto?"已开启（打开软件时自动检查）":"已关闭"))
            .setPositiveButton("立即检查",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){checkUpdate(true);}})
            .setNeutralButton(auto?"关闭自动检查":"开启自动检查",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    getSharedPreferences("notify",MODE_PRIVATE).edit().putBoolean("autoUpdate",!auto).apply();
                    toast(!auto?"已开启自动检查更新":"已关闭自动检查更新");refresh();
                }})
            .setNegativeButton("取消",null).show();
    }
    void checkUpdate(final boolean manual){
        if(manual)toast("正在检查更新…");
        new Thread(new Runnable(){public void run(){
            try{
                org.json.JSONObject j=Util.getJson("https://raw.githubusercontent.com/q752311010-sketch/agent-vscreen/main/version.json",10000);
                final String latest=j.optString("version",""), notes=j.optString("notes",""), url=j.optString("download","");
                ui.post(new Runnable(){public void run(){
                    if(latest.length()>0&&!latest.equals(appVersion())){
                        new android.app.AlertDialog.Builder(host)
                            .setTitle("有新版本 v"+latest)
                            .setMessage("当前 v"+appVersion()+"\n"+notes)
                            .setPositiveButton("去下载",new android.content.DialogInterface.OnClickListener(){
                                public void onClick(android.content.DialogInterface d,int w){
                                    if(url.length()>0)startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));
                                }})
                            .setNegativeButton("以后再说",null).show();
                    }else if(manual)toast("已是最新版本 v"+appVersion());
                }});
            }catch(Exception e){
                if(manual)ui.post(new Runnable(){public void run(){toast("检查更新失败，网络不通");}});
            }
        }}).start();
    }
    static final String[][] ICONS={
        {"globe","地球A·抱地球"},{"tunnel","隧道口"},{"portal","传送门"},{"key","钥匙拱门"},
        {"minimal","极简圆环"},{"binary","二进制隧道"},{"vortex","二进制漩涡"},{"hold","捧地球"},
        {"pinch","捏地球"},{"stylea","毛绒抱地球"},{"styleb","毛绒地球里"},{"random","数字冲浪"}};
    void iconLibrary(){
        android.widget.ScrollView sv=new android.widget.ScrollView(host);
        android.widget.GridLayout gl=new android.widget.GridLayout(host);gl.setColumnCount(3);gl.setPadding(24,24,24,24);
        for(final String[] ic:ICONS){
            android.widget.LinearLayout cell=new android.widget.LinearLayout(host);
            cell.setOrientation(android.widget.LinearLayout.VERTICAL);cell.setGravity(android.view.Gravity.CENTER);
            cell.setPadding(12,12,12,12);
            android.widget.ImageView iv=new android.widget.ImageView(host);
            try{iv.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open("icons/"+ic[0]+".png")));}catch(Exception e){}
            iv.setLayoutParams(new android.widget.LinearLayout.LayoutParams(180,180));
            android.widget.TextView tv=new android.widget.TextView(host);tv.setText(ic[1]);tv.setTextColor(0xFFD8DEE6);tv.setTextSize(12);
            cell.addView(iv);cell.addView(tv);
            cell.setOnClickListener(new android.view.View.OnClickListener(){public void onClick(android.view.View v){switchIcon(ic[0],ic[1]);}});
            gl.addView(cell);
        }
        sv.addView(gl);
        new android.app.AlertDialog.Builder(host).setTitle("图标库：点一张换桌面图标")
            .setView(sv)
            .setPositiveButton("上传图片更换",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(i,77);
                }})
            .setNegativeButton("关闭",null).show();
    }
    void switchIcon(String name,String label){
        try{
            android.content.pm.PackageManager pm=getPackageManager();
            pm.setComponentEnabledSetting(new android.content.ComponentName(host,ChatActivity.class),
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,android.content.pm.PackageManager.DONT_KILL_APP);
            for(String[] ic:ICONS)
                pm.setComponentEnabledSetting(new android.content.ComponentName(host,"com.jj.musechat.Icon"+ic[0]),
                    ic[0].equals(name)?android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED:android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
            getSharedPreferences("notify",MODE_PRIVATE).edit().putString("iconName",name).apply();
            toast("桌面图标已换成「"+label+"」，回桌面看看");
        }catch(Exception e){toast("更换失败："+e.getMessage());}
    }
    void qwenDialog(){
        new android.app.AlertDialog.Builder(host)
            .setTitle("本地大脑 Qwen3-1.7B")
            .setMessage(QwenIntent.status(host)+"\n"+QwenIntent.stats(host)
                +"\n81 条意图标签，规则/技能没命中时本地分类，拿不准转云端。"
                +"发送/支付/删除/通话确认不变。")
            .setPositiveButton("下载/续传",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    toast("开始下载模型约1.11GB");
                    new Thread(new Runnable(){public void run(){
                        final String r=QwenIntent.download(host,
                            new QwenIntent.Progress(){public void on(long done,long total,String msg){}});
                        ui.post(new Runnable(){public void run(){toast(r);refresh();}});
                    }}).start();
                }})
            .setNeutralButton("删除模型",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    QwenIntent.release();QwenIntent.deleteModel(host);
                    toast("模型已删除");refresh();
                }})
            .setNegativeButton("关闭",null).show();
    }
    void researchDialog(){
        final String[] names={"bochaKey","exaKey","githubToken"};
        final String[] hints={"博查 API 密钥（中文网页检索）","Exa API 密钥（英文网页检索）","GitHub 令牌（可选，提高限额）"};
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        final android.widget.EditText[] ets=new android.widget.EditText[3];
        for(int i=0;i<3;i++){ets[i]=new android.widget.EditText(host);
            ets[i].setHint(hints[i]+(ResearchClient.hasKey(host,names[i])?"（已填，留空不改）":""));
            ets[i].setTextColor(Color.WHITE);ets[i].setHintTextColor(Color.parseColor("#8b949e"));
            box.addView(ets[i]);}
        new android.app.AlertDialog.Builder(host)
            .setTitle("自主检索密钥（只存本机）").setView(box)
            .setPositiveButton("保存",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    for(int i=0;i<3;i++){String v=ets[i].getText().toString().trim();
                        if(v.length()>0)ResearchClient.saveKey(host,names[i],v);}
                    toast("已保存");refresh();
                }})
            .setNegativeButton("取消",null).show();
    }
    boolean handleResult(int req,int res,Intent data){
        if(req==77&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            try{
                java.io.InputStream is=getContentResolver().openInputStream(data.getData());
                android.graphics.Bitmap bmp=android.graphics.BitmapFactory.decodeStream(is);
                int side=Math.min(bmp.getWidth(),bmp.getHeight());
                bmp=android.graphics.Bitmap.createBitmap(bmp,(bmp.getWidth()-side)/2,(bmp.getHeight()-side)/2,side,side);
                bmp=android.graphics.Bitmap.createScaledBitmap(bmp,192,192,true);
                java.io.FileOutputStream fos=openFileOutput("custom_icon.png",MODE_PRIVATE);
                bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,fos);fos.close();
                // Android 不允许任意文件直接当启动图标，用桌面快捷方式承载自定义图标
                android.content.pm.ShortcutManager sm=(android.content.pm.ShortcutManager)getSystemService(SHORTCUT_SERVICE);
                if(sm!=null&&sm.isRequestPinShortcutSupported()){
                    android.content.pm.ShortcutInfo si=new android.content.pm.ShortcutInfo.Builder(host,"custom-icon")
                        .setShortLabel("Muse隧道")
                        .setIcon(android.graphics.drawable.Icon.createWithBitmap(bmp))
                        .setIntent(new Intent(host,ChatActivity.class).setAction(Intent.ACTION_MAIN))
                        .build();
                    sm.requestPinShortcut(si,null);
                    toast("已生成自定义图标快捷方式，确认添加到桌面");
                }else toast("自定义图标已保存，此桌面不支持添加快捷方式");
            }catch(Exception e){toast("上传失败："+e.getMessage());}
        }

        if(req==43&&res==RESULT_OK&&data!=null&&data.getData()!=null){importContacts(data.getData());return true;}
        if(req==42&&res==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri u=data.getData();
            try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception e){}
            String name="自定义音频";
            try{
                android.database.Cursor cur=getContentResolver().query(u,null,null,null,null);
                if(cur!=null&&cur.moveToFirst()){
                    int idx=cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if(idx>=0&&cur.getString(idx)!=null)name=cur.getString(idx);
                    cur.close();
                }
            }catch(Exception e){}
            getSharedPreferences("notify",MODE_PRIVATE).edit().putString("soundUri",u.toString()).putString("soundName",name).putBoolean("soundOn",true).apply();
            toast("已设为提示音："+name);
            try{
                android.media.Ringtone r=android.media.RingtoneManager.getRingtone(host,u);
                if(r!=null)r.play();
            }catch(Exception e){}
            refresh();
        }
        return true;
    }
    int contactCount(){
        try{
            java.io.File f=new java.io.File(getFilesDir(),"contacts.txt");
            java.io.InputStream is=f.exists()?new java.io.FileInputStream(f):getAssets().open("contacts.txt");
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;while((n=is.read(buf))>0)out.write(buf,0,n);
            String txt=new String(out.toByteArray(),"UTF-8");
            int c=0;for(String ln:txt.split("\n"))if(ln.contains("\t"))c++;
            return c;
        }catch(Exception e){return 0;}
    }
    void importContacts(android.net.Uri u){
        try{
            java.io.InputStream is=getContentResolver().openInputStream(u);
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;while((n=is.read(buf))>0)out.write(buf,0,n);
            String txt=new String(out.toByteArray(),"UTF-8");
            StringBuilder sb=new StringBuilder();
            for(String ln:txt.split("\n")){
                ln=ln.trim();
                if(ln.length()==0||ln.startsWith("#"))continue;
                if(ln.contains("\t")){sb.append(ln).append("\n");continue;}
                if(ln.contains(",")&&!ln.startsWith("|")){
                    String[] cs=ln.split(",",-1);
                    if(cs.length>=2&&cs[0].trim().length()>0){
                        String[] c=new String[5];
                        for(int i=0;i<5;i++)c[i]=i<cs.length?cs[i].trim():"";
                        c[1]=c[1].replace("|",",");
                        sb.append(c[0]).append("\t").append(c[1]).append("\t").append(c[2]).append("\t").append(c[3]).append("\t").append(c[4]).append("\n");
                        continue;
                    }
                }
                if(!ln.startsWith("|")||ln.contains("---"))continue;
                String[] cols=ln.replaceAll("^\\||\\|$","").split("\\|");
                if(cols.length<3)continue;
                String first=cols[0].trim();
                if(!first.matches("\\d+"))continue;
                String display=cols[1].trim().replace("**","");
                String nick="",wechat="",phone="";
                if(cols.length>=9){nick=cols[2].trim();wechat=cols[3].trim();phone=cols[4].trim();}
                else if(cols.length>=6){nick=cols[3].trim();}
                if(nick.equals("—"))nick="";if(wechat.equals("—"))wechat="";if(phone.equals("—"))phone="";
                String kw=cols[cols.length-1].trim().replace("**","");
                StringBuilder kws=new StringBuilder();
                for(String k:kw.split("[、，,；;]")){
                    k=k.trim();
                    if(k.length()>0&&k.length()<=30){if(kws.length()>0)kws.append(",");kws.append(k);}
                }
                if(display.length()>0)sb.append(display).append("\t").append(kws).append("\t").append(wechat).append("\t").append(phone).append("\t").append(nick).append("\n");
            }
            if(sb.length()==0){toast("没解析出联系人，文件格式不对");return;}
            java.io.FileOutputStream fos=new java.io.FileOutputStream(new java.io.File(getFilesDir(),"contacts.txt"));
            fos.write(sb.toString().getBytes("UTF-8"));fos.close();
            toast("索引已更新："+contactCount()+" 人");refresh();
        }catch(Exception e){toast("导入失败");}
    }
    String contactFormatText(){
        return "索引文件格式（.txt 或 .md，每行一个联系人）：\n\n"
            +"【推荐】Tab 分隔五列：\n显示名\t别名1,别名2\t微信号\t手机号\t昵称\n"
            +"例：张三\t三哥,老张\twxid_zhangsan\t13800000000\t三儿\n\n"
            +"【也认】英文逗号分隔五列：\n显示名,别名1|别名2,微信号,手机号,昵称\n\n"
            +"【也认】Markdown 表格行：\n| 序号 | 显示名 | 昵称 | 微信号 | 手机号 | ... | 别名 |\n\n"
            +"说明：\n1. 显示名必填，其余可空（空列保留分隔符）。\n"
            +"2. 别名多个用英文逗号分隔，指令里说别名也能匹配。\n"
            +"3. 微信号优先用于微信搜索，最准确；没有微信号用手机号，再没有用显示名。\n"
            +"4. 以 # 开头的行是注释，会跳过。\n"
            +"5. 自己用记事本/文档按格式写好，保存为 .txt，点「选文件导入」即可；也可以点「手动添加」逐个加。\n"
            +"6. 索引只存本机私有目录，不上传、不外发。";
    }
    void contactFormatDialog(){
        new android.app.AlertDialog.Builder(host)
            .setTitle("索引文件格式").setMessage(contactFormatText())
            .setPositiveButton("复制模板",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    android.content.ClipboardManager cm=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("contacts","# 显示名\t别名1,别名2\t微信号\t手机号\t昵称\n张三\t三哥,老张\twxid_zhangsan\t13800000000\t三儿\n"));
                    toast("模板已复制，粘贴到文档改成你的联系人");
                }})
            .setNegativeButton("关闭",null).show();
    }
    void addContactDialog(){
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(8),dp(18),0);
        final android.widget.EditText[] ets=new android.widget.EditText[5];
        String[] hints={"显示名（必填，如：张三）","别名（多个逗号分隔，如：三哥,老张）","微信号（搜索最准）","手机号","昵称"};
        for(int i=0;i<5;i++){ets[i]=new android.widget.EditText(host);ets[i].setHint(hints[i]);ets[i].setTextColor(Color.WHITE);ets[i].setHintTextColor(Color.parseColor("#8b949e"));box.addView(ets[i]);}
        new android.app.AlertDialog.Builder(host)
            .setTitle("手动添加联系人索引").setView(box)
            .setPositiveButton("添加",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    String display=ets[0].getText().toString().trim();
                    if(display.length()==0){toast("显示名必填");return;}
                    try{
                        java.io.File f=new java.io.File(getFilesDir(),"contacts.txt");
                        if(!f.exists()){
                            java.io.InputStream is=getAssets().open("contacts.txt");
                            java.io.FileOutputStream fos=new java.io.FileOutputStream(f);
                            byte[] buf=new byte[8192];int n;while((n=is.read(buf))>0)fos.write(buf,0,n);
                            fos.close();is.close();
                        }
                        String line=display+"\t"+ets[1].getText().toString().trim()+"\t"+ets[2].getText().toString().trim()
                            +"\t"+ets[3].getText().toString().trim()+"\t"+ets[4].getText().toString().trim()+"\n";
                        java.io.FileOutputStream fos=new java.io.FileOutputStream(f,true);
                        fos.write(line.getBytes("UTF-8"));fos.close();
                        toast("已添加「"+display+"」，索引共 "+contactCount()+" 人");refresh();
                    }catch(Exception e){toast("添加失败");}
                }})
            .setNegativeButton("取消",null).show();
    }
    void contactsDialog(){
 new android.app.AlertDialog.Builder(host)
                 .setTitle("导入联系人索引")
                 .setMessage("规则：\n1. 选一个索引文件（.md 或 .txt），从文件管理里选。\n2. 文件里每行一个联系人，两种格式都认：\n   · 表格行：| 序号 | 显示名 | ... | 检索关键词 |\n   · 纯文本行：显示名 + Tab + 别名1,别名2\n3. 导入后覆盖当前索引，存在软件私有目录，只在本机用。\n4. 微信号和手机号会保留，用于按需匹配；只存本机，别把安装包外发。\n5. 当前索引 "+contactCount()+" 人。")
                 .setPositiveButton("选文件导入",new android.content.DialogInterface.OnClickListener(){
                     public void onClick(android.content.DialogInterface d,int w){
                         Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                         i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                         try{startActivityForResult(i,43);}catch(Exception e){toast("打不开文件选择");}
                     }})
                 .setNeutralButton("手动添加",new android.content.DialogInterface.OnClickListener(){
                     public void onClick(android.content.DialogInterface d,int w){addContactDialog();}})
                 .setNegativeButton("格式说明",new android.content.DialogInterface.OnClickListener(){
                     public void onClick(android.content.DialogInterface d,int w){contactFormatDialog();}})
                 .show();
}
 void importSkills(){ Intent i=new Intent(host,ImportActivity.class);i.putExtra(ImportActivity.EXTRA_KIND,"skills");host.startActivity(i);}
 void showCommands(){
        try{
            java.io.InputStream is=getAssets().open("commands.txt");
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;while((n=is.read(buf))>0)out.write(buf,0,n);
            TextView tv=new TextView(host);tv.setText(new String(out.toByteArray(),"UTF-8"));tv.setTextSize(14);tv.setPadding(dp(16),dp(8),dp(16),dp(8));
            ScrollView sv=new ScrollView(host);sv.addView(tv);
            new android.app.AlertDialog.Builder(host).setTitle("本地指令合集").setView(sv).setPositiveButton("好",null).show();
        }catch(Exception e){toast("读不到合集");}
    }
    void soundDialog(){
        final android.content.SharedPreferences sp=getSharedPreferences("notify",MODE_PRIVATE);
        boolean on=sp.getBoolean("soundOn",true);
        String nm=sp.getString("soundName",null);
        String[] items=new String[]{
            on?"关闭提示音":"开启提示音",
            "自定义提示音（选音频文件）"+(nm==null?"":"，当前："+nm),
            "恢复默认提示音"};
        new android.app.AlertDialog.Builder(host).setTitle("消息提示音")
            .setItems(items,new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    if(w==0){
                        boolean cur=sp.getBoolean("soundOn",true);
                        sp.edit().putBoolean("soundOn",!cur).apply();
                        toast(!cur?"提示音已开":"提示音已关");refresh();
                    }else if(w==1){
                        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);
                        try{startActivityForResult(i,42);}catch(Exception e){toast("打不开文件选择");}
                    }else{
                        sp.edit().remove("soundUri").remove("soundName").apply();
                        toast("已恢复默认提示音");refresh();
                    }
                }}).show();
    }
   }
