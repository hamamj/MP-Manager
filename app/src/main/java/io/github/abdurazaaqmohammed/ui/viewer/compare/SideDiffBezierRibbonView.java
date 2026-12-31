package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;

/** Draws cubic Bezier ribbons inside the 3 mm center bridge of side-by-side diff rows. */
public final class SideDiffBezierRibbonView extends View {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon = new Path();

    private RecyclerView list;
    private List<LineDiff> lines;
    private int deletedColor;
    private int insertedColor;
    private int changeColor;
    private java.util.function.BooleanSupplier unifiedSupplier;

    public SideDiffBezierRibbonView(Context context) {
        super(context);
        init(context);
    }

    public SideDiffBezierRibbonView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        setWillNotDraw(false);
        fillPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 1f, context.getResources().getDisplayMetrics()));
    }

    /** Binds the view to one diff list. Called once from the activity. */
    static void attach(CompareDexActivity activity) {
        SideDiffBezierRibbonView view = activity.findViewById(R.id.dex_diff_beziers);
        if (view == null || activity.diffListView == null) return;
        view.bind(activity);
    }

    private void bind(CompareDexActivity activity) {
        this.list = activity.diffListView;
        this.lines = activity.diffLines;
        this.deletedColor = activity.bgDeletedColor;
        this.insertedColor = activity.bgInsertedColor;
        this.changeColor = androidx.core.graphics.ColorUtils.blendARGB(
                deletedColor, insertedColor, 0.5f);
        this.unifiedSupplier = activity::isUnified;
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                invalidate();
            }
        });
        RecyclerView.Adapter<?> adapter = list.getAdapter();
        if (adapter != null) {
            adapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
                @Override
                public void onChanged() {
                    invalidate();
                }
            });
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (unifiedSupplier == null || unifiedSupplier.getAsBoolean()
                || list == null || lines == null || lines.isEmpty()) return;

        Segment seg = null;
        int count = list.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = list.getChildAt(i);
            View bridge = child.findViewById(R.id.side_bridge);
            if (bridge == null) continue;
            int pos = list.getChildAdapterPosition(child);
            if (pos == RecyclerView.NO_POSITION || pos >= lines.size()) continue;
            LineDiff line = lines.get(pos);
            float gx1 = child.getLeft() + bridge.getLeft();
            float gx2 = child.getLeft() + bridge.getRight();
            float top = child.getTop() + bridge.getTop();
            float bottom = child.getTop() + bridge.getBottom();
            boolean hasOld = line.oldNumber != 0;
            boolean hasNew = line.newNumber != 0;
            if (seg == null || seg.tag != line.tag || seg.gx1 != gx1 || seg.gx2 != gx2) {
                draw(canvas, seg);
                seg = new Segment(line.tag, gx1, gx2);
            }
            seg.accept(top, bottom, hasOld, hasNew);
        }
        draw(canvas, seg);
    }

    private void draw(Canvas canvas, Segment seg) {
        if (seg == null || !seg.hasContent()) return;
        int color = colorFor(seg.tag);
        if (color == 0) return;
        fillPaint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(color, 0x55));
        borderPaint.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(color, 0xFF));

        float ly1 = seg.hasOld ? seg.ly1 : seg.firstTop;
        float ly2 = seg.hasOld ? seg.ly2 : seg.firstTop;
        float ry1 = seg.hasNew ? seg.ry1 : seg.firstTop;
        float ry2 = seg.hasNew ? seg.ry2 : seg.firstTop;
        float midX = (seg.gx1 + seg.gx2) * 0.5f;

        ribbon.reset();
        ribbon.moveTo(seg.gx1, ly1);
        ribbon.cubicTo(midX, ly1, midX, ry1, seg.gx2, ry1);
        ribbon.lineTo(seg.gx2, ry2);
        ribbon.cubicTo(midX, ry2, midX, ly2, seg.gx1, ly2);
        ribbon.close();
        canvas.drawPath(ribbon, fillPaint);

        ribbon.reset();
        ribbon.moveTo(seg.gx1, ly1);
        ribbon.cubicTo(midX, ly1, midX, ry1, seg.gx2, ry1);
        canvas.drawPath(ribbon, borderPaint);

        ribbon.reset();
        ribbon.moveTo(seg.gx1, ly2);
        ribbon.cubicTo(midX, ly2, midX, ry2, seg.gx2, ry2);
        canvas.drawPath(ribbon, borderPaint);
    }

    private int colorFor(DiffRow.Tag tag) {
        return switch (tag) {
            case DELETE -> deletedColor;
            case INSERT -> insertedColor;
            case CHANGE -> changeColor;
            default -> 0;
        };
    }

    private static final class Segment {
        final DiffRow.Tag tag;
        final float gx1;
        final float gx2;
        float firstTop;
        float ly1, ly2, ry1, ry2;
        boolean hasOld, hasNew;

        Segment(DiffRow.Tag tag, float gx1, float gx2) {
            this.tag = tag;
            this.gx1 = gx1;
            this.gx2 = gx2;
            this.firstTop = Float.MAX_VALUE;
        }

        void accept(float top, float bottom, boolean old, boolean isNew) {
            if (firstTop == Float.MAX_VALUE) firstTop = top;
            if (old) {
                if (!hasOld) ly1 = top;
                ly2 = bottom;
                hasOld = true;
            }
            if (isNew) {
                if (!hasNew) ry1 = top;
                ry2 = bottom;
                hasNew = true;
            }
        }

        boolean hasContent() {
            return firstTop != Float.MAX_VALUE && (hasOld || hasNew);
        }
    }
}
