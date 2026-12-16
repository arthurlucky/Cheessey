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

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import dev.xzyyysh.chessengine.CheesseyInit;
import dev.xzyyysh.chessengine.ChessySettings;

public final class ChessyOverlay {

    private static final String BOARD_VIEW = "com.chess.chessboard.view.ChessBoardView";
    private static final String TAG = "cheessy-overlay";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile ViewGroup host;
    private static volatile WeakReference<Activity> hostOwner;

    private ChessyOverlay() {
    }

    /**
     * Register the GUI's overlay window as the drawing host. When set, arrows are rendered inside
     * the same window as the panel, so streaming mode can hide both from screen capture.
     */
    public static void host(ViewGroup view, Activity owner) {
        host = view;
        hostOwner = owner == null ? null : new WeakReference<>(owner);
    }

    public static void update(Activity activity, List<ChessyArrow> moves, char turn) {
        update(activity, moves, null, turn);
    }

    /**
     * Paint suggestion arrows and the move-review badge for the move that just landed. The badge
     * is independent of the arrow count, so a user can run review icons with zero arrows.
     */
    public static void update(Activity activity, List<ChessyArrow> moves, ChessyReview review,
                              char turn) {
        if (activity == null) {
            return;
        }
        ChessySettings settings = ChessySettings.active();
        boolean visibleReview = review != null && review.visible(settings.reviewFilter());
        if ((moves == null || moves.isEmpty()) && !visibleReview) {
            clear(activity);
            return;
        }
        if (!settings.enabled()) {
            clear(activity);
            return;
        }
        MAIN.post(() -> draw(activity, moves, review, turn, 0));
    }

    /** Repaint existing arrows after a colour-palette change. */
    public static void refresh(Activity activity) {
        if (activity == null) {
            return;
        }
        MAIN.post(() -> {
            View content = content(activity);
            if (content instanceof ViewGroup) {
                View view = ((ViewGroup) content).findViewWithTag(TAG);
                if (view != null) {
                    view.invalidate();
                }
            }
        });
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
                    ((Arrow) view).setMoves(null, null, null);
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

    /**
     * True when the given side is the one the user is playing. When the user has not picked a
     * colour ("Auto"), the board orientation is used, which is correct as long as the target
     * app keeps the user's pieces at the bottom.
     */
    public static boolean ourTurn(Activity activity, char turn) {
        if (activity == null) {
            return turn == 'w';
        }
        return ourTurn(board(activity.getWindow().getDecorView()), turn);
    }

    private static boolean ourTurn(View board, char turn) {
        int player = ChessySettings.active().playerColor();
        if (player == ChessySettings.PLAYER_WHITE) {
            return turn == 'w';
        }
        if (player == ChessySettings.PLAYER_BLACK) {
            return turn == 'b';
        }
        return (turn == 'b') == flipped(board);
    }

    private static boolean flipped(View board) {
        if (board == null) {
            return false;
        }
        String[] methods = {"getFlipBoard", "isBoardFlipped", "isFlipped",
                "getBoardFlip", "isFlippedBoard", "getFlipped"};
        for (String name : methods) {
            try {
                Method method = board.getClass().getMethod(name);
                Boolean value = truth(method.invoke(board));
                if (value != null) {
                    return value;
                }
            } catch (Throwable throwable) {
            }
        }
        return false;
    }

    private static Boolean truth(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof Enum) {
            String name = ((Enum<?>) value).name().toUpperCase(java.util.Locale.US);
            if (name.contains("FLIP") || name.contains("BLACK")) {
                return true;
            }
            if (name.contains("WHITE") || name.contains("NORMAL")) {
                return false;
            }
            return null;
        }
        if (value instanceof CharSequence) {
            String text = value.toString().trim().toUpperCase(java.util.Locale.US);
            if (text.equals("TRUE") || text.equals("1")
                    || text.contains("FLIP") || text.contains("BLACK")) {
                return true;
            }
            if (text.equals("FALSE") || text.equals("0")
                    || text.contains("WHITE") || text.contains("NORMAL")) {
                return false;
            }
        }
        return null;
    }

