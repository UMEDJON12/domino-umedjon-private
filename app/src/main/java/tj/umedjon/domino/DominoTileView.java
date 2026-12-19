package tj.umedjon.domino;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * Кастомный виджет костяшки домино с 3 стилями оформления:
 * - STYLE_DARK_YELLOW (0): тёмная костяшка + крупные ярко-жёлтые точки (максимальный контраст);
 * - STYLE_WHITE_YELLOW (1): белая костяшка + яркие жёлтые точки с тёмным контуром (для слабовидящих);
 * - STYLE_CLASSIC (2): классическая светлая костяшка с цветными точками.
 */
public class DominoTileView extends View {
    public static final int STYLE_DARK_YELLOW = 0;
    public static final int STYLE_WHITE_YELLOW = 1;
    public static final int STYLE_CLASSIC = 2;

    private final int valA;
    private final int valB;
    private final boolean horizontal;
    private final boolean playable;
    private final boolean highlighted;
    private final boolean dimmed;
    private final boolean closedBack;
    private final int tileStyle;

    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pipStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    public DominoTileView(
            Context context,
            int valA,
            int valB,
            boolean horizontal,
            boolean playable,
            boolean highlighted,
            boolean dimmed,
            boolean closedBack,
            int tileStyle,
            String contentDesc) {
        super(context);
        this.valA = valA;
        this.valB = valB;
        this.horizontal = horizontal;
        this.playable = playable;
        this.highlighted = highlighted;
        this.dimmed = dimmed;
        this.closedBack = closedBack;
        this.tileStyle = tileStyle;

        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription(contentDesc);

        borderPaint.setStyle(Paint.Style.STROKE);
        pipStrokePaint.setStyle(Paint.Style.STROKE);
        pipStrokePaint.setColor(0xFF4E342E);
        shadowPaint.setColor(0x44000000);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float pad = Math.min(w, h) * 0.06f;
        float corner = Math.min(w, h) * 0.16f;

        rect.set(pad + 2f, pad + 3f, w - pad + 2f, h - pad + 3f);
        canvas.drawRoundRect(rect, corner, corner, shadowPaint);

        if (closedBack) {
            rect.set(pad, pad, w - pad, h - pad);
            cardPaint.setColor(0xFF37474F);
            canvas.drawRoundRect(rect, corner, corner, cardPaint);

            borderPaint.setColor(0xFFFF7043);
            borderPaint.setStrokeWidth(Math.max(3f, Math.min(w, h) * 0.08f));
            canvas.drawRoundRect(rect, corner, corner, borderPaint);

            dividerPaint.setColor(0xFFFFEA00);
            dividerPaint.setStrokeWidth(Math.max(3f, Math.min(w, h) * 0.07f));
            float m = Math.min(w, h) * 0.25f;
            canvas.drawLine(m, m, w - m, h - m, dividerPaint);
            canvas.drawLine(w - m, m, m, h - m, dividerPaint);
            return;
        }

        // Основа костяшки
        rect.set(pad, pad, w - pad, h - pad);
        if (tileStyle == STYLE_DARK_YELLOW) {
            cardPaint.setColor(dimmed ? 0xFF28303A : 0xFF0E1116);
        } else if (tileStyle == STYLE_WHITE_YELLOW) {
            cardPaint.setColor(dimmed ? 0xFFCFD8DC : 0xFFFFFFFF);
        } else {
            cardPaint.setColor(dimmed ? 0xFFB0BEC5 : 0xFFFAF6EE);
        }
        canvas.drawRoundRect(rect, corner, corner, cardPaint);

        // Рамка
        if (highlighted) {
            borderPaint.setColor(0xFFFFEA00);
            borderPaint.setStrokeWidth(Math.max(4f, Math.min(w, h) * 0.09f));
        } else if (playable) {
            borderPaint.setColor(0xFF00E676);
            borderPaint.setStrokeWidth(Math.max(4f, Math.min(w, h) * 0.09f));
        } else if (tileStyle == STYLE_DARK_YELLOW) {
            borderPaint.setColor(dimmed ? 0xFF546E7A : 0xFFFFD600);
            borderPaint.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.045f));
        } else {
            borderPaint.setColor(dimmed ? 0xFF78909C : 0xFF5D4037);
            borderPaint.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.045f));
        }
        canvas.drawRoundRect(rect, corner, corner, borderPaint);

        dividerPaint.setColor(tileStyle == STYLE_DARK_YELLOW ? 0xFFB0BEC5 : 0xFF616161);
        dividerPaint.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.04f));
        if (horizontal) {
            float midX = w / 2f;
            canvas.drawLine(midX, pad * 2.2f, midX, h - pad * 2.2f, dividerPaint);
            drawPips(canvas, valA, pad, pad, midX - pad, h - 2 * pad);
            drawPips(canvas, valB, midX, pad, w - pad - midX, h - 2 * pad);
        } else {
            float midY = h / 2f;
            canvas.drawLine(pad * 2.2f, midY, w - pad * 2.2f, midY, dividerPaint);
            drawPips(canvas, valA, pad, pad, w - 2 * pad, midY - pad);
            drawPips(canvas, valB, pad, midY, w - 2 * pad, h - pad - midY);
        }
    }

    private void drawPips(Canvas canvas, int value, float left, float top, float boxW, float boxH) {
        if (value <= 0) return;

        pipPaint.setColor(getPipColor(value));
        boolean bigPips = (tileStyle == STYLE_DARK_YELLOW || tileStyle == STYLE_WHITE_YELLOW);
        float r = Math.min(boxW, boxH) * (bigPips ? 0.132f : 0.115f);
        pipStrokePaint.setStrokeWidth(Math.max(1.5f, r * 0.25f));

        float x1 = left + boxW * 0.26f;
        float x2 = left + boxW * 0.50f;
        float x3 = left + boxW * 0.74f;

        float y1 = top + boxH * 0.26f;
        float y2 = top + boxH * 0.50f;
        float y3 = top + boxH * 0.74f;

        switch (value) {
            case 1:
                drawOnePip(canvas, x2, y2, r * 1.15f);
                break;
            case 2:
                drawOnePip(canvas, x1, y1, r);
                drawOnePip(canvas, x3, y3, r);
                break;
            case 3:
                drawOnePip(canvas, x1, y1, r);
                drawOnePip(canvas, x2, y2, r);
                drawOnePip(canvas, x3, y3, r);
                break;
            case 4:
                drawOnePip(canvas, x1, y1, r);
                drawOnePip(canvas, x3, y1, r);
                drawOnePip(canvas, x1, y3, r);
                drawOnePip(canvas, x3, y3, r);
                break;
            case 5:
                drawOnePip(canvas, x1, y1, r);
                drawOnePip(canvas, x3, y1, r);
                drawOnePip(canvas, x2, y2, r);
                drawOnePip(canvas, x1, y3, r);
                drawOnePip(canvas, x3, y3, r);
                break;
            case 6:
                drawOnePip(canvas, x1, y1, r);
                drawOnePip(canvas, x3, y1, r);
                drawOnePip(canvas, x1, y2, r);
                drawOnePip(canvas, x3, y2, r);
                drawOnePip(canvas, x1, y3, r);
                drawOnePip(canvas, x3, y3, r);
                break;
        }
    }

    private void drawOnePip(Canvas canvas, float cx, float cy, float r) {
        canvas.drawCircle(cx, cy, r, pipPaint);
        if (tileStyle == STYLE_WHITE_YELLOW) {
            // Тёмный контур делает жёлтые точки отлично видимыми на белой костяшке
            canvas.drawCircle(cx, cy, r, pipStrokePaint);
        }
    }

    private int getPipColor(int value) {
        if (tileStyle == STYLE_DARK_YELLOW) {
            return dimmed ? 0xFFA89F58 : 0xFFFFEA00;
        }
        if (tileStyle == STYLE_WHITE_YELLOW) {
            return dimmed ? 0xFFC5B358 : 0xFFFFD600;
        }
        if (dimmed) return 0xFF455A64;
        switch (value) {
            case 1: return 0xFFD32F2F;
            case 2: return 0xFF1565C0;
            case 3: return 0xFF2E7D32;
            case 4: return 0xFF6A1B9A;
            case 5: return 0xFFE65100;
            default: return 0xFF1A1A1A;
        }
    }
}
