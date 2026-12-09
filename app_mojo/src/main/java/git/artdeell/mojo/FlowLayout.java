package git.artdeell.mojo;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/**
 * Простой контейнер "плитками с переносом": кладёт детей в ряд, не влезло - переносит на новую строку.
 * Нужен для плиток версий и загрузчиков в окне "Новая сборка".
 */
public class FlowLayout extends ViewGroup {
    private final int mHSpace;
    private final int mVSpace;

    public FlowLayout(Context context) {
        this(context, null);
    }

    public FlowLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        float density = context.getResources().getDisplayMetrics().density;
        mHSpace = (int) (8 * density);
        mVSpace = (int) (8 * density);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int padH = getPaddingLeft() + getPaddingRight();
        int padV = getPaddingTop() + getPaddingBottom();
        boolean unlimited = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED;
        int maxWidth = unlimited ? Integer.MAX_VALUE : MeasureSpec.getSize(widthSpec) - padH;

        int x = 0, y = 0, rowHeight = 0, usedWidth = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            measureChild(child, widthSpec, heightSpec);
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x > 0 && x + cw > maxWidth) {
                y += rowHeight + mVSpace;
                x = 0;
                rowHeight = 0;
            }
            x += cw + mHSpace;
            rowHeight = Math.max(rowHeight, ch);
            usedWidth = Math.max(usedWidth, x - mHSpace);
        }
        int totalHeight = y + rowHeight + padV;
        int width = unlimited ? usedWidth + padH : MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, resolveSize(totalHeight, heightSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int left = getPaddingLeft();
        int maxWidth = (r - l) - getPaddingLeft() - getPaddingRight();
        int x = 0, y = getPaddingTop(), rowHeight = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() == GONE) continue;
            int cw = child.getMeasuredWidth();
            int ch = child.getMeasuredHeight();
            if (x > 0 && x + cw > maxWidth) {
                y += rowHeight + mVSpace;
                x = 0;
                rowHeight = 0;
            }
            child.layout(left + x, y, left + x + cw, y + ch);
            x += cw + mHSpace;
            rowHeight = Math.max(rowHeight, ch);
        }
    }

    @Override
    protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
