package com.puestointeligente.app;

import android.content.Context;
import android.widget.ScrollView;

/** ScrollView que respeta una altura máxima para hojas y diálogos. */
public class MaxScrollView extends ScrollView {
    private int maxHeight = 0;

    public MaxScrollView(Context context) {
        super(context);
    }

    public void setMaxHeight(int px) {
        maxHeight = Math.max(0, px);
        requestLayout();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (maxHeight > 0) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