    private static void draw(Activity activity, List<ChessyArrow> moves, ChessyReview review,
                             char turn, int attempt) {
        try {
            View board = board(activity.getWindow().getDecorView());
            View root = content(activity);
            if (!(root instanceof ViewGroup) || board == null) {
                if (attempt < 20 && !activity.isFinishing()) {
                    MAIN.postDelayed(() -> draw(activity, moves, review, turn, attempt + 1), 250L);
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
                if (group == host) {
                    group.addView(view, 0, params);
                } else {
                    group.addView(view, params);
                }
            }
            boolean flip = flipped(board);
            boolean puzzle = activity.getClass().getName().contains("puzzle");
            boolean ours = ourTurn(board, turn);
            CheesseyInit.d("overlay ours=" + ours + " player=" + ChessySettings.active().playerName()
                    + " flip=" + flip + " puzzle=" + puzzle
                    + " board=" + board.getWidth() + "x" + board.getHeight());
            view.setMoves(board, ours ? moves : null, review);
        } catch (Throwable throwable) {
            CheesseyInit.e("overlay failed", throwable);
        }
    }

    private static View content(Activity activity) {
        ViewGroup registered = host;
        WeakReference<Activity> owner = hostOwner;
        if (registered != null && (owner == null || owner.get() == activity)) {
            // While the overlay window is being attached, wait for it instead of drawing into the
            // activity decor. That avoids a stale duplicate arrow left behind after the switch.
            return registered.isAttachedToWindow() ? registered : null;
        }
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
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelBackground = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelBadge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint reviewTint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint reviewBadge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint reviewBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint reviewText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path head = new Path();
        private boolean logged;
        private View board;
        private List<ChessyArrow> moves;
        private ChessyReview review;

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

        private void setMoves(View board, List<ChessyArrow> moves, ChessyReview review) {
            this.board = board;
            this.moves = moves;
            this.review = review;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!ChessySettings.active().enabled()) {
                postInvalidateDelayed(250L);
                return;
            }
            ChessySettings settings = ChessySettings.active();
            boolean hasReview = review != null && review.visible(settings.reviewFilter());
            if (board == null || ((moves == null || moves.isEmpty()) && !hasReview)
                    || !board.isShown() || board.getWidth() <= 0 || board.getHeight() <= 0) {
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
            int checkpoint = canvas.save();
            canvas.clipRect(left, top, left + size, top + size);
            float factor = settings.arrowFactor();
            int total = moves == null ? 0 : moves.size();
            for (int index = 0; index < total; index++) {
                ChessyArrow suggestion = moves.get(index);
                String move = suggestion == null ? null : suggestion.move;
                if (move == null || move.length() < 4) {
                    continue;
                }
                float scale = total > 1 ? 1f - 0.5f * index / (total - 1) : 1f;
                int color = settings.arrowColorForRank(index);
                arrow.setColor(color);
                shaft.setColor(color);
                drawArrow(canvas, left, top, cell, factor * scale,
                        column(move.charAt(0), flip), row(move.charAt(1), flip),
                        column(move.charAt(2), flip), row(move.charAt(3), flip),
                        suggestion.percent, suggestion.quality, color, index);
            }
            if (hasReview) {
                drawReview(canvas, left, top, cell, flip, review);
            }
            canvas.restoreToCount(checkpoint);
        }

        /**
         * Draw the ChessHv3-style classification icon on the destination square/piece. The badge
         * sits near the bottom-right corner of the square so it reads as attached to the piece
         * without hiding it.
         */
        private void drawReview(Canvas canvas, float left, float top, float cell, boolean flip,
                                ChessyReview mark) {
            if (mark == null || mark.to == null || mark.to.length() < 2) {
                return;
            }
            int color = ChessyReview.color(mark.classification);
            int toColumn = column(mark.to.charAt(0), flip);
            int toRow = row(mark.to.charAt(1), flip);
            float squareLeft = left + toColumn * cell;
            float squareTop = top + toRow * cell;
            reviewTint.setColor((color & 0x00FFFFFF) | 0x33000000);
            float inset = Math.max(1f, cell * 0.035f);
            canvas.drawRoundRect(squareLeft + inset, squareTop + inset,
                    squareLeft + cell - inset, squareTop + cell - inset,
                    cell * 0.14f, cell * 0.14f, reviewTint);

            float centerX = squareLeft + cell * 0.78f;
            float centerY = squareTop + cell * 0.78f;
            float radius = cell * 0.20f;
            reviewBadge.setColor(0x66000000);
            canvas.drawCircle(centerX, centerY + cell * 0.018f, radius + cell * 0.025f,
                    reviewBadge);
            reviewBadge.setColor(color);
            canvas.drawCircle(centerX, centerY, radius, reviewBadge);
            reviewBorder.setStyle(Paint.Style.STROKE);
            reviewBorder.setStrokeWidth(Math.max(1f, cell * 0.022f));
            reviewBorder.setColor(0xCCFFFFFF);
            canvas.drawCircle(centerX, centerY, radius, reviewBorder);

            String icon = ChessyReview.icon(mark.classification);
            reviewText.setColor(contrast(color));
            reviewText.setFakeBoldText(true);
            reviewText.setTextAlign(Paint.Align.CENTER);
            reviewText.setTextSize(radius * (icon.length() > 1 ? 1.05f : 1.30f));
            canvas.drawText(icon, centerX,
                    centerY - (reviewText.ascent() + reviewText.descent()) * 0.5f, reviewText);
        }

        private void drawArrow(Canvas canvas, float left, float top, float cell, float factor,
                               int fromColumn, int fromRow, int toColumn, int toRow,
                               int percent, int quality, int color, int index) {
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
            drawLabel(canvas, startX, startY, baseX, baseY, cell, percent, quality, color, index);
        }

        /**
         * Small game-review badge + winning chance. It is intentionally compact so five arrows
         * still fit on a phone board.
         */
        private void drawLabel(Canvas canvas, float startX, float startY, float endX, float endY,
                               float cell, int percent, int quality, int color, int index) {
            String value = percent + "%";
            String icon = ChessyArrow.icon(quality);
            float text = Math.max(cell * 0.17f, 10f);
            float pad = text * 0.34f;
            float circle = text * 1.14f;
            float gap = text * 0.18f;
            labelPaint.setTextSize(text);
            labelPaint.setFakeBoldText(true);
            iconPaint.setTextSize(text * 0.82f);
            iconPaint.setFakeBoldText(true);
            float valueWidth = labelPaint.measureText(value);
            float width = pad + circle + gap + valueWidth + pad;
            float height = text * 1.55f;
            float dx = endX - startX;
            float dy = endY - startY;
            float length = (float) Math.hypot(dx, dy);
            if (length < 1f) {
                return;
            }
            float midX = (startX + endX) * 0.5f;
            float midY = (startY + endY) * 0.5f;
            float normalX = -dy / length;
            float normalY = dx / length;
            float offset = cell * (0.30f + 0.12f * (index % 2));
            float centerX = midX + normalX * offset;
            float centerY = midY + normalY * offset;
            float left = centerX - width * 0.5f;
            float top = centerY - height * 0.5f;
            float right = left + width;
            float bottom = top + height;
            float radius = height * 0.5f;
            labelBackground.setColor(0xD90B1220);
            canvas.drawRoundRect(left, top, right, bottom, radius, radius, labelBackground);
            float badgeX = left + pad + circle * 0.5f;
            float badgeY = top + height * 0.5f;
            labelBadge.setColor(color);
            canvas.drawCircle(badgeX, badgeY, circle * 0.5f, labelBadge);
            iconPaint.setColor(contrast(color));
            iconPaint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(icon, badgeX, badgeY - (iconPaint.ascent() + iconPaint.descent()) * 0.5f,
                    iconPaint);
            labelPaint.setColor(0xFFF8FAFC);
            labelPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(value, left + pad + circle + gap,
                    badgeY - (labelPaint.ascent() + labelPaint.descent()) * 0.5f, labelPaint);
        }

        private static int contrast(int color) {
            int red = (color >> 16) & 0xff;
            int green = (color >> 8) & 0xff;
            int blue = color & 0xff;
            return (red * 299 + green * 587 + blue * 114) > 160000
                    ? 0xFF111827 : 0xFFFFFFFF;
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
