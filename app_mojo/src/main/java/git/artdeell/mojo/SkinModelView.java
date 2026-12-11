package git.artdeell.mojo;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LightingColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.preference.PreferenceManager;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

/**
 * 3D-модель игрока из скина (картинка 64x64). Рисуется обычным холстом, без OpenGL:
 * каждая грань кубика это кусочек скина, который растягивается на нужный четырёхугольник.
 * Крутится пальцем. Если её не трогать 2 секунды, плавно возвращается в исходное положение.
 * Раз в несколько секунд сама играет случайную анимацию: жест или танец.
 */
public class SkinModelView extends View {
    // Грани кубика
    private static final int FRONT = 0, BACK = 1, RIGHT = 2, LEFT = 3, TOP = 4, BOTTOM = 5;

    /** Углы грани (левый верхний, правый верхний, левый нижний) как видно снаружи. 0 = минимум, 1 = максимум по оси */
    private static final int[][][] CORNERS = {
            /* FRONT  */ {{0, 1, 1}, {1, 1, 1}, {0, 0, 1}},
            /* BACK   */ {{1, 1, 0}, {0, 1, 0}, {1, 0, 0}},
            /* RIGHT  */ {{0, 1, 0}, {0, 1, 1}, {0, 0, 0}},
            /* LEFT   */ {{1, 1, 1}, {1, 1, 0}, {1, 0, 1}},
            /* TOP    */ {{0, 1, 0}, {1, 1, 0}, {0, 1, 1}},
            /* BOTTOM */ {{0, 0, 1}, {1, 0, 1}, {0, 0, 0}},
    };
    private static final float[][] NORMALS = {
            {0, 0, 1}, {0, 0, -1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}
    };

    private static final float PITCH = (float) Math.toRadians(8);
    /** Исходное положение: слегка повёрнута, виден левый бок. Сюда модель возвращается после вращения. */
    private static final float START_YAW = (float) Math.toRadians(-28);
    /** Сколько ждём после того, как отпустили палец, прежде чем вернуть модель */
    private static final long RETURN_DELAY_MS = 2000;
    /** За сколько модель плавно возвращается назад */
    private static final long RETURN_DURATION_MS = 500;

    /** Ключ настройки «Персонаж танцует» (вкладка «Вид»). По умолчанию включено. */
    public static final String PREF_DANCES = "characterDances";

    // Номера частей тела (в том же порядке, как они создаются в buildParts)
    private static final int HEAD = 0, BODY = 1, R_ARM = 2, L_ARM = 3, R_LEG = 4, L_LEG = 5;
    private static final float BODY_PIVOT_Y = 18f;

    // Анимации
    private static final int ANIM_SIX_SEVEN = 0, ANIM_WAVE = 1, ANIM_DAB = 2, ANIM_FLOSS = 3, ANIM_SPIN_JUMP = 4;
    /** Сколько секунд длится каждая анимация (в том же порядке, как номера выше) */
    private static final float[] ANIM_DURATIONS = {3.0f, 2.8f, 2.2f, 3.2f, 1.7f};
    /** Пауза между анимациями: столько модель стоит спокойно */
    private static final long ANIM_INTERVAL_MS = 5000;
    /** Какие анимации играть. Чтобы выключить какую-то, просто убери её из списка. */
    private static final int[] ANIM_ENABLED = {ANIM_SIX_SEVEN, ANIM_WAVE, ANIM_DAB, ANIM_FLOSS, ANIM_SPIN_JUMP};
    private static final int SHADE_STEPS = 16;
    // Направление света (уже нормализованное): сверху-слева-спереди
    private static final float LIGHT_X = -0.30f, LIGHT_Y = 0.55f, LIGHT_Z = 0.78f;

