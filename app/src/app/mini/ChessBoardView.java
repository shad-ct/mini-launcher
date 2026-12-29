 
package app.mini;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import java.util.Collections;
import java.util.List;

/**
 * Lightweight, theme-aware vector ChessBoard View (zero PNGs, zero bundled fonts).
 * Draws classic Staunton-inspired geometric piece silhouettes so pieces never render
 * as missing Unicode boxes when custom fonts are active.
 */
final class ChessBoardView extends View {
    interface Listener {
        void onMoveResult(int result);
    }

    private final Paint pSq = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pMark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pCoord = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tmp = new Path();
    private final RectF oval = new RectF();

    private ChessPuzzle.Session session;
    private Listener listener;
    private int selSq = -1;
    private List<Integer> legalTargets = Collections.emptyList();
    private boolean locked;

    ChessBoardView(Context c) {
        super(c);
        pFill.setStyle(Paint.Style.FILL);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeJoin(Paint.Join.ROUND);
        pStroke.setStrokeCap(Paint.Cap.ROUND);
        pCoord.setTypeface(Typeface.create(UI.tf, Typeface.BOLD));
        setClickable(true);
    }

    void bind(ChessPuzzle.Session s, Listener l) {
        this.session = s;
        this.listener = l;
        clearSelection();
        invalidate();
    }

    void setLocked(boolean locked) {
        this.locked = locked;
        if (locked) clearSelection();
        invalidate();
    }

