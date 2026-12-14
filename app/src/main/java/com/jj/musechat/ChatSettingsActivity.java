package com.jj.musechat;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class ChatSettingsActivity extends Activity {
    LinearLayout list;
    List<TextView> statusViews=new ArrayList<TextView>();
    List<TextView> descViews=new ArrayList<TextView>();
    List<String> keys=new ArrayList<String>();
    List<Button> buttons=new ArrayList<Button>();
    android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    boolean refreshing=false;
    int dp(int v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    GradientDrawable grad(String a,String b,int r){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.parseColor(a),Color.parseColor(b)});d.setCornerRadius(dp(r));return d;}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}

    protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{Color.parseColor("#F6F5FB"),Color.parseColor("#EFEDF8")}));
        LinearLayout titleRow=new LinearLayout(this);titleRow.setOrientation(LinearLayout.HORIZONTAL);titleRow.setGravity(Gravity.CENTER_VERTICAL);titleRow.setPadding(dp(12),dp(12),dp(16),dp(6));
        Button back=new Button(this);back.setText("‹ 返回");back.setTextColor(Color.parseColor("#0E1220"));back.setTextSize(15);back.setBackground(grad("#E9E6FA","#DDD7F7",20));back.setElevation(dp(6));
        back.setOnClickListener(new View.OnClickListener(){public void onClick(View v){finish();}});
        titleRow.addView(back,new LinearLayout.LayoutParams(-2,dp(40)));
        TextView title=new TextView(this);title.setText("  设置");title.setTextColor(Color.parseColor("#0E1220"));title.setTextSize(20);
        titleRow.addView(title,new LinearLayout.LayoutParams(0,-2,1f));
        root.addView(titleRow);
        ScrollView sv=new ScrollView(this);
        list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(14),dp(6),dp(14),dp(30));
        sv.addView(list);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1f));
        setContentView(root);
        build();
    }
    protected void onResume(){super.onResume();refreshing=true;refreshLoop();}
    protected void onPause(){super.onPause();refreshing=false;}
    void refreshLoop(){ if(!refreshing)return; refresh(); ui.postDelayed(new Runnable(){public void run(){refreshLoop();}},1000); }

    void section(String t){
        TextView tv=new TextView(this);tv.setText(t);tv.setTextColor(Color.parseColor("#6B7186"));tv.setTextSize(14);tv.setPadding(dp(4),dp(16),0,dp(6));
        list.addView(tv);
    }
    void row(final String key,String name,String desc,final Runnable act){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14),dp(12),dp(12),dp(12));card.setBackground(grad("#FFFFFF","#FBFAFF",18));card.setElevation(dp(5));
        LinearLayout texts=new LinearLayout(this);texts.setOrientation(LinearLayout.VERTICAL);
        TextView n=new TextView(this);n.setText(name);n.setTextColor(Color.parseColor("#0E1220"));n.setTextSize(16);texts.addView(n);
        TextView d=new TextView(this);d.setText(desc);d.setTextColor(Color.parseColor("#6B7186"));d.setTextSize(12);texts.addView(d);
        card.addView(texts,new LinearLayout.LayoutParams(0,-2,1f));descViews.add(d);
        TextView st=new TextView(this);st.setTextSize(13);st.setPadding(dp(8),0,dp(8),0);
        card.addView(st);keys.add(key);statusViews.add(st);
        Button btn=new Button(this);btn.setText("去开启");btn.setTextColor(Color.WHITE);btn.setTextSize(13);btn.setBackground(grad("#7B6CFF","#6C5CE7",18));btn.setElevation(dp(4));
        btn.setOnClickListener(new View.OnClickListener(){public void onClick(View v){try{act.run();}catch(Exception e){toast("打不开对应设置");}}});
        card.addView(btn,new LinearLayout.LayoutParams(-2,dp(38)));buttons.add(btn);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);
        list.addView(card,lp);
    }
    Intent appDetails(){Intent i=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);i.setData(Uri.parse("package:"+getPackageName()));return i;}
    boolean installed(String pkg){try{getPackageManager().getPackageInfo(pkg,0);return true;}catch(Exception e){return false;}}
    void openPkg(String pkg){Intent i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)startActivity(i);else toast("未安装");}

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
        ScrollView sv=new ScrollView(this);
        TextView tv=new TextView(this);tv.setText(text);tv.setTextColor(Color.WHITE);tv.setTextSize(12);
        tv.setPadding(dp(14),dp(10),dp(14),dp(10));tv.setTextIsSelectable(true);
        sv.addView(tv);
        new android.app.AlertDialog.Builder(this)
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
        new android.app.AlertDialog.Builder(this)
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
        new android.app.AlertDialog.Builder(this)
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
                        new android.app.AlertDialog.Builder(ChatSettingsActivity.this)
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
        android.widget.ScrollView sv=new android.widget.ScrollView(this);
        android.widget.GridLayout gl=new android.widget.GridLayout(this);gl.setColumnCount(3);gl.setPadding(24,24,24,24);
        for(final String[] ic:ICONS){
            android.widget.LinearLayout cell=new android.widget.LinearLayout(this);
            cell.setOrientation(android.widget.LinearLayout.VERTICAL);cell.setGravity(android.view.Gravity.CENTER);
            cell.setPadding(12,12,12,12);
            android.widget.ImageView iv=new android.widget.ImageView(this);
            try{iv.setImageBitmap(android.graphics.BitmapFactory.decodeStream(getAssets().open("icons/"+ic[0]+".png")));}catch(Exception e){}
            iv.setLayoutParams(new android.widget.LinearLayout.LayoutParams(180,180));
            android.widget.TextView tv=new android.widget.TextView(this);tv.setText(ic[1]);tv.setTextColor(0xFFD8DEE6);tv.setTextSize(12);
            cell.addView(iv);cell.addView(tv);
            cell.setOnClickListener(new android.view.View.OnClickListener(){public void onClick(android.view.View v){switchIcon(ic[0],ic[1]);}});
            gl.addView(cell);
        }
        sv.addView(gl);
        new android.app.AlertDialog.Builder(this).setTitle("图标库：点一张换桌面图标")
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
            pm.setComponentEnabledSetting(new android.content.ComponentName(this,ChatActivity.class),
                android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,android.content.pm.PackageManager.DONT_KILL_APP);
            for(String[] ic:ICONS)
                pm.setComponentEnabledSetting(new android.content.ComponentName(this,"com.jj.musechat.Icon"+ic[0]),
                    ic[0].equals(name)?android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED:android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP);
            getSharedPreferences("notify",MODE_PRIVATE).edit().putString("iconName",name).apply();
            toast("桌面图标已换成「"+label+"」，回桌面看看");
        }catch(Exception e){toast("更换失败："+e.getMessage());}
    }
    void vscreenDialog(){
        new android.app.AlertDialog.Builder(this)
            .setTitle("副屏引擎（已合并）")
            .setMessage("指令输入与 Agent-VScreen 执行核心已合并为一个软件，内部直连，无需填令牌。通话只走主屏，支付/转账/红包不走副屏且须主屏确认。")
            .setPositiveButton("测试连接",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    toast("正在测试…");
                    new Thread(new Runnable(){public void run(){
                        final String h=VScreenClient.health(ChatSettingsActivity.this);
                        ui.post(new Runnable(){public void run(){toast("副屏引擎："+h);refresh();}});
                    }}).start();}})
            .setNegativeButton("关闭",null).show();
    }
    // M4: MCP / remote access productized in the instruction tab. Viewing and
    // turning public MCP OFF happen here; turning it ON stays behind the base
    // app's biometric strong-confirm on the Connect tab (never bypassed).
    void mcpDialog(){
        String tail="关",pub="关（默认）",chan="";
        int port=18765;
        try{
            com.kilon.agentvscreen.api.ApiConfig cfg=com.kilon.agentvscreen.api.ApiConfig.INSTANCE;
            port=cfg.getPort();
            String m=cfg.getTailnetMode().getKey();
            tail="builtin".equals(m)?"内置 tsnet 节点":("system".equals(m)?"外部 Tailscale 应用":"关");
        }catch(Exception e){}
        boolean pubOn=false;
        try{
            com.kilon.agentvscreen.host.PublicAccess pa=com.kilon.agentvscreen.host.PublicAccess.INSTANCE;
            pubOn=pa.getEnabled();
            if(pubOn){pub="开";chan="，通道 "+pa.getChannel().getKey();}
        }catch(Exception e){}
        final boolean on=pubOn;
        String msg="私有直连 API/MCP：本机 http://127.0.0.1:"+port+"（/v2 与 MCP 同端口，每智能体独立令牌，远程请求签名防重放）\n"
            +"组网方式："+tail+"\n"
            +"公网 MCP（实验）："+pub+chan+"\n\n"
            +"屏幕文字进智能体前经防注入围栏清洗。开启公网须在接入页过指纹/PIN 强确认；关闭可在此直接关。";
        new android.app.AlertDialog.Builder(this)
            .setTitle("远程接入（MCP）")
            .setMessage(msg)
            .setPositiveButton(on?"关闭公网 MCP":"去接入页开启",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    if(on){
                        new android.app.AlertDialog.Builder(ChatSettingsActivity.this)
                            .setTitle("关闭公网 MCP？")
                            .setMessage("关闭后公网智能体立即连不上；已授权客户端不撤销，重新开启仍须强确认。")
                            .setPositiveButton("确认关闭",new android.content.DialogInterface.OnClickListener(){
                                public void onClick(android.content.DialogInterface d2,int w2){
                                    try{com.kilon.agentvscreen.host.PublicAccess.INSTANCE.disable(ChatSettingsActivity.this,"instruction tab",false);toast("公网 MCP 已关");}
                                    catch(Exception e){toast("关闭失败："+e.getMessage());}
                                    refresh();
                                }})
                            .setNegativeButton("取消",null).show();
                    }else openConnectTab();
                }})
            .setNeutralButton("接入页",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){openConnectTab();}})
            .setNegativeButton("关闭",null).show();
    }
    void openConnectTab(){
        try{
            Intent i=new Intent(this,Class.forName("com.kilon.agentvscreen.ui.MainActivity"));
            i.putExtra("page","CONNECT");
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(i);
        }catch(Exception e){toast("打开接入页失败："+e.getMessage());}
    }
    void qwenDialog(){
        new android.app.AlertDialog.Builder(this)
            .setTitle("本地大脑 Qwen3-1.7B")
            .setMessage(QwenIntent.status(this)+"\n"+QwenIntent.stats(this)
                +"\n81 条意图标签，规则/技能没命中时本地分类，拿不准转云端。"
                +"发送/支付/删除/通话确认不变。")
            .setPositiveButton("下载/续传",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    toast("开始下载模型约1.11GB");
                    new Thread(new Runnable(){public void run(){
                        final String r=QwenIntent.download(ChatSettingsActivity.this,
                            new QwenIntent.Progress(){public void on(long done,long total,String msg){}});
                        ui.post(new Runnable(){public void run(){toast(r);refresh();}});
                    }}).start();
                }})
            .setNeutralButton("删除模型",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    QwenIntent.release();QwenIntent.deleteModel(ChatSettingsActivity.this);
                    toast("模型已删除");refresh();
                }})
            .setNegativeButton("关闭",null).show();
    }
    void researchDialog(){
        final String[] names={"bochaKey","exaKey","githubToken"};
        final String[] hints={"博查 API 密钥（中文网页检索）","Exa API 密钥（英文网页检索）","GitHub 令牌（可选，提高限额）"};
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        final android.widget.EditText[] ets=new android.widget.EditText[3];
        for(int i=0;i<3;i++){ets[i]=new android.widget.EditText(this);
            ets[i].setHint(hints[i]+(ResearchClient.hasKey(this,names[i])?"（已填，留空不改）":""));
            ets[i].setTextColor(Color.WHITE);ets[i].setHintTextColor(Color.parseColor("#8b949e"));
            box.addView(ets[i]);}
        new android.app.AlertDialog.Builder(this)
            .setTitle("自主检索密钥（只存本机）").setView(box)
            .setPositiveButton("保存",new android.content.DialogInterface.OnClickListener(){
                public void onClick(android.content.DialogInterface d,int w){
                    for(int i=0;i<3;i++){String v=ets[i].getText().toString().trim();
                        if(v.length()>0)ResearchClient.saveKey(ChatSettingsActivity.this,names[i],v);}
                    toast("已保存");refresh();
                }})
            .setNegativeButton("取消",null).show();
    }
    void build(){
        section("Tailscale");
        row("tailscale","Tailscale 登录","打开官方 Tailscale 应用登录连接",new Runnable(){public void run(){
            if(installed("com.tailscale.ipn"))openPkg("com.tailscale.ipn");
            else startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://tailscale.com/download/android")));
        }});
        section("连接与权限（Agent-VScreen 统一管理）");
        row("baseperm","连接与权限指引","Shizuku/Stellar、无障碍、悬浮窗、通知、储存、麦克风、电池等只在 Agent-VScreen 向导里设置一次，聊天直接共用，不重复申请、不填令牌",new Runnable(){public void run(){openMainPage("SETUP");}});
        row("basesettings","Agent-VScreen 设置","原界面全部功能设置（接入/记录/权限表/远程等）",new Runnable(){public void run(){openMainPage("SETTINGS");}});
        section("本地指令");
        row("commands","本地指令合集","本地能执行什么、识别规则，点开看全表",new Runnable(){public void run(){showCommands();}});
        row("logs","操作日志","每次发送/本地操作步骤和日志都在这里，点查看",new Runnable(){public void run(){showLogs();}});
        row("voiceengine","语音引擎授权","系统语音引擎要授权时点这里，去给它开麦克风/联网",new Runnable(){public void run(){openVoiceEngine();}});
        section("微信联系人索引（本地）");
        row("contacts","联系人索引","发微信时本地检索收件人；点导入更新看规则",new Runnable(){public void run(){
            new android.app.AlertDialog.Builder(ChatSettingsActivity.this)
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
        }});
        section("消息提示音");
        row("sound","消息提示音","开关、自定义、恢复默认都在这里",new Runnable(){public void run(){soundDialog();}});
        section("副屏引擎（Agent-VScreen）");
        row("vscreen","副屏引擎","已合并内部直连，无需令牌。点测试连接",new Runnable(){public void run(){vscreenDialog();}});
        section("远程接入（MCP）");
        row("mcp","MCP 状态与公网开关","私有直连/内置组网/公网 MCP（默认关），点查看",new Runnable(){public void run(){mcpDialog();}});
        section("本地大脑（Qwen3-1.7B 意图层）");
        row("qwenmodel","本地模型","Qwen3-1.7B Q4 约1.11GB按需下载，断点续传+SHA-256校验。点管理",new Runnable(){public void run(){qwenDialog();}});
        row("research","自主检索密钥","博查/Exa/GitHub 密钥（只存本机），不填只有 GitHub 检索。点填写",new Runnable(){public void run(){researchDialog();}});
        section("数据导入（旧版 Muse隧道）");
        row("importskills","导入技能库","选旧版导出的 skills.json，导入本机技能库",new Runnable(){public void run(){
            Intent i=new Intent(ChatSettingsActivity.this,ImportActivity.class);i.putExtra(ImportActivity.EXTRA_KIND,"skills");startActivity(i);}});
        row("importcontacts","导入联系人索引","选 contacts.txt，只存本机不上传",new Runnable(){public void run(){
            Intent i=new Intent(ChatSettingsActivity.this,ImportActivity.class);i.putExtra(ImportActivity.EXTRA_KIND,"contacts");startActivity(i);}});
        section("关于本软件");
        row("about","Muse隧道 v"+appVersion(),"版本信息与软件说明，点查看",new Runnable(){public void run(){showAbout();}});
        row("update","检查更新","主动检查更新，或开启自动检查更新",new Runnable(){public void run(){updateDialog();}});
        row("shelltest","实测 shell 执行","真跑一条 id 命令，显示 shell uid 才算通",new Runnable(){public void run(){shellTest();}});
    }

    boolean statusOf(String key){
        try{
            if(key.equals("tailscale"))return tailscaleConnected();
            if(key.equals("notification")){NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);return nm!=null&&nm.areNotificationsEnabled();}
            if(key.equals("heads_up"))return headsUpOn();
            if(key.equals("overlay"))return Settings.canDrawOverlays(this);
            if(key.equals("storage")){if(Build.VERSION.SDK_INT>=30)return android.os.Environment.isExternalStorageManager();return checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE")==PackageManager.PERMISSION_GRANTED;}
            if(key.equals("mic"))return checkSelfPermission("android.permission.RECORD_AUDIO")==PackageManager.PERMISSION_GRANTED;
            if(key.equals("battery")){PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);return pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName());}
            if(key.equals("autostart"))return miuiOp(10008);
            if(key.equals("bgpopup"))return miuiOp(10021);
            if(key.equals("wireless"))return Settings.Global.getInt(getContentResolver(),"adb_wifi_enabled",0)==1;
            if(key.equals("baseperm")||key.equals("basesettings"))return ShizukuShell.granted();
            if(key.equals("stellar"))return ShizukuShell.binderAlive()&&ShizukuShell.granted();
            if(key.equals("shelltest"))return ShizukuShell.binderAlive()&&ShizukuShell.granted();
            if(key.equals("commands")||key.equals("voiceengine")||key.equals("logs")||key.equals("about")||key.equals("update")||key.equals("iconlib"))return true;
            if(key.equals("vscreen"))return VScreenClient.configured(this);
            if(key.equals("contacts"))return contactCount()>0;
            if(key.equals("sound"))return getSharedPreferences("notify",MODE_PRIVATE).getBoolean("soundOn",true);
            if(key.equals("qwenmodel"))return QwenIntent.modelReady(this);
            if(key.equals("research"))return true;
        }catch(Exception e){}
        return false;
    }
    String labelOf(String key,boolean ok){
        if(key.equals("tailscale"))return ok?"✓ 已连接":(installed("com.tailscale.ipn")?"已安装未连接":"✗ 未安装");
        if(key.equals("autostart")||key.equals("bgpopup"))return ok?"✓ 已开启":"✗ 未开启";
        if(key.equals("shizuku")||key.equals("stellar")){
            String pkg=key.equals("shizuku")?"moe.shizuku.privileged.api":"roro.stellar.manager";
            if(!installed(pkg))return "✗ 未安装";
            if(ok)return "✓ 已授权 uid="+ShizukuShell.serverUid();
            if(!ShizukuShell.binderAlive())return "✗ 服务未连接";
            return "✗ 已连接未授权";
        }
        if(key.equals("shelltest"))return ok?"✓ 可执行":"✗ 不可执行";
        if(key.equals("wireless"))return ok?"✓ 已开启":"✗ 未开启";
        if(key.equals("commands")||key.equals("logs"))return "查看";
        if(key.equals("about"))return "v"+appVersion();
        if(key.equals("iconlib"))return "12 张预设+自定义";
        if(key.equals("update"))return getSharedPreferences("notify",MODE_PRIVATE).getBoolean("autoUpdate",false)?"✓ 自动检查":"手动检查";
        if(key.equals("voiceengine"))return "去授权";
        if(key.equals("vscreen"))return "✓ 本机直连";
        if(key.equals("baseperm"))return ShizukuShell.granted()?"✓ "+ShizukuShell.statusText():"去完成向导";
        if(key.equals("basesettings"))return "打开";
        if(key.equals("contacts"))return "✓ "+contactCount()+" 人";
        if(key.equals("sound")){
            android.content.SharedPreferences sp=getSharedPreferences("notify",MODE_PRIVATE);
            if(!sp.getBoolean("soundOn",true))return "✗ 已关闭";
            return sp.getString("soundUri",null)!=null?"✓ 自定义":"✓ 默认";
        }
        if(key.equals("qwenmodel"))return ok?"✓ 模型就绪":"未下载";
        if(key.equals("research"))return "填写";
        return ok?"✓ 已开启":"✗ 未开启";
    }
    String localIp(){
        try{
            java.util.Enumeration<java.net.NetworkInterface> e=java.net.NetworkInterface.getNetworkInterfaces();
            while(e.hasMoreElements()){
                java.net.NetworkInterface n=e.nextElement();
                if(!n.isUp()||n.isLoopback())continue;
                java.util.Enumeration<java.net.InetAddress> a=n.getInetAddresses();
                while(a.hasMoreElements()){
                    java.net.InetAddress ad=a.nextElement();
                    if(ad instanceof java.net.Inet4Address&&!ad.isLoopbackAddress())return ad.getHostAddress();
                }
            }
        }catch(Exception ex){}
        return "未知";
    }
    void refresh(){
        for(int i=0;i<keys.size();i++){
            String key=keys.get(i);
            boolean ok=statusOf(key);
            TextView st=statusViews.get(i);
            st.setText(labelOf(key,ok));
            st.setTextColor(Color.parseColor(ok?"#10B981":"#FF5A5F"));
            if(key.equals("tailscale"))buttons.get(i).setText("打开");
            else if(key.equals("commands")||key.equals("logs")||key.equals("about"))buttons.get(i).setText("查看");
            else if(key.equals("update"))buttons.get(i).setText("检查");
            else if(key.equals("iconlib"))buttons.get(i).setText("更换");
            else if(key.equals("voiceengine"))buttons.get(i).setText("去授权");
            else if(key.equals("vscreen"))buttons.get(i).setText("配置");
            else if(key.equals("contacts"))buttons.get(i).setText("导入更新");
            else if(key.equals("sound"))buttons.get(i).setText("设置");
            else buttons.get(i).setText(ok?"已开启":"去开启");
            if(key.equals("sound")){
                android.content.SharedPreferences sp=getSharedPreferences("notify",MODE_PRIVATE);
                String nm=sp.getString("soundName",null);
                descViews.get(i).setText(!sp.getBoolean("soundOn",true)?"已关闭，点设置可打开":(nm==null?"默认提示音，点设置可自定义":"自定义："+nm));
            }
            if(key.equals("wireless")){
                int wifi=0,adb=0;
                try{wifi=Settings.Global.getInt(getContentResolver(),"adb_wifi_enabled",0);}catch(Exception e){}
                try{adb=Settings.Global.getInt(getContentResolver(),"adb_enabled",0);}catch(Exception e){}
                descViews.get(i).setText("无线调试:"+(wifi==1?"开":"关")+" ADB:"+(adb==1?"开":"关")+" IP:"+localIp()+" 端口:系统不开放查询，在无线调试页看");
            }
            if(key.equals("heads_up")){
                NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                NotificationChannel ch=nm==null?null:nm.getNotificationChannel("muse_msg");
                descViews.get(i).setText("通知:"+(nm!=null&&nm.areNotificationsEnabled()?"开":"关")+" 通道重要性:"+(ch==null?"未建":String.valueOf(ch.getImportance()))+"（4=高/悬浮）");
            }
            if(key.equals("qwenmodel"))descViews.get(i).setText(QwenIntent.status(this));
            if(key.equals("qwenmodel"))descViews.get(i).setText(QwenIntent.status(this));
            if(key.equals("baseperm")){
                descViews.get(i).setText("特权后端（基座）: "+ShizukuShell.statusText()+" uid="+ShizukuShell.serverUid()+"；聊天与副屏共用，不再分别授权");
            }
        }
    }
    boolean headsUpOn(){
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(nm==null||!nm.areNotificationsEnabled())return false;
        NotificationChannel ch=nm.getNotificationChannel("muse_msg");
        if(ch==null){
            ch=new NotificationChannel("muse_msg","Muse 新消息",NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Muse 发来新消息时悬浮弹窗提醒");
            nm.createNotificationChannel(ch);
            ch=nm.getNotificationChannel("muse_msg");
        }
        return ch!=null&&ch.getImportance()>=NotificationManager.IMPORTANCE_HIGH;
    }
    // MIUI custom app-ops: 10008=autostart, 10021=background start activity.
    boolean miuiOp(int op){
        try{
            AppOpsManager ao=(AppOpsManager)getSystemService(APP_OPS_SERVICE);
            java.lang.reflect.Method m=AppOpsManager.class.getMethod("checkOpNoThrow",int.class,int.class,String.class);
            int r=(Integer)m.invoke(ao,op,android.os.Process.myUid(),getPackageName());
            return r==AppOpsManager.MODE_ALLOWED;
        }catch(Exception e){return false;}
    }
    protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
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
                    android.content.pm.ShortcutInfo si=new android.content.pm.ShortcutInfo.Builder(this,"custom-icon")
                        .setShortLabel("Muse隧道")
                        .setIcon(android.graphics.drawable.Icon.createWithBitmap(bmp))
                        .setIntent(new Intent(this,ChatActivity.class).setAction(Intent.ACTION_MAIN))
                        .build();
                    sm.requestPinShortcut(si,null);
                    toast("已生成自定义图标快捷方式，确认添加到桌面");
                }else toast("自定义图标已保存，此桌面不支持添加快捷方式");
            }catch(Exception e){toast("上传失败："+e.getMessage());}
        }

        if(req==43&&res==RESULT_OK&&data!=null&&data.getData()!=null){importContacts(data.getData());return;}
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
                android.media.Ringtone r=android.media.RingtoneManager.getRingtone(this,u);
                if(r!=null)r.play();
            }catch(Exception e){}
            refresh();
        }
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
        new android.app.AlertDialog.Builder(this)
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
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(8),dp(18),0);
        final android.widget.EditText[] ets=new android.widget.EditText[5];
        String[] hints={"显示名（必填，如：张三）","别名（多个逗号分隔，如：三哥,老张）","微信号（搜索最准）","手机号","昵称"};
        for(int i=0;i<5;i++){ets[i]=new android.widget.EditText(this);ets[i].setHint(hints[i]);ets[i].setTextColor(Color.WHITE);ets[i].setHintTextColor(Color.parseColor("#8b949e"));box.addView(ets[i]);}
        new android.app.AlertDialog.Builder(this)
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
    void showCommands(){
        try{
            java.io.InputStream is=getAssets().open("commands.txt");
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[8192];int n;while((n=is.read(buf))>0)out.write(buf,0,n);
            TextView tv=new TextView(this);tv.setText(new String(out.toByteArray(),"UTF-8"));tv.setTextSize(14);tv.setPadding(dp(16),dp(8),dp(16),dp(8));
            ScrollView sv=new ScrollView(this);sv.addView(tv);
            new android.app.AlertDialog.Builder(this).setTitle("本地指令合集").setView(sv).setPositiveButton("好",null).show();
        }catch(Exception e){toast("读不到合集");}
    }
    void openVoiceEngine(){
        // Find whichever app provides speech recognition on this phone and
        // open its app-info page so JJ can grant mic/network there.
        try{
            Intent probe=new Intent("android.speech.action.RECOGNIZE_SPEECH");
            java.util.List<android.content.pm.ResolveInfo> list=getPackageManager().queryIntentActivities(probe,0);
            String chosen=null;
            if(list!=null)for(android.content.pm.ResolveInfo ri:list){
                String pkg=ri.activityInfo.packageName;
                if(pkg.contains("miui")||pkg.contains("xiaomi")){chosen=pkg;break;}
                if(chosen==null)chosen=pkg;
            }
            if(chosen==null&&installed("com.miui.voiceassist"))chosen="com.miui.voiceassist";
            if(chosen!=null){
                String pkg=chosen;
                Intent i=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:"+pkg));startActivity(i);
                toast("给这个语音引擎开麦克风和联网权限");
                return;
            }
        }catch(Exception e){}
        try{
            Intent i=new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:com.miui.voiceassist"));startActivity(i);
        }catch(Exception e){toast("在系统设置>应用里搜「语音引擎」授权");}
    }
    boolean tailscaleConnected(){
        try{
            java.util.Enumeration<java.net.NetworkInterface> e=java.net.NetworkInterface.getNetworkInterfaces();
            while(e.hasMoreElements()){
                java.net.NetworkInterface n=e.nextElement();
                if(!n.isUp())continue;
                java.util.Enumeration<java.net.InetAddress> a=n.getInetAddresses();
                while(a.hasMoreElements()){
                    String ip=a.nextElement().getHostAddress();
                    if(ip!=null&&ip.startsWith("100.")){
                        int second=Integer.parseInt(ip.split("\\.")[1]);
                        if(second>=64&&second<=127)return true;
                    }
                }
            }
        }catch(Exception ex){}
        return false;
    }
    void soundDialog(){
        final android.content.SharedPreferences sp=getSharedPreferences("notify",MODE_PRIVATE);
        boolean on=sp.getBoolean("soundOn",true);
        String nm=sp.getString("soundName",null);
        String[] items=new String[]{
            on?"关闭提示音":"开启提示音",
            "自定义提示音（选音频文件）"+(nm==null?"":"，当前："+nm),
            "恢复默认提示音"};
        new android.app.AlertDialog.Builder(this).setTitle("消息提示音")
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
    void shellTest(){
        toast("正在实测…");
        new Thread(new Runnable(){public void run(){
            final String r=ShizukuShell.exec("id",10000);
            ui.post(new Runnable(){public void run(){
                new android.app.AlertDialog.Builder(ChatSettingsActivity.this).setTitle("shell 实测结果").setMessage(r).setPositiveButton("好",null).show();
                refresh();
            }});
        }}).start();
    }
    void openMainPage(String page){
        Intent i=new Intent();i.setClassName(getPackageName(),"com.kilon.agentvscreen.ui.MainActivity");
        if(page!=null)i.putExtra("page",page);startActivity(i);
    }
    void requestManager(String pkg,String name){ openMainPage("SETUP"); }
}