    /** Одна часть тела: внутренний слой и слой одежды поверх него */
    private static final class Part {
        float x0, y0, z0, x1, y1, z1;       // габариты кубика
        float inflate;                      // насколько слой одежды больше кубика
        float pivotX, pivotY, pivotZ;       // вокруг чего качается (плечо, бедро)
        int swingSign;                      // 0 = не качается
        int index;                          // номер части: HEAD, BODY, R_ARM ...
        boolean followsBody;                // двигается вместе с корпусом (голова и руки)
        Bitmap[] inner = new Bitmap[6];
        Bitmap[] outer = new Bitmap[6];
    }

    private Part[] mParts;
    private float mYaw = START_YAW;
    private float mLastTouchX;
    private boolean mDragging;
    private ValueAnimator mReturnAnimator;

    // Поза из анимации: поворот каждой части вокруг сустава {вперёд-назад, вбок-вращение, наклон}, подъём вверх, поворот всего тела
    private final float[][] mPartRot = new float[6][3];
    private float mOffsetY;
    private float mAnimYaw;
    /** Масштаб камеры: 1 = обычный. Во время прыжка уменьшается, чтобы голова не уходила за край */
    private float mZoom = 1f;
    private int mCurrentAnim = -1;
    private int mLastAnim = -1;
    private long mAnimStartMs;
    private final Random mRandom = new Random();
    private final Runnable mNextAnimRunnable = new Runnable() {
        @Override
        public void run() {
            startNextAnimation();
        }
    };
    private final Runnable mFrameRunnable = new Runnable() {
        @Override
        public void run() {
            stepAnimation();
        }
    };
    private final Runnable mReturnRunnable = new Runnable() {
        @Override
        public void run() {
            startReturn();
        }
    };

    private final Paint mPaint = new Paint();
    private final Matrix mMatrix = new Matrix();
    private final LightingColorFilter[] mShadeFilters = new LightingColorFilter[SHADE_STEPS + 1];
    private final float[] mSrc = new float[6];
    private final float[] mDst = new float[6];
    private final float[] mTmp = new float[3];

    public SkinModelView(Context context) {
        this(context, null);
    }

