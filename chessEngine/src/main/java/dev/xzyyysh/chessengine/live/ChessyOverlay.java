package dev.xzyyysh.chessengine.live;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyOverlay {

    private static final String BOARD_VIEW = "com.chess.chessboard.view.ChessBoardView";
    private static final String TAG = "cheessy-overlay";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ChessyOverlay() {
    }

    public static void update(Activity activity, String uci, char turn) {
        if (activity == null || uci == null || uci.length() < 4) {
            return;
        }
        if (!ChessySettings.active().enabled()) {
            clear(activity);
            return;
        }
        MAIN.post(() -> draw(activity, uci, turn, 0));
    }

    public static void clear(Activity activity) {
        if (activity == null) {
            return;
        }
        MAIN.post(() -> {
            View content = content(activity);
            if (content instanceof ViewGroup) {
                View view = ((ViewGroup) content).findViewWithTag(TAG);
                if (view instanceof Arrow) {
                    ((Arrow) view).setMove(null, null);
                }
            }
        });
    }

    public static void hide(Activity activity) {
        MAIN.post(() -> {
            View content = content(activity);
            if (content instanceof ViewGroup) {
                View stale = ((ViewGroup) content).findViewWithTag(TAG);
                if (stale != null) {
                    ((ViewGroup) content).removeView(stale);
                }
            }
        });
    }

    public static boolean flipped(Activity activity) {
        if (activity == null) {
            return false;
        }
        return flipped(board(activity.getWindow().getDecorView()));
    }

    private static boolean flipped(View board) {
        if (board == null) {
            return false;
        }
        String[] methods = {"getFlipBoard", "isBoardFlipped", "isFlipped"};
        for (String name : methods) {
            try {
                Method method = board.getClass().getMethod(name);
                Object value = method.invoke(board);
                return value instanceof Boolean && (Boolean) value;
            } catch (Throwable throwable) {
            }
        }
        return false;
    }

    private static void draw(Activity activity, String uci, char turn, int attempt) {
        try {
            View board = board(activity.getWindow().getDecorView());
            View root = content(activity);
            if (!(root instanceof ViewGroup) || board == null) {
                if (attempt < 20 && !activity.isFinishing()) {
                    MAIN.postDelayed(() -> draw(activity, uci, turn, attempt + 1), 250L);
                }
                return;
            }
            ViewGroup group = (ViewGroup) root;
            Arrow view = (Arrow) group.findViewWithTag(TAG);
            if (view == null) {
                view = new Arrow(activity);
                view.setTag(TAG);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                group.addView(view, params);
            }
            boolean flip = flipped(board);
            boolean puzzle = activity.getClass().getName().contains("puzzle");
            boolean ours = (turn == 'b') == flip;
            CheesseyInit.d("overlay ours=" + ours + " flip=" + flip + " puzzle=" + puzzle
                    + " board=" + board.getWidth() + "x" + board.getHeight());
            view.setMove(board, ours ? uci : null);
        } catch (Throwable throwable) {
            CheesseyInit.e("overlay failed", throwable);
        }
    }

    private static View content(Activity activity) {
        return activity.findViewById(android.R.id.content);
    }

    private static View board(View root) {
        List<View> found = new ArrayList<>();
        boards(root, found);
        View best = null;
        int area = 0;
        for (View view : found) {
            if (!view.isShown()) {
                continue;
            }
            int size = view.getWidth() * view.getHeight();
            if (size > area) {
                area = size;
                best = view;
            }
        }
        if (best != null) {
            return best;
        }
        return found.isEmpty() ? null : found.get(0);
    }

    private static void boards(View root, List<View> found) {
        if (root == null) {
            return;
        }
        String name = root.getClass().getName();
        if (name.equals(BOARD_VIEW) || name.endsWith(".ChessBoardView")) {
            found.add(root);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int index = 0; index < group.getChildCount(); index++) {
                boards(group.getChildAt(index), found);
            }
        }
    }

    private static final class Arrow extends View {

        private final Paint arrow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shaft = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path head = new Path();
        private boolean logged;
        private View board;
        private String uci;

        private Arrow(Activity activity) {
            super(activity);
            setClickable(false);
            setFocusable(false);
            setWillNotDraw(false);
            arrow.setStyle(Paint.Style.FILL);
            arrow.setColor(ChessySettings.active().arrowColor());
            shaft.setStyle(Paint.Style.STROKE);
            shaft.setStrokeJoin(Paint.Join.MITER);
            shaft.setStrokeCap(Paint.Cap.BUTT);
            shaft.setColor(ChessySettings.active().arrowColor());
        }

        private void setMove(View board, String uci) {
            this.board = board;
            this.uci = uci;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!ChessySettings.active().enabled()) {
                postInvalidateDelayed(250L);
                return;
            }
            if (board == null || uci == null || uci.length() < 4 || !board.isShown()
                    || board.getWidth() <= 0 || board.getHeight() <= 0) {
                postInvalidateDelayed(250L);
                return;
            }
            int[] anchor = new int[2];
            int[] self = new int[2];
            board.getLocationOnScreen(anchor);
            getLocationOnScreen(self);
            float left = anchor[0] - self[0];
            float top = anchor[1] - self[1];
            float size = Math.min(board.getWidth(), board.getHeight());
            if (size <= 0) {
                return;
            }
            if (!logged) {
                logged = true;
                CheesseyInit.i("overlay board=" + board.getWidth() + "x" + board.getHeight()
                        + " self=" + getWidth() + "x" + getHeight()
                        + " pad=" + board.getPaddingLeft() + "," + board.getPaddingTop()
                        + "," + board.getPaddingRight() + "," + board.getPaddingBottom()
                        + " origin=" + left + "," + top + " cell=" + size / 8f);
            }
            float cell = size / 8f;
            boolean flip = flipped(board);
            ChessySettings settings = ChessySettings.active();
            arrow.setColor(settings.arrowColor());
            shaft.setColor(settings.arrowColor());
            int fromColumn = column(uci.charAt(0), flip);
            int fromRow = row(uci.charAt(1), flip);
            int toColumn = column(uci.charAt(2), flip);
            int toRow = row(uci.charAt(3), flip);
            int checkpoint = canvas.save();
            canvas.clipRect(left, top, left + size, top + size);
            drawArrow(canvas, left, top, cell, settings.arrowFactor(), fromColumn, fromRow, toColumn, toRow);
            canvas.restoreToCount(checkpoint);
        }

        private void drawArrow(Canvas canvas, float left, float top, float cell, float factor,
                               int fromColumn, int fromRow, int toColumn, int toRow) {
            float headLength = cell / 2.75f;
            float center = cell / 2.0f;
            float headWidth = (cell / 4.0f) * factor;
            float halfShaft = (cell / 8.0f) * 0.85f * factor;
            float startX = left + fromColumn * cell + center;
            float startY = top + fromRow * cell + center;
            float endX = left + toColumn * cell + center;
            float endY = top + toRow * cell + center;
            float cornerX = 0f;
            float cornerY = 0f;
            boolean bent = knight(fromColumn, fromRow, toColumn, toRow);
            if (bent) {
                int cornerColumn = Math.abs(fromRow - toRow) == 1 ? toColumn : fromColumn;
                int cornerRow = Math.abs(fromRow - toRow) == 1 ? fromRow : toRow;
                cornerX = left + cornerColumn * cell + center;
                cornerY = top + cornerRow * cell + center;
            }
            float lastX = bent ? cornerX : startX;
            float lastY = bent ? cornerY : startY;
            float deltaX = endX - lastX;
            float deltaY = endY - lastY;
            float length = (float) Math.hypot(deltaX, deltaY);
            if (length < headLength) {
                return;
            }
            float baseX = endX - deltaX / length * headLength;
            float baseY = endY - deltaY / length * headLength;
            path.reset();
            path.moveTo(startX, startY);
            if (bent) {
                path.lineTo(cornerX, cornerY);
            }
            path.lineTo(baseX, baseY);
            shaft.setStrokeWidth(halfShaft * 2f);
            canvas.drawPath(path, shaft);
            head.reset();
            head.moveTo(headLength, 0f);
            head.lineTo(0f, -headWidth);
            head.lineTo(0f, headWidth);
            head.close();
            Matrix matrix = new Matrix();
            matrix.postRotate((float) (Math.atan2(deltaY, deltaX) * 180.0 / Math.PI));
            matrix.postTranslate(baseX, baseY);
            head.transform(matrix);
            canvas.drawPath(head, arrow);
        }

        private static boolean knight(int fromColumn, int fromRow, int toColumn, int toRow) {
            int columns = Math.abs(fromColumn - toColumn);
            int rows = Math.abs(fromRow - toRow);
            return (columns == 2 && rows == 1) || (columns == 1 && rows == 2);
        }

        private static int column(char file, boolean flip) {
            int index = file - 'a';
            return flip ? 7 - index : index;
        }

        private static int row(char rank, boolean flip) {
            int index = rank - '1';
            return flip ? index : 7 - index;
        }
    }
}
