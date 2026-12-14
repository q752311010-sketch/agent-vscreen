package com.jj.musechat;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

// One-time data import from the old Muse隧道 app: skills.json (skill
// library) and contacts.txt (WeChat contact index). Files are picked by
// the user, validated, and written to this app's private files dir.
// The contact index never leaves the phone and is never in the repo.
public class ImportActivity extends Activity {
    static final String EXTRA_KIND = "kind"; // "skills" | "contacts"

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, 1); }
        catch (Exception e) { toast("打不开文件选择"); finish(); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) { finish(); return; }
        final Uri uri = data.getData();
        final String kind = getIntent().getStringExtra(EXTRA_KIND);
        new Thread(new Runnable() { public void run() {
            String msg;
            try {
                InputStream is = getContentResolver().openInputStream(uri);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n;
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
                is.close();
                byte[] bytes = bo.toByteArray();
                if ("skills".equals(kind)) {
                    JSONArray arr = new JSONArray(new String(bytes, "UTF-8"));
                    writePrivate("skills.json", bytes);
                    msg = "技能库导入成功：" + arr.length() + " 条";
                } else {
                    String txt = new String(bytes, "UTF-8");
                    int lines = 0;
                    for (String ln : txt.split("\n"))
                        if (ln.trim().length() > 0 && !ln.trim().startsWith("#")) lines++;
                    writePrivate("contacts.txt", bytes);
                    msg = "联系人索引导入成功：" + lines + " 行（只存本机）";
                }
            } catch (Exception e) {
                msg = "导入失败，文件格式不对：" + e.getMessage();
            }
            final String m = msg;
            runOnUiThread(new Runnable() { public void run() { toast(m); finish(); } });
        } }).start();
    }

    private void writePrivate(String name, byte[] bytes) throws Exception {
        File f = new File(getFilesDir(), name);
        FileOutputStream os = new FileOutputStream(f);
        os.write(bytes); os.close();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
}