    public SkinModelView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mPaint.setAntiAlias(false);
        mPaint.setFilterBitmap(false); // пиксели остаются квадратными
        for (int i = 0; i <= SHADE_STEPS; i++) {
            int c = Math.round(255f * i / SHADE_STEPS);
            mShadeFilters[i] = new LightingColorFilter(Color.rgb(c, c, c), 0);
        }
        setSkin(null);
    }

    // ------------------------------------------------------------------ скин

    /**
     * Задаёт скин. Принимает обычные скины 64x64, старые 64x32 и HD (128x128 и т.д.).
     * null или неподходящая картинка: показываем запасной скин.
     */
    public void setSkin(Bitmap raw) {
        Bitmap source = raw;
        if (source == null || source.getWidth() < 64 || source.getWidth() % 64 != 0
                || (source.getHeight() != source.getWidth() && source.getHeight() * 2 != source.getWidth())) {
            source = createDefaultSkin();
        }
        final int s = source.getWidth() / 64;
        Bitmap skin = normalize(source, s);
        boolean slim = source.getHeight() == source.getWidth() && detectSlim(skin, s);
        mParts = buildParts(skin, s, slim);
        invalidate();
    }

    /** Приводит скин к формату 64x64: старые скины 64x32 достраиваются зеркальной левой рукой и ногой */
    private static Bitmap normalize(Bitmap src, int s) {
        Bitmap out = Bitmap.createBitmap(64 * s, 64 * s, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint();
        paint.setFilterBitmap(false);
        canvas.drawBitmap(src, 0, 0, paint);
        if (src.getHeight() * 2 == src.getWidth()) {
            mirrorBox(canvas, src, paint, s, 0, 16, 16, 48, 4, 12, 4);  // левая нога
            mirrorBox(canvas, src, paint, s, 40, 16, 32, 48, 4, 12, 4); // левая рука
        }
        return out;
    }

    /** Копирует кубик из (su, sv) в (du, dv) зеркально: правая сторона становится левой и наоборот */
    private static void mirrorBox(Canvas c, Bitmap src, Paint p, int s, int su, int sv, int du, int dv,
                                  int w, int h, int d) {
        int[][] srcRects = faceRects(su, sv, w, h, d);
        int[][] dstRects = faceRects(du, dv, w, h, d);
        int[] map = {FRONT, BACK, LEFT, RIGHT, TOP, BOTTOM}; // что откуда берём (право и лево меняются местами)
        for (int face = 0; face < 6; face++) {
            int[] from = srcRects[map[face]];
            int[] to = dstRects[face];
            Rect srcRect = new Rect(from[0] * s, from[1] * s, (from[0] + from[2]) * s, (from[1] + from[3]) * s);
            c.save();
            c.translate((to[0] + to[2]) * s, to[1] * s);
            c.scale(-1, 1);
            c.drawBitmap(src, srcRect, new Rect(0, 0, to[2] * s, to[3] * s), p);
            c.restore();
        }
    }

    /** Тонкие руки (3 пикселя) определяем по картинке: у них пустые полоски там, где у обычных рук есть пиксели */
    private static boolean detectSlim(Bitmap skin, int s) {
        return isEmpty(skin, s, 50, 16, 2, 4) && isEmpty(skin, s, 54, 20, 2, 12)
                && isEmpty(skin, s, 42, 48, 2, 4) && isEmpty(skin, s, 46, 52, 2, 12);
    }

    private static boolean isEmpty(Bitmap bmp, int s, int x, int y, int w, int h) {
        for (int py = y * s; py < (y + h) * s; py++) {
            for (int px = x * s; px < (x + w) * s; px++) {
                if (Color.alpha(bmp.getPixel(px, py)) != 0) return false;
            }
        }
        return true;
    }

    /** Прямоугольники граней кубика в скине: {x, y, ширина, высота} в порядке FRONT, BACK, RIGHT, LEFT, TOP, BOTTOM */
    private static int[][] faceRects(int u, int v, int w, int h, int d) {
        return new int[][]{
                {u + d, v + d, w, h},
                {u + 2 * d + w, v + d, w, h},
                {u, v + d, d, h},
                {u + d + w, v + d, d, h},
                {u + d, v, w, d},
                {u + d + w, v, w, d},
        };
    }

    private static Part makePart(Bitmap skin, int s, float[] box, float inflate, int u, int v, int ou, int ov,
                                 int w, int h, int d, float px, float py, float pz, int swing) {
        Part part = new Part();
        part.x0 = box[0];
        part.y0 = box[1];
        part.z0 = box[2];
        part.x1 = box[3];
        part.y1 = box[4];
        part.z1 = box[5];
        part.inflate = inflate;
        part.pivotX = px;
        part.pivotY = py;
        part.pivotZ = pz;
        part.swingSign = swing;
        int[][] innerRects = faceRects(u, v, w, h, d);
        int[][] outerRects = faceRects(ou, ov, w, h, d);
        for (int f = 0; f < 6; f++) {
            part.inner[f] = cut(skin, s, innerRects[f], false);
            part.outer[f] = cut(skin, s, outerRects[f], true);
        }
        return part;
    }

    /** Вырезает грань из скина. Для слоя одежды полностью прозрачные грани пропускаем (null) */
    private static Bitmap cut(Bitmap skin, int s, int[] r, boolean skipIfEmpty) {
        if (skipIfEmpty && isEmpty(skin, s, r[0], r[1], r[2], r[3])) return null;
        return Bitmap.createBitmap(skin, r[0] * s, r[1] * s, r[2] * s, r[3] * s);
    }

    private static Part[] buildParts(Bitmap skin, int s, boolean slim) {
        int aw = slim ? 3 : 4;
        Part[] parts = new Part[]{
                // голова
                makePart(skin, s, new float[]{-4, 24, -4, 4, 32, 4}, 0.5f, 0, 0, 32, 0, 8, 8, 8, 0, 24, 0, 0),
                // тело
                makePart(skin, s, new float[]{-4, 12, -2, 4, 24, 2}, 0.25f, 16, 16, 16, 32, 8, 12, 4, 0, 18, 0, 0),
                // правая рука (слева на экране, если смотреть спереди)
                makePart(skin, s, new float[]{-4 - aw, 12, -2, -4, 24, 2}, 0.25f, 40, 16, 40, 32, aw, 12, 4,
                        -4 - aw / 2f, 22, 0, 1),
                // левая рука
                makePart(skin, s, new float[]{4, 12, -2, 4 + aw, 24, 2}, 0.25f, 32, 48, 48, 48, aw, 12, 4,
                        4 + aw / 2f, 22, 0, -1),
                // правая нога
                makePart(skin, s, new float[]{-4, 0, -2, 0, 12, 2}, 0.25f, 0, 16, 0, 32, 4, 12, 4, -2, 12, 0, -1),
                // левая нога
                makePart(skin, s, new float[]{0, 0, -2, 4, 12, 2}, 0.25f, 16, 48, 0, 48, 4, 12, 4, 2, 12, 0, 1),
        };
        for (int i = 0; i < parts.length; i++) {
            parts[i].index = i;
            parts[i].followsBody = (i == HEAD || i == R_ARM || i == L_ARM);
        }
        return parts;
    }

    // ------------------------------------------------------------------ запасной скин

    /** Простой запасной скин: показываем, пока своего скина нет (например, у оффлайн-ника) */
    private static Bitmap createDefaultSkin() {
        final int skin = 0xFFC69C6D, hair = 0xFF4A3220, shirt = 0xFF2FA7A7, pants = 0xFF3D3D9A;
        final int shoe = 0xFF55555F, white = 0xFFFFFFFF, pupil = 0xFF3B3B9B, mouth = 0xFF8A4B38;
        Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint();
        p.setAntiAlias(false);
        fillBox(c, p, 0, 0, 8, 8, 8, skin);
        rect(c, p, 8, 0, 8, 8, hair);
        rect(c, p, 24, 8, 8, 8, hair);
        rect(c, p, 0, 8, 8, 3, hair);
        rect(c, p, 16, 8, 8, 3, hair);
        rect(c, p, 8, 8, 8, 2, hair);
        rect(c, p, 9, 12, 2, 1, white);
        rect(c, p, 13, 12, 2, 1, white);
        rect(c, p, 10, 12, 1, 1, pupil);
        rect(c, p, 13, 12, 1, 1, pupil);
        rect(c, p, 11, 14, 2, 1, mouth);
        fillBox(c, p, 16, 16, 8, 12, 4, shirt);
        int[][] arms = {{40, 16}, {32, 48}};
        for (int[] a : arms) {
            fillBox(c, p, a[0], a[1], 4, 12, 4, skin);
            rect(c, p, a[0] + 4, a[1], 4, 4, shirt);
            rect(c, p, a[0], a[1] + 4, 16, 4, shirt);
        }
        int[][] legs = {{0, 16}, {16, 48}};
        for (int[] l : legs) {
            fillBox(c, p, l[0], l[1], 4, 12, 4, pants);
            rect(c, p, l[0], l[1] + 14, 16, 2, shoe);
        }
        return bmp;
    }

    private static void rect(Canvas c, Paint p, int x, int y, int w, int h, int color) {
        p.setColor(color);
        c.drawRect(x, y, x + w, y + h, p);
    }

    private static void fillBox(Canvas c, Paint p, int u, int v, int w, int h, int d, int color) {
        rect(c, p, u + d, v, w, d, color);          // верх
        rect(c, p, u + d + w, v, w, d, color);      // низ
        rect(c, p, u, v + d, 2 * d + 2 * w, h, color); // бока
    }

    // ------------------------------------------------------------------ управление

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancelReturn();
                removeCallbacks(mNextAnimRunnable);
                stopAnimation();
                mDragging = true;
                mLastTouchX = event.getX();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (mDragging) {
                    float dx = event.getX() - mLastTouchX;
                    mLastTouchX = event.getX();
                    mYaw += (float) Math.toRadians(dx * 0.6f);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mDragging = false;
                scheduleReturn();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    // ------------------------------------------------------------------ возврат в исходное положение

    /** Останавливает ожидание и возврат (например, когда модель снова взяли пальцем) */
    private void cancelReturn() {
        removeCallbacks(mReturnRunnable);
        ValueAnimator running = mReturnAnimator;
        mReturnAnimator = null;
        if (running != null) running.cancel();
    }

    /** Запускает отсчёт: через 2 секунды после того, как отпустили палец, модель вернётся */
    private void scheduleReturn() {
        removeCallbacks(mReturnRunnable);
        postDelayed(mReturnRunnable, RETURN_DELAY_MS);
    }

    /** Плавно поворачивает модель в исходное положение по короткому пути */
    private void startReturn() {
        final float twoPi = (float) (Math.PI * 2);
        float diff = START_YAW - mYaw;
        diff -= twoPi * Math.round(diff / twoPi); // короткий путь: не больше пол-оборота
        if (Math.abs(diff) < 0.001f) {
            mYaw = START_YAW;
            invalidate();
            scheduleNextAnim();
            return;
        }
        final float from = mYaw;
        final float delta = diff;
        mReturnAnimator = ValueAnimator.ofFloat(0f, 1f);
        mReturnAnimator.setDuration(RETURN_DURATION_MS);
        mReturnAnimator.setInterpolator(new DecelerateInterpolator());
        mReturnAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                mYaw = from + delta * (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        final ValueAnimator animator = mReturnAnimator;
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                // Модель вернулась на место: можно снова играть анимации
                if (animator == mReturnAnimator) {
                    mReturnAnimator = null;
                    scheduleNextAnim();
                }
            }
        });
        animator.start();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        scheduleNextAnim();
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelReturn();
        removeCallbacks(mNextAnimRunnable);
        stopAnimation();
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------ анимации

    /** Запускает отсчёт до следующей анимации */
    private void scheduleNextAnim() {
        removeCallbacks(mNextAnimRunnable);
        if (ANIM_ENABLED.length == 0) return;
        postDelayed(mNextAnimRunnable, ANIM_INTERVAL_MS);
    }

    /** Стоит ли модель в исходном положении (после вращения пальцем она туда возвращается) */
    private boolean isAtStart() {
        final float twoPi = (float) (Math.PI * 2);
        float diff = START_YAW - mYaw;
        diff -= twoPi * Math.round(diff / twoPi);
        return Math.abs(diff) < 0.03f;
    }

    private void startNextAnimation() {
        if (!isAttachedToWindow() || mParts == null || ANIM_ENABLED.length == 0) return;
        // Выключено в настройках: просто проверим снова чуть позже
        if (!PreferenceManager.getDefaultSharedPreferences(getContext()).getBoolean(PREF_DANCES, true)) {
            scheduleNextAnim();
            return;
        }
        // Пока модель трогают или она возвращается на место, не мешаем: попробуем чуть позже
        if (mDragging || mReturnAnimator != null || !isAtStart()) {
            postDelayed(mNextAnimRunnable, 500);
            return;
        }
        int pick;
        if (ANIM_ENABLED.length == 1) {
            pick = ANIM_ENABLED[0];
        } else {
            do {
                pick = ANIM_ENABLED[mRandom.nextInt(ANIM_ENABLED.length)];
            } while (pick == mLastAnim); // две одинаковые подряд не играем
        }
        mCurrentAnim = pick;
        mLastAnim = pick;
        mAnimStartMs = SystemClock.uptimeMillis();
        stepAnimation();
    }

    /** Один кадр анимации */
    private void stepAnimation() {
        if (mCurrentAnim < 0) return;
        float t = (SystemClock.uptimeMillis() - mAnimStartMs) / 1000f;
        float duration = ANIM_DURATIONS[mCurrentAnim];
        if (t >= duration) {
            stopAnimation();
            scheduleNextAnim();
            return;
        }
        computePose(mCurrentAnim, t, duration);
        invalidate();
        postOnAnimation(mFrameRunnable);
    }

    /** Останавливает анимацию и ставит модель в обычную позу */
    private void stopAnimation() {
        removeCallbacks(mFrameRunnable);
        mCurrentAnim = -1;
        resetPose();
        invalidate();
    }

    private void resetPose() {
        for (float[] r : mPartRot) {
            r[0] = 0f;
            r[1] = 0f;
            r[2] = 0f;
        }
        mOffsetY = 0f;
        mAnimYaw = 0f;
        mZoom = 1f;
    }

    private static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }

    private static float deg(float degrees) {
        return (float) Math.toRadians(degrees);
    }

    /**
     * Считает позу в момент t (секунды). Все углы в градусах, потом переводятся в радианы.
     * Поворот части: [0] вперёд-назад (минус = вперёд), [1] вокруг вертикали, [2] вбок
     * (у правой руки минус = в сторону, у левой плюс = в сторону).
     */
    private void computePose(int anim, float t, float duration) {
        resetPose();
        // Плавно входим в позу и плавно из неё выходим
        final float e = smooth(t / 0.25f) * smooth((duration - t) / 0.25f);
        final float twoPi = (float) (Math.PI * 2);
        switch (anim) {
            case ANIM_SIX_SEVEN: {
                // Обе руки вперёд, по очереди вверх-вниз: "шесть-семь"
                float w = twoPi * 2.0f;
                float s = (float) Math.sin(w * t);
                mPartRot[L_ARM][0] = -(deg(78) + deg(24) * s) * e;
                mPartRot[R_ARM][0] = -(deg(78) - deg(24) * s) * e;
                mPartRot[HEAD][0] = deg(5) * (float) Math.sin(2 * w * t) * e;
                mOffsetY = -0.25f * (1f - (float) Math.cos(2 * w * t)) / 2f * e;
                break;
            }
            case ANIM_WAVE: {
                // Приветствие: правая рука вверх, машет
                float sw = (float) Math.sin(twoPi * 3f * t);
                mPartRot[R_ARM][2] = -(deg(148) + deg(14) * sw) * e;
                mPartRot[HEAD][2] = deg(6) * e;
                break;
            }
            case ANIM_DAB: {
                // Дэб: голова вниз и в сторону, одна рука к лицу, другая вверх по диагонали
                mPartRot[R_ARM][0] = -deg(118) * e;
                mPartRot[R_ARM][1] = deg(52) * e;
                mPartRot[L_ARM][2] = deg(138) * e;
                mPartRot[L_ARM][0] = -deg(8) * e;
                mPartRot[HEAD][0] = deg(38) * e;
                mPartRot[HEAD][1] = -deg(28) * e;
                break;
            }
            case ANIM_FLOSS: {
                // Флосс: руки качаются в одну сторону, бёдра в другую
                float w = twoPi * 2.2f;
                float s = (float) Math.sin(w * t);
                mPartRot[R_ARM][0] = -deg(55) * e;
                mPartRot[L_ARM][0] = -deg(55) * e;
                mPartRot[R_ARM][1] = deg(60) * s * e;
                mPartRot[L_ARM][1] = deg(60) * s * e;
                mPartRot[BODY][1] = -deg(20) * s * e;
                mPartRot[R_LEG][1] = -deg(20) * s * e;
                mPartRot[L_LEG][1] = -deg(20) * s * e;
                mPartRot[HEAD][1] = deg(20) * s * e; // голова остаётся смотреть вперёд
                mOffsetY = -0.3f * (1f - (float) Math.cos(2 * w * t)) / 2f * e;
                break;
            }
            case ANIM_SPIN_JUMP: {
                // Прыжок с оборотом и поднятыми руками
                float u = t / duration;
                float jump = (float) Math.sin(Math.PI * u);
                mOffsetY = 4.5f * jump;
                mZoom = 1f - 0.14f * jump; // камера чуть отъезжает, пока персонаж в воздухе
                mAnimYaw = twoPi * smooth(u);
                mPartRot[R_ARM][2] = -deg(155) * jump;
                mPartRot[L_ARM][2] = deg(155) * jump;
                mPartRot[R_LEG][0] = -deg(25) * jump;
                mPartRot[L_LEG][0] = -deg(25) * jump;
                break;
            }
            default:
                break;
        }
    }

    // ------------------------------------------------------------------ рисование

    /** Поворачивает точку (или направление) вокруг точки (px, py, pz): сначала вбок, потом вперёд-назад, потом вокруг вертикали */
    private static void rotateAround(float[] p, float px, float py, float pz, float rx, float ry, float rz) {
        if (rx == 0f && ry == 0f && rz == 0f) return;
        float x = p[0] - px, y = p[1] - py, z = p[2] - pz;
        if (rz != 0f) {
            float c = (float) Math.cos(rz), sn = (float) Math.sin(rz);
            float nx = x * c - y * sn;
            float ny = x * sn + y * c;
            x = nx;
            y = ny;
        }
        if (rx != 0f) {
            float c = (float) Math.cos(rx), sn = (float) Math.sin(rx);
            float ny = y * c - z * sn;
            float nz = y * sn + z * c;
            y = ny;
            z = nz;
        }
        if (ry != 0f) {
            float c = (float) Math.cos(ry), sn = (float) Math.sin(ry);
            float nx = x * c + z * sn;
            float nz = -x * sn + z * c;
            x = nx;
            z = nz;
        }
        p[0] = x + px;
        p[1] = y + py;
        p[2] = z + pz;
    }

    /** Ставит точку на место: поза части тела, поза корпуса, подъём, потом поворот персонажа и наклон камеры */
    private void transform(float[] p, Part part, boolean usePivot, float cosYaw, float sinYaw,
                           float cosPitch, float sinPitch) {
        float[] rot = mPartRot[part.index];
        rotateAround(p, usePivot ? part.pivotX : 0f, usePivot ? part.pivotY : 0f, usePivot ? part.pivotZ : 0f,
                rot[0], rot[1], rot[2]);
        if (part.followsBody) {
            float[] body = mPartRot[BODY];
            rotateAround(p, 0f, usePivot ? BODY_PIVOT_Y : 0f, 0f, body[0], body[1], body[2]);
        }
        if (usePivot) p[1] += mOffsetY;
        float x = p[0], y = p[1], z = p[2];
        float x2 = x * cosYaw + z * sinYaw;
        float z2 = -x * sinYaw + z * cosYaw;
        float y3 = y * cosPitch - z2 * sinPitch;
        float z3 = y * sinPitch + z2 * cosPitch;
        p[0] = x2;
        p[1] = y3;
        p[2] = z3;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        final Part[] parts = mParts;
        final int width = getWidth(), height = getHeight();
        if (parts == null || width == 0 || height == 0) return;

        final float yaw = mYaw + mAnimYaw;
        final float cosYaw = (float) Math.cos(yaw), sinYaw = (float) Math.sin(yaw);
        final float cosPitch = (float) Math.cos(PITCH), sinPitch = (float) Math.sin(PITCH);
        final float baseScale = Math.min(height * 0.98f / 33f, width * 0.98f / 18f);
        final float scale = baseScale * mZoom;
        final float cx = width / 2f;
        // Когда камера отъезжает, ноги остаются на месте, а не уезжают к центру
        final float cy = height / 2f + 16f * baseScale * (1f - mZoom);

        // Сортируем части от дальних к ближним, чтобы ближние рисовались поверх
        final float[] depth = new float[parts.length];
        Integer[] order = new Integer[parts.length];
        for (int i = 0; i < parts.length; i++) {
            Part part = parts[i];
            mTmp[0] = (part.x0 + part.x1) / 2f;
            mTmp[1] = (part.y0 + part.y1) / 2f;
            mTmp[2] = (part.z0 + part.z1) / 2f;
            transform(mTmp, part, true, cosYaw, sinYaw, cosPitch, sinPitch);
            depth[i] = mTmp[2];
            order[i] = i;
        }
        Arrays.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Float.compare(depth[a], depth[b]);
            }
        });

        for (int idx : order) {
            Part part = parts[idx];
            drawLayer(canvas, part, part.inner, 0f, cosYaw, sinYaw, cosPitch, sinPitch, scale, cx, cy);
            drawLayer(canvas, part, part.outer, part.inflate, cosYaw, sinYaw, cosPitch, sinPitch, scale, cx, cy);
        }
    }

    private void drawLayer(Canvas canvas, Part part, Bitmap[] faces, float inflate,
                           float cosYaw, float sinYaw, float cosPitch, float sinPitch,
                           float scale, float cx, float cy) {
        final float bx0 = part.x0 - inflate, by0 = part.y0 - inflate, bz0 = part.z0 - inflate;
        final float bx1 = part.x1 + inflate, by1 = part.y1 + inflate, bz1 = part.z1 + inflate;

        for (int f = 0; f < 6; f++) {
            Bitmap bmp = faces[f];
            if (bmp == null) continue;

            // Куда смотрит грань: рисуем только те, что повёрнуты к нам
            mTmp[0] = NORMALS[f][0];
            mTmp[1] = NORMALS[f][1];
            mTmp[2] = NORMALS[f][2];
            transform(mTmp, part, false, cosYaw, sinYaw, cosPitch, sinPitch);
            if (mTmp[2] <= 0.001f) continue;
            float light = LIGHT_X * mTmp[0] + LIGHT_Y * mTmp[1] + LIGHT_Z * mTmp[2];
            float brightness = 0.55f + 0.45f * Math.max(0f, light);

            // Три угла грани на экране: левый верхний, правый верхний, левый нижний
            for (int k = 0; k < 3; k++) {
                int[] sel = CORNERS[f][k];
                mTmp[0] = sel[0] == 0 ? bx0 : bx1;
                mTmp[1] = sel[1] == 0 ? by0 : by1;
                mTmp[2] = sel[2] == 0 ? bz0 : bz1;
                transform(mTmp, part, true, cosYaw, sinYaw, cosPitch, sinPitch);
                mDst[k * 2] = cx + mTmp[0] * scale;
                mDst[k * 2 + 1] = cy - (mTmp[1] - 16f) * scale;
            }

            // Чуть раздвигаем грань наружу, чтобы между соседними гранями не было тонких щелей
            float midX = (mDst[2] + mDst[4]) / 2f, midY = (mDst[3] + mDst[5]) / 2f;
            for (int k = 0; k < 3; k++) {
                float dx = mDst[k * 2] - midX, dy = mDst[k * 2 + 1] - midY;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len > 0.001f) {
                    mDst[k * 2] += dx / len * 0.4f;
                    mDst[k * 2 + 1] += dy / len * 0.4f;
                }
            }

            int bw = bmp.getWidth(), bh = bmp.getHeight();
            mSrc[0] = 0;
            mSrc[1] = 0;
            mSrc[2] = bw;
            mSrc[3] = 0;
            mSrc[4] = 0;
            mSrc[5] = bh;
            if (!mMatrix.setPolyToPoly(mSrc, 0, mDst, 0, 3)) continue;

            int step = Math.min(SHADE_STEPS, Math.max(0, Math.round(brightness * SHADE_STEPS)));
            mPaint.setColorFilter(mShadeFilters[step]);
            canvas.drawBitmap(bmp, mMatrix, mPaint);
        }
    }
}
