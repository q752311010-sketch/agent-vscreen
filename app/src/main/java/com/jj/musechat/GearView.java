package com.jj.musechat;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
public class GearView extends View {
    public GearView(Context c){super(c);setElevation(8f);}
    protected void onDraw(Canvas cv){
        float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f;
        Paint shadow=new Paint(Paint.ANTI_ALIAS_FLAG);shadow.setColor(Color.argb(120,0,0,0));
        Paint body=new Paint(Paint.ANTI_ALIAS_FLAG);body.setColor(Color.parseColor("#3a424c"));
        Paint light=new Paint(Paint.ANTI_ALIAS_FLAG);light.setColor(Color.parseColor("#5b6672"));
        Paint hole=new Paint(Paint.ANTI_ALIAS_FLAG);hole.setColor(Color.parseColor("#14181d"));
        // circular button base with shadow
        cv.drawCircle(cx,cy+3,w*0.46f,shadow);
        cv.drawCircle(cx,cy,w*0.46f,body);
        cv.drawCircle(cx,cy-2,w*0.42f,light);
        // gear teeth + ring
        Paint gear=new Paint(Paint.ANTI_ALIAS_FLAG);gear.setColor(Color.WHITE);
        float r=w*0.27f;
        for(int i=0;i<8;i++){
            cv.save();cv.rotate(i*45f,cx,cy);
            RectF tooth=new RectF(cx-w*0.055f,cy-r-w*0.075f,cx+w*0.055f,cy-r+w*0.03f);
            cv.drawRoundRect(tooth,4f,4f,gear);
            cv.restore();
        }
        cv.drawCircle(cx,cy,r,gear);
        cv.drawCircle(cx,cy,w*0.115f,hole);
        Paint shine=new Paint(Paint.ANTI_ALIAS_FLAG);shine.setColor(Color.argb(90,255,255,255));
        cv.drawArc(new RectF(cx-w*0.38f,cy-w*0.38f,cx+w*0.38f,cy+w*0.38f),200,90,false,shine);
    }
}
