package ohi.andre.consolelauncher.tuils;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Layout;
import android.util.AttributeSet;

public class OutlineEditText extends androidx.appcompat.widget.AppCompatEditText {

    private int drawTimes = -1;

    // fish-style autosuggestion, drawn dimmed right after the typed text
    private String ghost = "";
    private int ghostColor = 0xFF7F8794;
    private Paint ghostPaint;

    public void setGhost(String g, int color) {
        String n = g == null ? "" : g;
        if (n.equals(ghost) && color == ghostColor) return;
        ghost = n;
        ghostColor = color;
        invalidate();
    }

    public OutlineEditText(Context context) {
        super(context);
    }

    public OutlineEditText(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public OutlineEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public void draw(Canvas canvas) {
        if(drawTimes == -1) {
            drawTimes = getTag() == null ? 1 : OutlineTextView.redrawTimes;
        }

        for(int c = 0; c < drawTimes; c++) super.draw(canvas);

        drawGhost(canvas);
    }

    private void drawGhost(Canvas canvas) {
        if(ghost.length() == 0) return;

        CharSequence text = getText();
        Layout layout = getLayout();
        if(text == null || text.length() == 0 || layout == null) return;

        int line = layout.getLineForOffset(text.length());
        float x = getCompoundPaddingLeft() + layout.getLineRight(line) - getScrollX();
        float y = getExtendedPaddingTop() + layout.getLineBaseline(line);

        if(ghostPaint == null) ghostPaint = new Paint();
        ghostPaint.set(getPaint());
        ghostPaint.setColor(ghostColor);
        canvas.drawText(ghost, x, y, ghostPaint);
    }
}
