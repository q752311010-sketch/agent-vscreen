package com.jj.musechat;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
// Simple 3D settings gear: soft shadow, violet gradient disc, white gear
// with a top highlight and bottom shade so it reads as a raised button.
public class GearView extends View {
public GearView(Context c){super(c);setElevation(6f);}
protected void onDraw(Canvas cv){
float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f,r=w*0.40f;
Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
// soft drop shadow
p.setColor(Color.argb(70,76,58,180));
cv.drawCircle(cx,cy+r*0.14f,r,p);
// gradient disc (light top-left -> deep violet bottom-right)
p.setShader(new LinearGradient(cx-r,cy-r,cx+r,cy+r,
new int[]{Color.parseColor("#9D8FFF"),Color.parseColor("#7B6CFF"),Color.parseColor("#5B4BD6")},
new float[]{0f,0.55f,1f},Shader.TileMode.CLAMP));
cv.drawCircle(cx,cy,r,p);
p.setShader(null);
// rim highlight
p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w*0.02f);
p.setColor(Color.argb(160,255,255,255));
cv.drawArc(new RectF(cx-r,cy-r,cx+r,cy+r),140,160,false,p);
p.setStyle(Paint.Style.FILL);
// gear: shadow pass then white pass
for(int pass=0;pass<2;pass++){
float oy=pass==0?r*0.07f:0f;
p.setColor(pass==0?Color.argb(90,40,28,110):Color.WHITE);
float gr=r*0.52f;
for(int i=0;i<8;i++){
cv.save();cv.rotate(i*45f,cx,cy+oy);
RectF tooth=new RectF(cx-r*0.11f,cy+oy-gr-r*0.16f,cx+r*0.11f,cy+oy-gr+r*0.06f);
cv.drawRoundRect(tooth,r*0.07f,r*0.07f,p);
cv.restore();
}
cv.drawCircle(cx,cy+oy,gr,p);
}
// centre hole with inner shade
p.setColor(Color.parseColor("#6C5CE7"));
cv.drawCircle(cx,cy,r*0.24f,p);
p.setColor(Color.argb(120,255,255,255));
cv.drawArc(new RectF(cx-r*0.24f,cy-r*0.24f,cx+r*0.24f,cy+r*0.24f),20,140,false,p);
// gloss
p.setColor(Color.argb(70,255,255,255));
cv.drawOval(new RectF(cx-r*0.62f,cy-r*0.86f,cx+r*0.30f,cy-r*0.28f),p);
}
}
