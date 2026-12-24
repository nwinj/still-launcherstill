package dev.still.home;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Monochrome, density-independent strokes. All icons use a 32-unit square. */
final class Glyph extends View {
    enum Shape { RING, SLIDERS, HOURGLASS, BACK, NEXT, CHECK, EMPTY, LOCK, BATTERY, PAGES, PARACHUTE, PLUS, SEARCH, CLEAR, SIGN_OUT }
    final Shape shape;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    int value, count;
    public Glyph(Context context) { this(context, Shape.RING); }
    Glyph(Context context, Shape shape) {
        super(context);
        this.shape = shape;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
    }
    void line(Canvas c,float a,float b,float x,float y) { c.drawLine(a,b,x,y,p); }
    @Override protected void onDraw(Canvas c) {
        int size = Math.min(getWidth(), getHeight());
        float scale = size / 32f;
        c.translate((getWidth()-size)/2f, (getHeight()-size)/2f);
        c.scale(scale,scale);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(Color.WHITE);
        p.setStrokeWidth(1.8f);
        switch (shape) {
            case RING: c.drawCircle(16,16,13,p); break;
            case SLIDERS:
                for (int i=0;i<3;i++) {
                    int y=7+i*9, x=i==1 ? 21 : 11;
                    line(c,4,y,x-3,y); line(c,x+3,y,28,y);
                    c.drawCircle(x,y,3,p);
                }
                break;
            case CLEAR:
                line(c,8,8,24,24); line(c,24,8,8,24); break;
            case SEARCH:
                p.setStrokeWidth(2.1f);
                c.drawCircle(13,13,9,p);
                line(c,19.5f,19.5f,28,28);
                break;
            case SIGN_OUT:
                line(c,14,4,5,4); line(c,5,4,5,28); line(c,5,28,14,28);
                line(c,12,16,29,16);
                line(c,22,9,29,16); line(c,22,23,29,16);
                break;
            case HOURGLASS:
                line(c,7,4,25,4); line(c,7,28,25,28);
                path.reset(); path.moveTo(8,4); path.lineTo(8,7);
                path.cubicTo(8,14,24,18,24,25); path.lineTo(24,28);
                path.moveTo(24,4); path.lineTo(24,7);
                path.cubicTo(24,14,8,18,8,25); path.lineTo(8,28);
                c.drawPath(path,p);
                break;
            case BACK: case NEXT:
                if (shape==Shape.NEXT) c.rotate(180,16,16);
                line(c,20,6,10,16); line(c,10,16,20,26); break;
            case CHECK:
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(16,16,12,p); p.setColor(Color.BLACK); p.setStrokeWidth(2.3f);
                line(c,10,16,14,20); line(c,14,20,22,12); break;
            case EMPTY: c.drawCircle(16,16,11,p); break;
            case LOCK:
                c.drawRoundRect(7,14,25,28,2,2,p);
                c.drawArc(10,3,22,16,180,180,false,p);
                line(c,10,9,10,14); line(c,22,9,22,14); line(c,16,19,16,22); break;
            case BATTERY:
                c.drawRoundRect(1,9,27,23,2,2,p);
                line(c,30,14,30,18);
                p.setStyle(Paint.Style.FILL);
                c.drawRect(3.5f,11.5f,3.5f+21*value/100f,20.5f,p); break;
            case PAGES:
                p.setStrokeWidth(1.5f);
                for (int i=0;i<count;i++) {
                    p.setStyle(value==i? Paint.Style.FILL : Paint.Style.STROKE);
                    c.drawCircle(16,16+(i-(count-1)/2f)*21,4.4f,p);
                }
                break;
            case PARACHUTE:
                p.setStrokeWidth(1.55f);
                path.reset();
                path.moveTo(3,15);
                path.cubicTo(3,-1,29,-1,29,15);
                path.quadTo(25,11,21,15);
                path.quadTo(16,11,11,15);
                path.quadTo(7,11,3,15);
                c.drawPath(path,p);
                line(c,3,15,16,27); line(c,11,15,16,27);
                line(c,21,15,16,27); line(c,29,15,16,27);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(16,27,2.2f,p);
                break;
            case PLUS: line(c,5,16,27,16); line(c,16,5,16,27); break;
        }
    }
}