    void clearSelection() {
        selSq = -1;
        legalTargets = Collections.emptyList();
    }

    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int h = MeasureSpec.getMode(hs) == MeasureSpec.UNSPECIFIED ? w : MeasureSpec.getSize(hs);
        int sz = Math.max(UI.dp(200), Math.min(w, h));
        setMeasuredDimension(sz, sz);
    }

    @Override protected void onDraw(Canvas c) {
        if (session == null) return;
        int sz = Math.min(getWidth(), getHeight());
        if (sz <= 0) return;
        float sq = sz / 8f;
        float rad = UI.dp(8);

        // Theme-tuned muted mid-tone board so both white and black pieces have crisp contrast.
        int lightSq, darkSq;
        if (!Pal.dark) {
            lightSq = 0xFFEDEFF2;
            darkSq = 0xFF9AA3B0;
        } else if (Pal.bg == 0xFF282A36) { // Dracula
            lightSq = 0xFF6B779B;
            darkSq = 0xFF3E445A;
        } else { // OLED Black
            lightSq = 0xFF7B8494;
            darkSq = 0xFF2E3440;
        }

        // Clip outer rounded border cleanly.
        tmp.reset();
        oval.set(0, 0, sz, sz);
        tmp.addRoundRect(oval, rad, rad, Path.Direction.CW);
        c.save();
        c.clipPath(tmp);

        int whiteCheckSq = ChessPuzzle.inCheck(session.board, true) ? ChessPuzzle.findKing(session.board, true) : -1;
        int blackCheckSq = ChessPuzzle.inCheck(session.board, false) ? ChessPuzzle.findKing(session.board, false) : -1;

        pCoord.setTextSize(sq * 0.22f);

        for (int i = 0; i < 64; i++) {
            int r = i / 8, col = i % 8;
            float x = col * sq, y = r * sq;
            boolean isLight = (r + col) % 2 == 0;
            pSq.setColor(isLight ? lightSq : darkSq);
            c.drawRect(x, y, x + sq + 0.5f, y + sq + 0.5f, pSq);

            // Last move highlight
            if (i == session.lastFrom || i == session.lastTo) {
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(session.solved ? 0x664CAF50 : 0x55F1C40F);
                c.drawRect(x, y, x + sq, y + sq, pMark);
            }

            // Wrong move highlight
            if (i == session.badFrom || i == session.badTo) {
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(0x66FF5252);
                c.drawRect(x, y, x + sq, y + sq, pMark);
            }

            // Hint highlight (from-square)
            if (i == session.hintFrom) {
                pMark.setStyle(Paint.Style.STROKE);
                pMark.setStrokeWidth(Math.max(2f, sq * 0.08f));
                pMark.setColor(0xFFF1C40F);
                c.drawRect(x + sq * 0.05f, y + sq * 0.05f, x + sq * 0.95f, y + sq * 0.95f, pMark);
            }

            // King in check highlight
            if (i == whiteCheckSq || i == blackCheckSq) {
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(0x88E53935);
                c.drawRect(x, y, x + sq, y + sq, pMark);
            }

            // Selected square
            if (i == selSq) {
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(0x6650C878);
                c.drawRect(x, y, x + sq, y + sq, pMark);
            }

            // Faint edge coordinates (rank on left file, file on bottom rank).
            pCoord.setColor(isLight ? 0x881F242D : 0x99E8ECF2);
            if (col == 0) {
                c.drawText(String.valueOf(8 - r), x + sq * 0.10f, y + sq * 0.28f, pCoord);
            }
            if (r == 7) {
                String f = String.valueOf((char) ('a' + col));
                float tw = pCoord.measureText(f);
                c.drawText(f, x + sq - tw - sq * 0.10f, y + sq - sq * 0.09f, pCoord);
            }
        }

        // Legal target indicators (theme/square-aware contrast dot on empty square, ring on capture).
        for (int to : legalTargets) {
            int r = to / 8, col = to % 8;
            boolean isLight = (r + col) % 2 == 0;
            float cx = (col + 0.5f) * sq, cy = (r + 0.5f) * sq;
            int indColor = isLight ? 0x660F141E : 0x66F0F4FA;
            if (session.board[to] == '.') {
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(indColor);
                c.drawCircle(cx, cy, sq * 0.15f, pMark);
            } else {
                pMark.setStyle(Paint.Style.STROKE);
                pMark.setStrokeWidth(sq * 0.085f);
                pMark.setColor(indColor);
                c.drawCircle(cx, cy, sq * 0.42f, pMark);
            }
        }

        // Draw pieces.
        for (int i = 0; i < 64; i++) {
            char ch = session.board[i];
            if (ch == '.') continue;
            int r = i / 8, col = i % 8;
            drawPiece(c, ch, col * sq, r * sq, sq);
        }

        c.restore();

        // Crisp subtle outer hairline border.
        pStroke.setColor(Pal.track);
        pStroke.setStrokeWidth(UI.dp(1));
        c.drawRoundRect(oval, rad, rad, pStroke);
    }

    private void drawPiece(Canvas c, char ch, float x, float y, float sq) {
        boolean white = ChessPuzzle.isWhite(ch);
        char t = Character.toLowerCase(ch);
        pFill.setColor(white ? 0xFFF7F8FB : 0xFF1A1D24);
        pStroke.setColor(white ? 0xFF1A1D24 : 0xFFDCE1EA);
        pStroke.setStrokeWidth(Math.max(1.5f, sq * 0.042f));

        float u = sq / 100f;
        c.save();
        c.translate(x, y);
        c.scale(u, u);

        tmp.reset();
        switch (t) {
            case 'p':
                // Base + tapered stem + collar
                tmp.moveTo(26, 86);
                tmp.lineTo(74, 86);
                tmp.lineTo(70, 74);
                tmp.lineTo(60, 68);
                tmp.lineTo(56, 48);
                tmp.lineTo(64, 43);
                tmp.lineTo(36, 43);
                tmp.lineTo(44, 48);
                tmp.lineTo(40, 68);
                tmp.lineTo(30, 74);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                c.drawCircle(50, 29, 14, pFill);
                c.drawCircle(50, 29, 14, pStroke);
                break;

            case 'r':
                // Classic battlement rook
                tmp.moveTo(22, 86);
                tmp.lineTo(78, 86);
                tmp.lineTo(74, 74);
                tmp.lineTo(66, 68);
                tmp.lineTo(63, 38);
                tmp.lineTo(73, 32);
                tmp.lineTo(73, 18);
                tmp.lineTo(61, 18);
                tmp.lineTo(61, 26);
                tmp.lineTo(55, 26);
                tmp.lineTo(55, 18);
                tmp.lineTo(45, 18);
                tmp.lineTo(45, 26);
                tmp.lineTo(39, 26);
                tmp.lineTo(39, 18);
                tmp.lineTo(27, 18);
                tmp.lineTo(27, 32);
                tmp.lineTo(37, 38);
                tmp.lineTo(34, 68);
                tmp.lineTo(26, 74);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                c.drawLine(34, 69, 66, 69, pStroke);
                c.drawLine(37, 38, 63, 38, pStroke);
                break;

            case 'n':
                // Iconic horse-head silhouette facing right/left
                tmp.moveTo(22, 86);
                tmp.lineTo(78, 86);
                tmp.lineTo(74, 74);
                tmp.lineTo(65, 68);
                tmp.cubicTo(68, 52, 74, 38, 64, 24);
                tmp.lineTo(58, 14);
                tmp.lineTo(49, 22);
                tmp.cubicTo(42, 20, 35, 24, 31, 32);
                tmp.lineTo(22, 46);
                tmp.cubicTo(20, 52, 26, 56, 33, 53);
                tmp.lineTo(42, 48);
                tmp.cubicTo(40, 57, 34, 64, 27, 74);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                // Eye dot
                pMark.setStyle(Paint.Style.FILL);
                pMark.setColor(white ? 0xFF1A1D24 : 0xFFF0F2F7);
                c.drawCircle(36, 36, 3.2f, pMark);
                break;

            case 'b':
                // Bishop mitre + diagonal slit + finial ball
                tmp.moveTo(24, 86);
                tmp.lineTo(76, 86);
                tmp.lineTo(71, 74);
                tmp.lineTo(60, 68);
                tmp.cubicTo(68, 56, 68, 38, 50, 22);
                tmp.cubicTo(32, 38, 32, 56, 40, 68);
                tmp.lineTo(29, 74);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                c.drawCircle(50, 16, 5.5f, pFill);
                c.drawCircle(50, 16, 5.5f, pStroke);
                // Classic diagonal mitre slash
                c.drawLine(45, 42, 57, 50, pStroke);
                c.drawLine(37, 68, 63, 68, pStroke);
                break;

            case 'q':
                // Queen 5-point coronet + pearls
                tmp.moveTo(22, 86);
                tmp.lineTo(78, 86);
                tmp.lineTo(73, 73);
                tmp.lineTo(66, 66);
                tmp.lineTo(79, 32);
                tmp.lineTo(61, 52);
                tmp.lineTo(50, 22);
                tmp.lineTo(39, 52);
                tmp.lineTo(21, 32);
                tmp.lineTo(34, 66);
                tmp.lineTo(27, 73);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                float[][] tips = {{21, 29}, {50, 19}, {79, 29}};
                for (float[] pt : tips) {
                    c.drawCircle(pt[0], pt[1], 5f, pFill);
                    c.drawCircle(pt[0], pt[1], 5f, pStroke);
                }
                c.drawLine(31, 70, 69, 70, pStroke);
                break;

            case 'k':
                // King cross (filled with contrasting stroke so Black's cross stays sharp on light squares)
                tmp.moveTo(46, 9);
                tmp.lineTo(54, 9);
                tmp.lineTo(54, 15);
                tmp.lineTo(61, 15);
                tmp.lineTo(61, 22);
                tmp.lineTo(54, 22);
                tmp.lineTo(54, 30);
                tmp.lineTo(46, 30);
                tmp.lineTo(46, 22);
                tmp.lineTo(39, 22);
                tmp.lineTo(39, 15);
                tmp.lineTo(46, 15);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                // Double crown + flared base
                tmp.reset();
                tmp.moveTo(22, 86);
                tmp.lineTo(78, 86);
                tmp.lineTo(73, 72);
                tmp.lineTo(66, 65);
                tmp.cubicTo(81, 48, 79, 28, 62, 29);
                tmp.cubicTo(56, 29, 52, 34, 50, 38);
                tmp.cubicTo(48, 34, 44, 29, 38, 29);
                tmp.cubicTo(21, 28, 19, 48, 34, 65);
                tmp.lineTo(27, 72);
                tmp.close();
                c.drawPath(tmp, pFill);
                c.drawPath(tmp, pStroke);
                c.drawLine(32, 68, 68, 68, pStroke);
                c.drawLine(50, 38, 50, 64, pStroke);
                break;
            default:
                break;
        }
        c.restore();
    }

    @Override public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() != MotionEvent.ACTION_UP || session == null || locked || session.solved || session.awaitingBlack) {
            return true;
        }
        int sz = Math.min(getWidth(), getHeight());
        if (sz <= 0) return true;
        int col = (int) (ev.getX() / (sz / 8f));
        int row = (int) (ev.getY() / (sz / 8f));
        if (col < 0 || col > 7 || row < 0 || row > 7) return true;
        int sq = row * 8 + col;

        // If a White piece is already selected and user taps a legal target square, execute the move.
        if (selSq >= 0 && legalTargets.contains(sq)) {
            int from = selSq;
            clearSelection();
            UI.tick(this);
            int res = session.tryWhiteMove(from, sq);
            invalidate();
            if (listener != null) listener.onMoveResult(res);
            return true;
        }

        // Selecting / switching to another White piece.
        if (ChessPuzzle.isWhite(session.board[sq])) {
            if (sq == selSq) {
                clearSelection();
            } else {
                selSq = sq;
                legalTargets = ChessPuzzle.legalTargetsFrom(session.board, sq, true);
                UI.tick(this);
            }
            invalidate();
            return true;
        }

        clearSelection();
        invalidate();
        return true;
    }
}
