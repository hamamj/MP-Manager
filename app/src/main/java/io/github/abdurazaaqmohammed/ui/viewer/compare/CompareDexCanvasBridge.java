package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.view.View;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.text.TextDiffHunk;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/** Makes DEX and ARSC side-by-side diffs use the same canvas renderer as AXML compare. */
final class CompareDexCanvasBridge {

    private static final List<Integer> diffHunkIndices = new ArrayList<>();
    private static final List<Integer> diffHunkLines = new ArrayList<>();
    private static int currentDiffHunkCursor = -1;

    private CompareDexCanvasBridge() {
    }

    static void attach(CompareDexActivity activity) {
        if (activity.findViewById(R.id.dex_diff_canvas) == null) return;
        activity.diffAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                refresh(activity);
            }
        });
        refresh(activity);
    }

    static void refresh(CompareDexActivity activity) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        View listWrap = activity.findViewById(R.id.dex_diff_list_wrap);
        if (canvas == null) return;
        boolean unified = activity.isUnified();
        boolean empty = activity.diffLines.isEmpty();
        diffHunkIndices.clear();
        diffHunkLines.clear();
        currentDiffHunkCursor = -1;
        if (!unified && !empty) {
            List<DualDiffCanvasView.PaneLine> left = new ArrayList<>();
            List<DualDiffCanvasView.PaneLine> right = new ArrayList<>();
            for (LineDiff line : activity.diffLines) {
                if (line.oldNumber > 0) left.add(new DualDiffCanvasView.PaneLine(line.oldLine, line.oldNumber));
                if (line.newNumber > 0) right.add(new DualDiffCanvasView.PaneLine(line.newLine, line.newNumber));
            }
            List<TextDiffEngine.DiffHunk> hunks = canvasHunks(activity.diffLines);
            for (int i = 0; i < hunks.size(); i++) {
                TextDiffEngine.DiffHunk hunk = hunks.get(i);
                if (hunk.tag != com.github.difflib.text.DiffRow.Tag.EQUAL) {
                    diffHunkIndices.add(i);
                    diffHunkLines.add(hunk.firstDiffIndex);
                }
            }
            canvas.setData(left, right, hunks);
        }
        canvas.setVisibility(!unified && !empty ? View.VISIBLE : View.GONE);
        if (listWrap != null) listWrap.setVisibility(unified && !empty ? View.VISIBLE : View.GONE);
    }

    private static List<TextDiffEngine.DiffHunk> canvasHunks(List<LineDiff> lines) {
        List<TextDiffHunk> hunks = ServiceLocator.get().compareTextDiff().buildHunks(lines);
        List<TextDiffEngine.DiffHunk> out = new ArrayList<>(hunks.size());
        for (TextDiffHunk h : hunks) {
            out.add(new TextDiffEngine.DiffHunk(h.tag, h.leftStart, h.leftEnd,
                    h.rightStart, h.rightEnd, h.firstDiffIndex));
        }
        return out;
    }

    /** Jumps to the next or previous difference when the canvas is active. */
    static boolean gotoDifference(CompareDexActivity activity, boolean next) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas == null || canvas.getVisibility() != View.VISIBLE || diffHunkIndices.isEmpty()) return false;
        currentDiffHunkCursor = next
                ? (currentDiffHunkCursor + 1) % diffHunkIndices.size()
                : (currentDiffHunkCursor <= 0 ? diffHunkIndices.size() - 1 : currentDiffHunkCursor - 1);
        canvas.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
        return true;
    }

    /** Returns true when the canvas handled the jump. */
    static boolean scrollToLine(CompareDexActivity activity, int index) {
        DualDiffCanvasView canvas = activity.findViewById(R.id.dex_diff_canvas);
        if (canvas == null || canvas.getVisibility() != View.VISIBLE
                || index < 0 || index >= activity.diffLines.size()) return false;
        int best = -1;
        for (int i = 0; i < diffHunkLines.size(); i++) {
            if (diffHunkLines.get(i) <= index) best = i;
            else break;
        }
        if (best >= 0) {
            currentDiffHunkCursor = best;
            canvas.scrollToHunk(diffHunkIndices.get(best));
        }
        return true;
    }
}
